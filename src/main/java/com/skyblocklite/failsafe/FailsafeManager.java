package com.skyblocklite.failsafe;

import com.skyblocklite.SkyblockLiteClient;
import com.skyblocklite.config.ConfigManager;
import com.skyblocklite.failsafe.impl.DisconnectFailsafe;
import com.skyblocklite.failsafe.impl.InventoryFullFailsafe;
import com.skyblocklite.failsafe.impl.PositionRotationFailsafe;
import com.skyblocklite.module.Module;
import com.skyblocklite.reaction.ReactionPlayer;
import com.skyblocklite.reaction.ReactionStore;
import com.skyblocklite.remote.RemoteConfig;
import com.skyblocklite.remote.RemoteEventBus;
import com.skyblocklite.remote.ScreenshotUtil;
import com.google.gson.JsonObject;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ServerInfo;
import net.minecraft.text.Text;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Singleton orchestrator for the failsafe system.
 *
 * Flow:
 *   1. A Failsafe detector calls possibleDetection(this)
 *   2. The failsafe is added to emergencyQueue and a grace delay starts
 *   3. After the grace delay, the highest priority failsafe is committed
 *   4. A configurable reaction delay passes
 *   5. The onTrigger callback (set by the active macro module, e.g. AutoFish) runs
 *      (reel in, disable module, etc.)
 *   6. The reaction recording is played back
 *   7. onReactionEnd callback runs, log marks reaction end, 30s post-window begins
 *
 * DISCONNECT and INVENTORY_FULL bypass the reaction-recording pipeline:
 *   - DISCONNECT: no reaction playback (player is offline); duringFailsafeTrigger
 *     drives the reconnect state machine directly.
 *   - INVENTORY_FULL: disables active macro + enables AutoSell; resolved when
 *     AutoSell calls notifyInventoryFullResolved().
 */
public final class FailsafeManager {

    private static FailsafeManager instance;

    public static FailsafeManager getInstance() {
        if (instance == null) instance = new FailsafeManager();
        return instance;
    }

    private final MinecraftClient mc = MinecraftClient.getInstance();

    private final List<Failsafe> failsafes = new ArrayList<>();
    private final List<Failsafe> emergencyQueue = new ArrayList<>();

    private Failsafe triggeredFailsafe = null;
    private long possibleDetectionTime = 0L;
    private boolean detectionScheduled = false;
    private boolean triggered = false;

    // Reaction phase timing
    private long triggerTime = 0L;
    private long reactionDelayEnd = 0L;
    private boolean reactionDelayElapsed = false;
    private boolean reactionStarted = false;
    private boolean reactionEnded = false;

    // Callbacks set by the integrating module (e.g. AutoFish / AutoGalatea)
    private Runnable onTrigger = null;
    private Runnable onReactionEnd = null;

    // Test trigger flag (used by ClickGUI "Test Trigger")
    private boolean testTriggerRequested = false;

    // Inventory-full specific state: waiting for AutoSell to finish.
    private boolean inventoryFullPending = false;

    // ===== Evacuate (server restart) handling =====
    // When an "evacuate" message is detected, temporarily disable S08 failsafe for 2 minutes
    // to avoid triggering failsafe on server restart transfers.
    private boolean s08TemporarilyDisabled = false;
    private long evacuateDetectedTime = 0L;
    private static final long EVACUATE_DISABLE_DURATION_MS = 120_000L; // 2 minutes

    // ===== Connection / world-change events (fed by ClientPlayNetworkHandlerMixin) =====
    // worldChanged is set when the player joins a world (GameJoin / PlayerRespawn).
    // Consumers (AutoGalatea, DisconnectFailsafe) call consumeWorldChanged().
    private volatile boolean worldChanged = false;
    private volatile boolean skyblockEntered = false;
    private volatile long lastDisconnectTime = 0L;
    private volatile Text lastDisconnectReason = null;
    // Last known server, captured at disconnect time for reconnect.
    private volatile ServerInfo lastServer = null;

    // ===== Active macro module (the module currently driving fishing/macro) =====
    // Registered by AutoFish / AutoGalatea on enable, cleared on disable. Used by
    // INVENTORY_FULL and DISCONNECT flows to disable / re-enable the right module.
    private Module activeMacro = null;

