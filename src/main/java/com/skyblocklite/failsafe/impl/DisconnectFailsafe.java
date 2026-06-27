package com.skyblocklite.failsafe.impl;

import com.skyblocklite.SkyblockLiteClient;
import com.skyblocklite.failsafe.EmergencyType;
import com.skyblocklite.failsafe.Failsafe;
import com.skyblocklite.failsafe.FailsafeLog;
import com.skyblocklite.failsafe.FailsafeManager;
import com.skyblocklite.module.Module;
import com.skyblocklite.util.ChatUtils;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.DisconnectedScreen;
import net.minecraft.client.gui.screen.TitleScreen;
import net.minecraft.client.gui.screen.multiplayer.ConnectScreen;
import net.minecraft.client.network.CookieStorage;
import net.minecraft.client.network.ServerAddress;
import net.minecraft.client.network.ServerInfo;
import net.minecraft.text.Text;

import java.util.HashMap;

/**
 * Reconnects to the last server after a disconnect, then re-enables AutoGalatea
 * (which handles re-entering Skyblock and walking back to the fishing spot).
 *
 * This failsafe bypasses the reaction-recording pipeline: FailsafeManager drives
 * duringFailsafeTrigger() every tick directly.
 *
 * Lifecycle:
 *   IDLE -> onDisconnect() -> DISCONNECTING (force client to fully drop the world)
 *        -> DELAY_RECONNECT -> ATTEMPT_RECONNECT (ConnectScreen.connect from TitleScreen)
 *        -> RECONNECTING -> (world join) -> RESTART_GUARD -> notifyDisconnectResolved()
 *        -> (timeout) -> retry DELAY_RECONNECT; count >= max -> give up
 */
public class DisconnectFailsafe extends Failsafe {

    private final MinecraftClient mc = MinecraftClient.getInstance();

    private enum Stage {
        IDLE,
        DISCONNECTING,
        DELAY_RECONNECT,
        ATTEMPT_RECONNECT,
        RECONNECTING,
        RESTART_GUARD
    }

    private Stage stage = Stage.IDLE;
    private long stageStart = 0L;
    private int attemptCount = 0;
    private boolean wasAutoGalateaEnabled = false;
    private boolean wasAutoFishEnabled = false;
    private boolean disconnectArmed = false;

    @Override
    public int getPriority() { return 0; }

    @Override
    public EmergencyType getType() { return EmergencyType.DISCONNECT; }

    /** Called by FailsafeManager.onDisconnect(). */
    public void onDisconnect() {
        if (!SkyblockLiteClient.getInstance().isDisconnectEnabled()) return;
        if (disconnectArmed) return;
        disconnectArmed = true;
        Module am = FailsafeManager.getInstance().getActiveMacro();
        wasAutoGalateaEnabled = am != null && am.isEnabled() && "AutoGalatea".equals(am.getName());
        wasAutoFishEnabled = am != null && am.isEnabled() && "AutoFish".equals(am.getName());
        stage = Stage.DISCONNECTING;
        stageStart = System.currentTimeMillis();
        attemptCount = 0;
        FailsafeLog.getInstance().log("Triggered",
                "Disconnect detected. wasAutoGalatea=" + wasAutoGalateaEnabled
                        + " wasAutoFish=" + wasAutoFishEnabled);
        possibleDetection();
    }

    /** Called by FailsafeManager.onWorldJoin(). */
    public void onWorldJoin() {
        // The duringFailsafeTrigger tick loop consumes the worldChanged flag itself.
    }