    private FailsafeManager() {
        failsafes.add(new PositionRotationFailsafe());
        failsafes.add(new InventoryFullFailsafe());
        failsafes.add(new DisconnectFailsafe());
    }

    /* ============== registration / callbacks ============== */

    public void setOnTrigger(Runnable cb) { this.onTrigger = cb; }
    public void setOnReactionEnd(Runnable cb) { this.onReactionEnd = cb; }
    public void clearCallbacks() { this.onTrigger = null; this.onReactionEnd = null; }

    public boolean hasTriggeredFailsafe() { return triggered; }
    public Failsafe getTriggeredFailsafe() { return triggeredFailsafe; }
    public EmergencyType getTriggeredType() {
        return triggeredFailsafe == null ? EmergencyType.NONE : triggeredFailsafe.getType();
    }

    public List<Failsafe> getFailsafes() { return failsafes; }

    @SuppressWarnings("unchecked")
    public <T extends Failsafe> Optional<T> getFailsafe(Class<T> clazz) {
        for (Failsafe f : failsafes) {
            if (clazz.isInstance(f)) return Optional.of((T) f);
        }
        return Optional.empty();
    }

    public void refreshReactionList() {
        SkyblockLiteClient.getInstance().refreshFailsafeReactionList();
    }

    /* ============== active macro ============== */

    public void setActiveMacro(Module m) { this.activeMacro = m; }
    public Module getActiveMacro() { return activeMacro; }
    public void clearActiveMacro(Module m) { if (this.activeMacro == m) this.activeMacro = null; }

    /* ============== connection / world events ============== */

    /** Called by mixin on GameJoin / PlayerRespawn. */
    public void onWorldJoin() {
        worldChanged = true;
        DisconnectFailsafe df = getFailsafe(DisconnectFailsafe.class).orElse(null);
        if (df != null) df.onWorldJoin();
    }

    /** Called by mixin on disconnect. Captures last server and triggers DisconnectFailsafe. */
    public void onDisconnect(Text reason) {
        lastDisconnectTime = System.currentTimeMillis();
        lastDisconnectReason = reason;
        try {
            ServerInfo cur = mc.getCurrentServerEntry();
            if (cur != null) {
                // Copy the immutable fields we need for reconnect.
                lastServer = new ServerInfo(
                        cur.name != null ? cur.name : "Hypixel",
                        cur.address != null ? cur.address : "mc.hypixel.net",
                        ServerInfo.ServerType.OTHER);
            } else {
                lastServer = new ServerInfo("Hypixel", "mc.hypixel.net", ServerInfo.ServerType.OTHER);
            }
        } catch (Throwable t) {
            lastServer = new ServerInfo("Hypixel", "mc.hypixel.net", ServerInfo.ServerType.OTHER);
        }
        getFailsafe(DisconnectFailsafe.class).ifPresent(DisconnectFailsafe::onDisconnect);
    }

    public ServerInfo getLastServer() { return lastServer; }
    public long getLastDisconnectTime() { return lastDisconnectTime; }

    /** Consume the world-changed flag. Returns true if a world join happened since last call. */
    public boolean consumeWorldChanged() {
        boolean v = worldChanged;
        worldChanged = false;
        return v;
    }

    /** Mark that a "Welcome to Hypixel SkyBlock!" chat message was received. */
    public void markSkyblockEntered() {
        skyblockEntered = true;
    }

    /** Consume the skyblock-entered flag. */
    public boolean consumeSkyblockEntered() {
        boolean v = skyblockEntered;
        skyblockEntered = false;
        return v;
    }

    /**
     * Force a disconnect because Hypixel reported a transfer/connect failure via chat
     * (e.g. "You cannot connect to this server! Please rejoin with ..."). The client is
     * still technically connected but stuck in a lobby/limbo, so we close the connection
     * ourselves; that fires the real onDisconnected() hook which arms DisconnectFailsafe.
     */
    public void forceSoftDisconnect(String reason) {
        if (triggered && getTriggeredType() == EmergencyType.DISCONNECT) return; // already handling one
        FailsafeLog.getInstance().begin("SOFT_DISCONNECT");
        FailsafeLog.getInstance().log("Triggered", "Soft disconnect (chat): " + reason);
        try {
            if (mc.getNetworkHandler() != null && mc.getNetworkHandler().getConnection() != null) {
                mc.getNetworkHandler().getConnection().disconnect(
                        Text.literal("SkyblockLite: " + reason));
            }
        } catch (Throwable t) {
            FailsafeLog.getInstance().log("Triggered", "forceSoftDisconnect threw: " + t);
        }
    }

    /* ============== per-failsafe enable check ============== */

    private boolean isFailsafeEnabled(EmergencyType type) {
        com.skyblocklite.SkyblockLiteClient c = com.skyblocklite.SkyblockLiteClient.getInstance();
        switch (type) {
            case POSITION_ROTATION_CHECK: return c.isPositionRotationEnabled();
            case INVENTORY_FULL:         return c.isInventoryFullEnabled();
            case DISCONNECT:             return c.isDisconnectEnabled();
            default:                     return true;
        }
    }

    /* ============== evacuate handling (server restart) ============== */

    /** Called by ChatMessageMixin when "evacuate" message is detected in chat. */
    public void onEvacuateDetected() {
        FailsafeLog.getInstance().log("Warning",
                "Evacuate message detected; disabling S08 failsafe for 2 minutes");
        s08TemporarilyDisabled = true;
        evacuateDetectedTime = System.currentTimeMillis();
    }

    /** Check if S08 failsafe is temporarily disabled (evacuate period). */
    public boolean isS08TemporarilyDisabled() {
        if (!s08TemporarilyDisabled) return false;

        // Check if the disable period has elapsed
        if (System.currentTimeMillis() - evacuateDetectedTime >= EVACUATE_DISABLE_DURATION_MS) {
            s08TemporarilyDisabled = false;
            FailsafeLog.getInstance().log("Recovery",
                    "S08 failsafe re-enabled after evacuate period");
            return false;
        }

        return true;
    }

    /* ============== detection entry point ============== */

    public void possibleDetection(Failsafe failsafe) {
        if (emergencyQueue.contains(failsafe)) return;
        emergencyQueue.add(failsafe);
        FailsafeLog.getInstance().begin(failsafe.getType().name());
        FailsafeLog.getInstance().log("Warning", "Possible detection: " + failsafe.getType().name());
        // DISCONNECT and INVENTORY_FULL bypass the grace window (they are facts, not suspicions).
        if (failsafe.getType() == EmergencyType.INVENTORY_FULL) {
            FailsafeLog.getInstance().log("Triggered", "Bypassing grace window for INVENTORY_FULL");
            commitTriggered();
            return;
        }
        if (failsafe.getType() == EmergencyType.DISCONNECT) {
            FailsafeLog.getInstance().log("Triggered", "Bypassing grace window for DISCONNECT");
            commitTriggered();
            return;
        }
        if (!detectionScheduled) {
            detectionScheduled = true;
            possibleDetectionTime = System.currentTimeMillis();
        }
    }

    /* ============== packet hook ============== */

    public void onPositionLookPacket(double x, double y, double z, float yaw, float pitch) {
        if (triggered) return;
        if (!SkyblockLiteClient.getInstance().isFailsafeEnabled()) return;

        // Check if S08 failsafe is temporarily disabled (evacuate period)
        if (isS08TemporarilyDisabled()) {
            return;
        }

        for (Failsafe f : failsafes) {
            if (!isFailsafeEnabled(f.getType())) continue;
            f.onPositionLookPacket(x, y, z, yaw, pitch);
        }
    }

    /* ============== tick driver ============== */