    @Override
    public void duringFailsafeTrigger() {
        switch (stage) {
            case IDLE -> {}

            case DISCONNECTING -> {
                // Ensure the client has fully dropped the previous world/session before
                // we attempt a fresh connect. MinecraftClient.disconnect() tears down
                // the world and pushes a DisconnectedScreen / TitleScreen. This makes
                // the subsequent ConnectScreen show "Connecting to..." instead of
                // "Transferring to..." (which appears when connecting while still in-game).
                try {
                    if (mc.player != null || mc.world != null) {
                        mc.disconnectWithSavingScreen();
                    }
                } catch (Throwable t) {
                    FailsafeLog.getInstance().log("Recovery", "disconnect() threw: " + t);
                }
                // Move on next tick regardless; disconnect is async but the world should
                // be gone by the following tick.
                stage = Stage.DELAY_RECONNECT;
                stageStart = System.currentTimeMillis();
            }

            case DELAY_RECONNECT -> {
                long delay = SkyblockLiteClient.getInstance().getReconnectDelayMs();
                if (elapsed() >= delay) {
                    int max = SkyblockLiteClient.getInstance().getMaxReconnectAttempts();
                    ChatUtils.send("\u00a7e[Disconnect] Starting reconnect attempt #" + (attemptCount + 1));
                    FailsafeManager.getInstance().publishDisconnectProgress(
                            "reconnect_attempt", attemptCount + 1, max, "Starting reconnect");
                    stage = Stage.ATTEMPT_RECONNECT;
                    stageStart = System.currentTimeMillis();
                }
            }

            case ATTEMPT_RECONNECT -> {
                ServerInfo server = FailsafeManager.getInstance().getLastServer();
                if (server == null) {
                    server = new ServerInfo("Hypixel", "MC.HYPIXEL.COM.CN", ServerInfo.ServerType.OTHER);
                }
                try {
                    // Parent screen must be TitleScreen (not an in-game screen) so that
                    // ConnectScreen displays "Connecting to..." rather than "Transferring".
                    // mc.disconnect() in DISCONNECTING already left us on a title/disconnect
                    // screen, but we pass TitleScreen explicitly to be safe.
                    TitleScreen parent = new TitleScreen();
                    CookieStorage cookies = new CookieStorage(new HashMap<>(), new HashMap<>(), false);
                    ConnectScreen.connect(
                            null,
                            mc,
                            ServerAddress.parse(server.address),
                            server,
                            false,
                            null);
                    stage = Stage.RECONNECTING;
                    stageStart = System.currentTimeMillis();
                } catch (Throwable t) {
                    FailsafeLog.getInstance().log("Recovery", "Reconnect threw: " + t);
                    ChatUtils.sendError("Reconnect failed: " + t.getMessage());
                    stage = Stage.DELAY_RECONNECT;
                    stageStart = System.currentTimeMillis();
                    attemptCount++;
                    if (attemptCount >= SkyblockLiteClient.getInstance().getMaxReconnectAttempts()) {
                        giveUp("Max reconnect attempts reached (" + attemptCount + ")");
                    }
                }
            }

            case RECONNECTING -> {
                if (FailsafeManager.getInstance().consumeWorldChanged()) {
                    FailsafeLog.getInstance().log("Recovery", "Reconnected to server");
                    ChatUtils.sendSuccess("Reconnected.");
                    FailsafeManager.getInstance().publishDisconnectProgress(
                            "reconnected", attemptCount + 1, SkyblockLiteClient.getInstance().getMaxReconnectAttempts(), "World joined");
                    stage = Stage.RESTART_GUARD;
                    stageStart = System.currentTimeMillis();
                    return;
                }
                // Also detect via player presence: if mc.player is back, we're in.
                if (mc.player != null && mc.world != null) {
                    FailsafeLog.getInstance().log("Recovery", "Reconnected (player/world present)");
                    ChatUtils.sendSuccess("Reconnected.");
                    FailsafeManager.getInstance().publishDisconnectProgress(
                            "reconnected", attemptCount + 1, SkyblockLiteClient.getInstance().getMaxReconnectAttempts(), "Player present");
                    stage = Stage.RESTART_GUARD;
                    stageStart = System.currentTimeMillis();
                    return;
                }
                long timeout = SkyblockLiteClient.getInstance().getReconnectTimeoutMs();
                if (elapsed() >= timeout) {
                    int max = SkyblockLiteClient.getInstance().getMaxReconnectAttempts();
                    ChatUtils.sendError("Reconnect timeout, retrying...");
                    FailsafeManager.getInstance().publishDisconnectProgress(
                            "reconnect_timeout", attemptCount + 1, max, "Attempt timed out");
                    attemptCount++;
                    if (attemptCount >= max) {
                        giveUp("Max reconnect attempts reached (" + attemptCount + ")");
                        return;
                    }
                    // Go through DISCONNECTING again to clear any half-open state.
                    stage = Stage.DISCONNECTING;
                    stageStart = System.currentTimeMillis();
                }
            }

            case RESTART_GUARD -> {
                if (elapsed() >= 1000L) {
                    if (wasAutoGalateaEnabled) {
                        SkyblockLiteClient.getInstance().getModuleManager()
                                .getModule("AutoGalatea").ifPresent(m -> {
                                    if (!m.isEnabled()) {
                                        m.setEnabled(true);
                                        ChatUtils.sendSuccess("AutoGalatea re-enabled after reconnect.");
                                    }
                                });
                    }
                    FailsafeManager.getInstance().notifyDisconnectResolved();
                    stage = Stage.IDLE;
                    disconnectArmed = false;
                }
            }
        }
    }

    private void giveUp(String reason) {
        ChatUtils.sendError("[Disconnect] Giving up: " + reason);
        FailsafeManager.getInstance().notifyDisconnectGiveUp(reason);
        stage = Stage.IDLE;
        disconnectArmed = false;
    }

    private long elapsed() { return System.currentTimeMillis() - stageStart; }

    @Override
    public void endOfFailsafeTrigger() {
        stage = Stage.IDLE;
        disconnectArmed = false;
    }

    @Override
    public void resetStates() {
        stage = Stage.IDLE;
        disconnectArmed = false;
        attemptCount = 0;
    }
}