    public void onTick() {
        FailsafeLog.getInstance().tick();

        if (!triggered) {
            if (SkyblockLiteClient.getInstance().isFailsafeEnabled()) {
                for (Failsafe f : failsafes) {
                    if (!isFailsafeEnabled(f.getType())) continue;
                    f.onTickDetection();
                }
            }

            if (testTriggerRequested) {
                testTriggerRequested = false;
                Failsafe test = failsafes.isEmpty() ? null : failsafes.get(0);
                if (test != null) {
                    emergencyQueue.clear();
                    FailsafeLog.getInstance().begin("TEST_" + test.getType().name());
                    FailsafeLog.getInstance().log("Warning", "Test trigger requested by user");
                    emergencyQueue.add(test);
                    detectionScheduled = true;
                    possibleDetectionTime = System.currentTimeMillis();
                    commitTriggered();
                }
            }

            if (detectionScheduled && !emergencyQueue.isEmpty()) {
                long graceMs = SkyblockLiteClient.getInstance().getFailsafeGraceDelay();
                if (System.currentTimeMillis() - possibleDetectionTime >= graceMs) {
                    commitTriggered();
                }
            }
            return;
        }

        Failsafe f = triggeredFailsafe;
        if (f == null) {
            resetAll();
            return;
        }

        // DISCONNECT: drive the reconnect state machine directly; no reaction playback.
        if (f.getType() == EmergencyType.DISCONNECT) {
            try { f.duringFailsafeTrigger(); } catch (Throwable t) {
                FailsafeLog.getInstance().log("Reaction", "duringFailsafeTrigger threw: " + t);
            }
            return;
        }

        // INVENTORY_FULL: wait for AutoSell to call notifyInventoryFullResolved()
        if (f.getType() == EmergencyType.INVENTORY_FULL) {
            if (inventoryFullPending) {
                try { f.duringFailsafeTrigger(); } catch (Throwable ignored) {}
                return;
            }
            // Inventory full flow already launched at trigger time; if not pending it resolved.
            return;
        }

        // Normal reaction pipeline (POSITION_ROTATION_CHECK, etc.)
        if (!reactionDelayElapsed) {
            if (System.currentTimeMillis() >= reactionDelayEnd) {
                reactionDelayElapsed = true;
                FailsafeLog.getInstance().log("Triggered", "Reaction delay elapsed; invoking onTrigger");
                if (onTrigger != null) {
                    try { onTrigger.run(); } catch (Throwable t) {
                        FailsafeLog.getInstance().log("Triggered", "onTrigger threw: " + t);
                    }
                }
                String reactionName = SkyblockLiteClient.getInstance().getSelectedReaction();
                if (reactionName != null && !reactionName.isEmpty() && ReactionStore.getRecordingFile(reactionName).toFile().exists()) {
                    FailsafeLog.getInstance().log("Reaction", "Starting reaction playback: " + reactionName);
                    ReactionPlayer.getInstance().play(reactionName, completed -> {
                        FailsafeLog.getInstance().log("Reaction", "Playback finished (completed=" + completed + ")");
                        onReactionPlaybackDone();
                    });
                    reactionStarted = true;
                } else {
                    FailsafeLog.getInstance().log("Reaction", "No reaction recording selected; skipping playback");
                    reactionStarted = true;
                    onReactionPlaybackDone();
                }
            }
            return;
        }

        if (reactionStarted && !reactionEnded) {
            try { f.duringFailsafeTrigger(); } catch (Throwable t) {
                FailsafeLog.getInstance().log("Reaction", "duringFailsafeTrigger threw: " + t);
            }
        }
    }

    private void commitTriggered() {
        Failsafe chosen = highestPriority();
        detectionScheduled = false;
        emergencyQueue.clear();
        if (chosen == null) {
            FailsafeLog.getInstance().log("Warning", "No failsafe chosen from queue; aborting");
            FailsafeLog.getInstance().flush();
            return;
        }
        triggeredFailsafe = chosen;
        triggered = true;
        triggerTime = System.currentTimeMillis();
        reactionDelayElapsed = false;
        reactionStarted = false;
        reactionEnded = false;

        if (chosen.getType() == EmergencyType.DISCONNECT) {
            reactionDelayElapsed = true;
            reactionStarted = true;
            FailsafeLog.getInstance().log("Triggered", "Failsafe committed: DISCONNECT (reaction skipped)");
            if (activeMacro != null) {
                String macroName = activeMacro.getName();
                boolean wasEnabled = activeMacro.isEnabled();
                if (wasEnabled) {
                    activeMacro.setEnabled(false);
                }
                FailsafeLog.getInstance().log("Triggered", "Disabled active macro: " + macroName
                        + " (wasEnabled=" + wasEnabled + ")");
            }
            publishFailsafeEvent("triggered", chosen.getType());
            return;
        }
        if (chosen.getType() == EmergencyType.INVENTORY_FULL) {
            reactionDelayElapsed = true;
            FailsafeLog.getInstance().log("Triggered", "Failsafe committed: INVENTORY_FULL");
            publishFailsafeEvent("triggered", chosen.getType());
            triggerInventoryFullFlow();
            return;
        }

        long delayMs = SkyblockLiteClient.getInstance().getReactionDelayMs();
        reactionDelayEnd = triggerTime + delayMs;
        FailsafeLog.getInstance().log("Triggered", "Failsafe committed: " + chosen.getType().name()
                + " | reaction delay=" + delayMs + "ms");
        publishFailsafeEvent("triggered", chosen.getType());
    }

    private void onReactionPlaybackDone() {
        reactionEnded = true;
        FailsafeLog.getInstance().log("Recovery", "Reaction ended; calling onReactionEnd");
        if (onReactionEnd != null) {
            try { onReactionEnd.run(); } catch (Throwable t) {
                FailsafeLog.getInstance().log("Recovery", "onReactionEnd threw: " + t);
            }
        }
        if (triggeredFailsafe != null) {
            try { triggeredFailsafe.endOfFailsafeTrigger(); } catch (Throwable ignored) {}
        }
        FailsafeLog.getInstance().markReactionEnd();
        boolean shouldDisconnect = SkyblockLiteClient.getInstance().shouldDisconnectAfterFailsafe();
        // For POSITION_ROTATION_CHECK: AutoGalatea may take over recovery via onReactionEnd.
        // It will call resetAll() itself once back at the anchor. If no AutoGalatea takeover,
        // we reset here (only when not disconnecting).
        if (!shouldDisconnect) {
            // If onReactionEnd did not already reset (no AutoGalatea), reset now.
            // AutoGalatea sets a flag via setHoldingTrigger to prevent premature reset.
            if (!holdingTrigger) {
                resetAll();
            }
            publishFailsafeEvent("reaction_end", triggeredFailsafe == null ? EmergencyType.NONE : triggeredFailsafe.getType());
        } else {
            EmergencyType t = triggeredFailsafe == null ? EmergencyType.NONE : triggeredFailsafe.getType();
            resetAll();
            FailsafeLog.getInstance().log("Recovery", "Disconnecting from server (Disconnect After enabled)");
            publishFailsafeEvent("disconnect_after", t);
            disconnect();
        }
    }

    /** Set by AutoGalatea when it takes over recovery after onReactionEnd; prevents
     *  FailsafeManager from auto-resetting so the S08 trigger stays active during回程. */
    private boolean holdingTrigger = false;
    public void setHoldingTrigger(boolean v) { this.holdingTrigger = v; }
    public boolean isHoldingTrigger() { return holdingTrigger; }

    private void disconnect() {
        try {
            if (mc.getNetworkHandler() != null && mc.getNetworkHandler().getConnection() != null) {
                mc.getNetworkHandler().getConnection().disconnect(
                        Text.literal("Failsafe: Disconnect After enabled"));
            }
        } catch (Throwable t) {
            FailsafeLog.getInstance().log("Recovery", "Disconnect threw: " + t);
        }
    }

    /* ============== InventoryFull flow ============== */

    private void triggerInventoryFullFlow() {
        inventoryFullPending = true;
        com.skyblocklite.SkyblockLiteClient client = com.skyblocklite.SkyblockLiteClient.getInstance();
        if (activeMacro != null) {
            String macroName = activeMacro.getName();
            boolean wasEnabled = activeMacro.isEnabled();
            if (wasEnabled) {
                activeMacro.setEnabled(false);
            }
            FailsafeLog.getInstance().log("Triggered", "Disabled active macro for INVENTORY_FULL: " + macroName
                    + " (wasEnabled=" + wasEnabled + ")");
        }
        // Enable AutoSell with re-enable flag
        client.getModuleManager().getModule("AutoSell").ifPresent(m -> {
            if (m instanceof com.skyblocklite.module.implement.macro.AutoSellModule asm) {
                asm.setReenableMacroAfter(true);
                m.setEnabled(true);
            }
        });
    }

    /** Called by AutoSellModule when the sell cycle completes. */
    public void notifyInventoryFullResolved() {
        if (!inventoryFullPending) return;
        FailsafeLog.getInstance().log("Recovery", "AutoSell finished; resolving INVENTORY_FULL failsafe");
        inventoryFullPending = false;
        onReactionPlaybackDone();
    }

    /** Called by DisconnectFailsafe when reconnect+restart sequence completes. */
    public void notifyDisconnectResolved() {
        FailsafeLog.getInstance().log("Recovery", "Disconnect failsafe resolved");
        if (triggeredFailsafe != null) {
            try { triggeredFailsafe.endOfFailsafeTrigger(); } catch (Throwable ignored) {}
        }
        FailsafeLog.getInstance().markReactionEnd();
        publishFailsafeEvent("disconnect_resolved", EmergencyType.DISCONNECT);
        resetAll();
    }

    /** Called by DisconnectFailsafe to give up (max attempts exceeded): force a real disconnect
     *  so the player isn't stuck in a broken state. */
    public void notifyDisconnectGiveUp(String reason) {
        FailsafeLog.getInstance().log("Recovery", "Disconnect failsafe giving up: " + reason);
        FailsafeLog.getInstance().flush();
        JsonObject data = new JsonObject();
        data.addProperty("type", EmergencyType.DISCONNECT.name());
        data.addProperty("stage", "gave_up");
        data.addProperty("reason", reason);
        RemoteEventBus.getInstance().publish("failsafe", data);
        resetAll();
    }

    private Failsafe highestPriority() {
        Failsafe best = null;
        for (Failsafe f : emergencyQueue) {
            if (best == null || f.getPriority() < best.getPriority()) best = f;
        }
        return best;
    }

    public void resetAll() {
        triggered = false;
        triggeredFailsafe = null;
        detectionScheduled = false;
        emergencyQueue.clear();
        reactionDelayElapsed = false;
        reactionStarted = false;
        reactionEnded = false;
        inventoryFullPending = false;
        holdingTrigger = false;
        for (Failsafe f : failsafes) {
            try { f.resetStates(); } catch (Throwable ignored) {}
        }
    }

    public void stopAll() {
        ReactionPlayer.getInstance().stop();
        resetAll();
        clearCallbacks();
    }

    /* ============== test trigger ============== */

    public void requestTestTrigger() {
        testTriggerRequested = true;
    }

    /* ============== remote event publishing ============== */

    /** Publish a failsafe event to remote clients, attaching a screenshot when
     *  enabled and the stage warrants it (triggered / disconnect_after). */
    private void publishFailsafeEvent(String stage, EmergencyType type) {
        if (!RemoteEventBusReady()) return;
        JsonObject data = new JsonObject();
        data.addProperty("type", type == null ? "NONE" : type.name());
        data.addProperty("stage", stage);
        // active macro context
        Module am = activeMacro;
        data.addProperty("activeMacro", am == null ? "none" : am.getName());

        boolean wantScreenshot = "triggered".equals(stage) || "disconnect_after".equals(stage);
        RemoteConfig rc = ConfigManager.getInstance() == null ? null : ConfigManager.getInstance().getRemoteConfig();
        if (wantScreenshot && rc != null && rc.autoScreenshotOnFailsafe) {
            // Capture on the client thread (we are in onTick -> main thread), encode async,
            // then publish once the base64 is ready.
            ScreenshotUtil.captureAsync(b64 -> {
                if (b64 != null) data.addProperty("screenshot", b64);
                RemoteEventBus.getInstance().publish("failsafe", data);
            });
        } else {
            RemoteEventBus.getInstance().publish("failsafe", data);
        }
    }

    /** Public hook for DisconnectFailsafe to push reconnect progress events. */
    public void publishDisconnectProgress(String stage, int attempt, int max, String detail) {
        if (!RemoteEventBusReady()) return;
        JsonObject data = new JsonObject();
        data.addProperty("type", EmergencyType.DISCONNECT.name());
        data.addProperty("stage", stage);
        data.addProperty("attempt", attempt);
        data.addProperty("maxAttempts", max);
        if (detail != null) data.addProperty("detail", detail);
        RemoteEventBus.getInstance().publish("failsafe", data);
    }

    private boolean RemoteEventBusReady() {
        try {
            return RemoteEventBus.getInstance() != null
                    && com.skyblocklite.remote.RemoteControlManager.isRunning();
        } catch (Throwable t) {
            return false;
        }
    }
}
