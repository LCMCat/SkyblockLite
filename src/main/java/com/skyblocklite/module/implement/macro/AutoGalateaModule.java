package com.skyblocklite.module.implement.macro;

import com.skyblocklite.SkyblockLiteClient;
import com.skyblocklite.failsafe.FailsafeManager;
import com.skyblocklite.module.Category;
import com.skyblocklite.module.Module;
import com.skyblocklite.module.settings.BooleanSetting;
import com.skyblocklite.module.settings.DoubleSetting;
import com.skyblocklite.module.settings.IntegerSetting;
import com.skyblocklite.module.settings.SettingGroup;
import com.skyblocklite.module.settings.StringListSetting;
import com.skyblocklite.module.settings.StringSetting;
import com.skyblocklite.remote.RemoteControlManager;
import com.skyblocklite.remote.RemoteEventBus;
import com.skyblocklite.route.RoutePlayer;
import com.skyblocklite.route.RouteStore;
import com.skyblocklite.util.ChatUtils;
import com.google.gson.JsonObject;
import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.Entity;
import net.minecraft.entity.projectile.FishingBobberEntity;
import net.minecraft.scoreboard.Scoreboard;
import net.minecraft.scoreboard.ScoreboardDisplaySlot;
import net.minecraft.scoreboard.ScoreboardObjective;
import net.minecraft.text.Text;
import net.minecraft.util.Hand;
import net.minecraft.item.FishingRodItem;
import net.minecraft.item.ItemStack;

/**
 * AutoGalatea - the guard module that keeps the player fishing at a fixed anchor
 * on Hypixel SkyBlock Galatea. It does NOT fish itself; it delegates fishing to
 * AutoFish and only takes action when the player drifts off the anchor or an S08
 * (forced position/rotation) failsafe fires.
 *
 * Responsibilities on enable:
 *   - Register itself as the active macro in FailsafeManager.
 *   - Record the anchor (current position + yaw/pitch).
 *   - Run startup correction: ensure we are in Skyblock, at the anchor, and
 *     AutoFish is enabled; fix whichever condition is broken.
 *
 * Runtime:
 *   - Normal state: monitor drift from anchor. If distance > Drift Threshold and
 *     no failsafe is active, start recovery directly.
 *   - S08 path: FailsafeManager fires onTrigger (reel in + disable AutoFish),
 *     plays the recorded reaction, then calls onReactionEnd which starts recovery
 *     and holds the failsafe trigger so it doesn't auto-reset mid-recovery.
 *
 * Recovery state machine (drift path skips the S08 prelude):
 *   DISABLE_AUTOFISH -> DETERMINE_LOC ->
 *     in Skyblock  -> WARP
 *     not skyblock -> PLAY_SKYBLOCK -> (world join) -> DETERMINE_LOC
 *   WARP -> (world join) -> PLAY_ROUTE
 *   PLAY_ROUTE -> ROUTE_CHECK
 *     at anchor -> ARRIVED -> reset, re-enable AutoFish, IDLE
 *     not at anchor -> retry PLAY_ROUTE (routeRetry); exceeded -> retry WARP;
 *       exceeded -> force a disconnect so DisconnectFailsafe takes over.
 */
public class AutoGalateaModule extends Module {

    private enum Stage { IDLE, START_DELAY, DISABLE_AUTOFISH, DETERMINE_LOC, PLAY_SKYBLOCK, WARP, PLAY_ROUTE, ROUTE_CHECK, ARRIVED }

    // ----- settings -----
    private final StringListSetting returnRoute = new StringListSetting(
            "Return Route", "Route to walk from warp point back to the anchor", "");
    private final StringSetting warpCommand = new StringSetting(
            "Warp Command", "Command to warp to Galatea", "warp galatea");
    private final StringSetting skyblockCommand = new StringSetting(
            "Skyblock Command", "Command to enter Skyblock", "play skyblock");
    private final DoubleSetting driftThreshold = new DoubleSetting(
            "Drift Threshold", "Distance from anchor that triggers recovery", 2.5, 0.5, 20.0, 0.5);
    private final DoubleSetting anchorTolerance = new DoubleSetting(
            "Anchor Tolerance", "Distance considered 'at anchor' after route", 2.0, 0.5, 10.0, 0.5);
    private final IntegerSetting stepTimeoutMs = new IntegerSetting(
            "Step Timeout (ms)", "Max wait for a world change before retrying", 30000, 5000, 120000);
    private final IntegerSetting maxRetries = new IntegerSetting(
            "Max Retries", "Retries per step before forcing a disconnect", 3, 1, 20);
    private final BooleanSetting enableOnStart = new BooleanSetting(
            "Enable AutoFish on Start", "Force-enable AutoFish when AutoGalatea starts", true);
    private final SettingGroup general = register("General",
            returnRoute, warpCommand, skyblockCommand, driftThreshold, anchorTolerance,
            stepTimeoutMs, maxRetries, enableOnStart);

    // ----- anchor -----
    private double anchorX, anchorY, anchorZ;
    private float originYaw, originPitch;

    // ----- recovery state -----
    private Stage stage = Stage.IDLE;
    private long stageStart = 0L;
    private int skyblockRetries = 0;
    private int warpRetries = 0;
    private int routeRetries = 0;
    private boolean routeStarted = false;
    private boolean recoveryFromS08 = false;

    public AutoGalateaModule() {
        super("AutoGalatea", "Guard module: keeps you fishing at a Galatea anchor.", Category.MACRO);
        refreshRouteList();
    }

    public void refreshRouteList() {
        returnRoute.setModes(RouteStore.listNames());
    }

    /* ============== lifecycle ============== */

    @Override
    public void onEnable() {
        if (mc.player == null || mc.world == null) {
            ChatUtils.sendError("AutoGalatea needs a world and player to start.");
            setEnabled(false);
            return;
        }
        anchorX = -583.5;
        anchorY = 78.875;
        anchorZ = 43.5;
        originYaw = mc.player.getYaw();
        originPitch = mc.player.getPitch();
        FailsafeManager fm = FailsafeManager.getInstance();
        fm.setActiveMacro(this);
        fm.setOnTrigger(this::onS08Trigger);
        fm.setOnReactionEnd(this::onS08ReactionEnd);
        skyblockRetries = warpRetries = routeRetries = 0;
        routeStarted = false;
        recoveryFromS08 = false;

        ChatUtils.sendSuccess(String.format("AutoGalatea anchor set to (%.1f, %.1f, %.1f). Waiting 5s before correction...",
                anchorX, anchorY, anchorZ));

        // Startup correction: wait 5s for the world to settle, then determine what needs fixing.
        stage = Stage.START_DELAY;
        stageStart = System.currentTimeMillis();
        skyblockRetries = warpRetries = routeRetries = 0;
        routeStarted = false;
        recoveryFromS08 = false;
    }

    @Override
    public void onDisable() {
        FailsafeManager fm = FailsafeManager.getInstance();
        fm.clearActiveMacro(this);
        fm.clearCallbacks();
        fm.setHoldingTrigger(false);
        // Make sure AutoFish is released (it manages its own keys, but we may have disabled it).
        RoutePlayer.getInstance().stop();
        stage = Stage.IDLE;
        // If AutoFish is still enabled, let it reclaim the active-macro slot so
        // INVENTORY_FULL/DISCONNECT still target it.
        SkyblockLiteClient.getInstance().getModuleManager()
                .getModule("AutoFish").ifPresent(m -> {
                    if (m.isEnabled()) fm.setActiveMacro(m);
                });
    }

    @Override
    public void onTick() {
        if (mc.player == null || mc.world == null) return;

        if (stage != Stage.IDLE) {
            tickRecovery();
            return;
        }

        // If an S08 failsafe is currently triggered (reaction playing), yield.
        if (FailsafeManager.getInstance().hasTriggeredFailsafe()) {
            return;
        }

        // Normal guard: ensure AutoFish is running.
        if (enableOnStart.getValue()) {
            enableAutoFishWithFailsafe();
        }

        // Drift detection.
        double dx = mc.player.getX() - anchorX;
        double dy = mc.player.getY() - anchorY;
        double dz = mc.player.getZ() - anchorZ;
        double dist = Math.sqrt(dx * dx + dy * dy + dz * dz);
        if (dist > driftThreshold.getValue()) {
            ChatUtils.send("§e[AutoGalatea] Drift detected (" + String.format("%.2f", dist)
                    + " blocks); starting recovery.");
            publishRecovery("drift_detected", "distance=" + String.format("%.2f", dist));
            startRecovery(false);
        }
    }

    /* ============== remote event hook ============== */

    private void publishRecovery(String stage, String detail) {
        if (!RemoteControlManager.isRunning()) return;
        JsonObject data = new JsonObject();
        data.addProperty("module", "AutoGalatea");
        data.addProperty("stage", stage);
        if (detail != null) data.addProperty("detail", detail);
        RemoteEventBus.getInstance().publish("autogalatea", data);
    }

    /* ============== S08 hooks ============== */

    private void onS08Trigger() {
        // Reel in the bobber if out, then disable AutoFish so it stops fishing during reaction.
        reelIn();
        disableAutoFishWithFailsafe();
        FailsafeManager.getInstance().setHoldingTrigger(true);
        recoveryFromS08 = true;
        publishRecovery("s08_triggered", null);
    }

    private void onS08ReactionEnd() {
        // Reaction playback finished; now run recovery back to the anchor.
        startRecovery(true);
    }

    /* ============== recovery ============== */

    /** Begins recovery from current state. @param fromS08 true when invoked after an S08 reaction. */
    private void startRecovery(boolean fromS08) {
        recoveryFromS08 = fromS08;
        skyblockRetries = warpRetries = routeRetries = 0;
        routeStarted = false;
        stage = Stage.DISABLE_AUTOFISH;
        stageStart = System.currentTimeMillis();
    }

    private void tickRecovery() {
        switch (stage) {
            case START_DELAY -> {
                if (elapsed() >= 5000L) {
                    ChatUtils.send("\u00a7e[AutoGalatea] Startup delay elapsed; checking location.");
                    stage = Stage.DISABLE_AUTOFISH;
                    stageStart = System.currentTimeMillis();
                }
            }

            case DISABLE_AUTOFISH -> {
                // Stop fishing; release route player if any.
                disableAutoFishWithFailsafe();
                RoutePlayer.getInstance().stop();
                routeStarted = false;
                stage = Stage.DETERMINE_LOC;
                stageStart = System.currentTimeMillis();
            }

            case DETERMINE_LOC -> {
                boolean inSkyblock = isInSkyblock();
                boolean atAnchor = isAtAnchor();
                if (inSkyblock && atAnchor) {
                    ChatUtils.sendSuccess("Already in Skyblock at the anchor.");
                    stage = Stage.ARRIVED;
                    stageStart = System.currentTimeMillis();
                } else if (inSkyblock) {
                    ChatUtils.send("§e[AutoGalatea] In Skyblock but off anchor; warping to Galatea.");
                    stage = Stage.WARP;
                    stageStart = System.currentTimeMillis();
                    warpRetries = 0;
                } else {
                    ChatUtils.send("§e[AutoGalatea] Not in Skyblock; entering Skyblock.");
                    stage = Stage.PLAY_SKYBLOCK;
                    stageStart = System.currentTimeMillis();
                    skyblockRetries = 0;
                }
            }

            case PLAY_SKYBLOCK -> {
                if (!routeStarted) {
                    routeStarted = true;
                    FailsafeManager.getInstance().consumeWorldChanged();
                    FailsafeManager.getInstance().consumeSkyblockEntered();
                    sendCommand(skyblockCommand.getValue());
                    ChatUtils.send("\u00a7e[AutoGalatea] Sent /" + skyblockCommand.getValue());
                    publishRecovery("entering_skyblock", "retry=" + skyblockRetries);
                    stageStart = System.currentTimeMillis();
                }
                // Poll scoreboard directly: Hypixel cross-server transfers don't always
                // fire onGameJoin/onPlayerRespawn, so the worldChanged flag is unreliable.
                if (isInSkyblock()) {
                    ChatUtils.sendSuccess("Entered Skyblock; re-evaluating location.");
                    routeStarted = false;
                    stage = Stage.DETERMINE_LOC;
                    stageStart = System.currentTimeMillis();
                } else if (elapsed() >= stepTimeoutMs.getValue()) {
                    skyblockRetries++;
                    if (skyblockRetries >= maxRetries.getValue()) {
                        giveUp("Could not enter Skyblock after " + skyblockRetries + " tries.");
                        return;
                    }
                    ChatUtils.sendError("Entering Skyblock timed out, retrying (" + skyblockRetries + ").");
                    routeStarted = false;
                    stageStart = System.currentTimeMillis();
                }
            }

            case WARP -> {
                if (!routeStarted) {
                    routeStarted = true;
                    FailsafeManager.getInstance().consumeWorldChanged();
                    FailsafeManager.getInstance().consumeSkyblockEntered();
                    sendCommand(warpCommand.getValue());
                    ChatUtils.send("\u00a7e[AutoGalatea] Sent /" + warpCommand.getValue());
                    publishRecovery("warping", "retry=" + warpRetries);
                    stageStart = System.currentTimeMillis();
                }
                if (isAtGalateaWarpPoint()) {
                    ChatUtils.sendSuccess("Warped to Galatea; playing return route.");
                    routeStarted = false;
                    stage = Stage.PLAY_ROUTE;
                    stageStart = System.currentTimeMillis();
                    routeRetries = 0;
                } else if (elapsed() >= stepTimeoutMs.getValue()) {
                    warpRetries++;
                    if (warpRetries >= maxRetries.getValue()) {
                        giveUp("Warp did not change world after " + warpRetries + " tries.");
                        return;
                    }
                    ChatUtils.sendError("Warp timed out, retrying (" + warpRetries + ").");
                    routeStarted = false;
                    stageStart = System.currentTimeMillis();
                }
            }

            case PLAY_ROUTE -> {
                if (!routeStarted) {
                    String name = returnRoute.getValue();
                    if (name == null || name.isEmpty()) {
                        ChatUtils.sendError("No return route selected; skipping route, checking anchor.");
                        publishRecovery("route_skipped", "no route selected");
                        stage = Stage.ROUTE_CHECK;
                        stageStart = System.currentTimeMillis();
                        break;
                    }
                    boolean ok = RoutePlayer.getInstance().play(name);
                    if (!ok) {
                        routeRetries++;
                        if (routeRetries >= maxRetries.getValue()) {
                            giveUp("Return route failed to start after " + routeRetries + " tries.");
                            return;
                        }
                        ChatUtils.sendError("Route playback failed, retrying (" + routeRetries + ").");
                        publishRecovery("route_failed", "retry=" + routeRetries);
                        stageStart = System.currentTimeMillis();
                        break;
                    }
                    routeStarted = true;
                    publishRecovery("walking_route", "route=" + name + " retry=" + routeRetries);
                    stageStart = System.currentTimeMillis();
                }
                if (RoutePlayer.getInstance().getState() != RoutePlayer.State.RUNNING) {
                    // Route finished (IDLE/DONE/PAUSED).
                    routeStarted = false;
                    stage = Stage.ROUTE_CHECK;
                    stageStart = System.currentTimeMillis();
                }
            }

            case ROUTE_CHECK -> {
                // Poll for up to 30s: the player may still be settling / auto-jumping
                // toward the anchor after the route's last node. If we reach the anchor
                // within the window, finish; otherwise retry.
                if (isAtAnchor()) {
                    stage = Stage.ARRIVED;
                    stageStart = System.currentTimeMillis();
                } else if (elapsed() >= 30000L) {
                    routeRetries++;
                    if (routeRetries >= maxRetries.getValue()) {
                        giveUp("Could not return to anchor after " + routeRetries + " route attempts.");
                        return;
                    }
                    if (isInSkyblock()) {
                        ChatUtils.send("\u00a7e[AutoGalatea] Not at anchor after 30s; in Skyblock, re-warping then replaying route (" + routeRetries + ").");
                        routeStarted = false;
                        warpRetries = 0;
                        stage = Stage.WARP;
                        stageStart = System.currentTimeMillis();
                    } else {
                        ChatUtils.send("\u00a7e[AutoGalatea] Not at anchor after 30s; not in Skyblock, entering then replaying route (" + routeRetries + ").");
                        routeStarted = false;
                        skyblockRetries = 0;
                        stage = Stage.PLAY_SKYBLOCK;
                        stageStart = System.currentTimeMillis();
                    }
                }
            }

            case ARRIVED -> {
                // Snap rotation to the recorded origin and re-enable AutoFish.
                if (mc.player != null) {
                    mc.player.setYaw(88);
                    mc.player.setPitch(89);
                }
                enableAutoFishWithFailsafe();
                FailsafeManager fm = FailsafeManager.getInstance();
                fm.setHoldingTrigger(false);
                if (recoveryFromS08 || fm.hasTriggeredFailsafe()) {
                    fm.resetAll();
                }
                recoveryFromS08 = false;
                stage = Stage.IDLE;
                ChatUtils.sendSuccess("AutoGalatea recovery complete; AutoFish resumed.");
                publishRecovery("arrived", null);
            }
        }
    }

    private void giveUp(String reason) {
        ChatUtils.sendError("[AutoGalatea] Giving up: " + reason + " Forcing disconnect.");
        publishRecovery("recovery_gave_up", reason);
        FailsafeManager fm = FailsafeManager.getInstance();
        fm.setHoldingTrigger(false);
        RoutePlayer.getInstance().stop();
        stage = Stage.IDLE;
        recoveryFromS08 = false;
        // Force a disconnect so DisconnectFailsafe takes over reconnect + restart.
        try {
            if (mc.getNetworkHandler() != null && mc.getNetworkHandler().getConnection() != null) {
                mc.getNetworkHandler().getConnection().disconnect(Text.literal("AutoGalatea: " + reason));
            }
        } catch (Throwable ignored) {}
    }

    /* ============== helpers ============== */

    private boolean isAtAnchor() {
        if (mc.player == null) return false;
        double dx = mc.player.getX() - anchorX;
        double dy = mc.player.getY() - anchorY;
        double dz = mc.player.getZ() - anchorZ;
        return Math.sqrt(dx * dx + dy * dy + dz * dz) <= anchorTolerance.getValue();
    }

    /** Detects whether the current Hypixel location is Skyblock via the sidebar scoreboard title. */
    private boolean isInSkyblock() {
        try {
            Scoreboard sb = mc.world.getScoreboard();
            if (sb == null) return false;
            ScoreboardObjective obj = sb.getObjectiveForSlot(ScoreboardDisplaySlot.SIDEBAR);
            if (obj == null) return false;
            Text display = obj.getDisplayName();
            String title = display == null ? "" : display.getString();
            // Strip color codes just in case.
            String clean = title.replaceAll("(?i)§[0-9a-fk-or]", "");
            return clean.toLowerCase().contains("skyblock");
        } catch (Throwable t) {
            return false;
        }
    }

    /**
     * Reads all sidebar scoreboard lines and returns them joined as a single
     * color-stripped, lower-cased string.
     *
     * Hypixel's sidebar uses Team prefix/suffix to hold the visible text of each
     * line; the ScoreboardEntry.name() itself is just an invisible placeholder.
     * So for each entry we look up its team and concatenate prefix + entry name
     * + suffix to reconstruct the displayed line.
     */
    private String scoreboardBodyText() {
        try {
            if (mc.world == null) return "";
            Scoreboard sb = mc.world.getScoreboard();
            if (sb == null) return "";
            ScoreboardObjective obj = sb.getObjectiveForSlot(ScoreboardDisplaySlot.SIDEBAR);
            if (obj == null) return "";
            StringBuilder out = new StringBuilder();
            for (net.minecraft.scoreboard.ScoreboardEntry entry : sb.getScoreboardEntries(obj)) {
                if (entry == null) continue;
                String owner = entry.owner();
                net.minecraft.scoreboard.Team team = sb.getScoreHolderTeam(owner);
                if (team != null) {
                    Text prefix = team.getPrefix();
                    if (prefix != null) out.append(prefix.getString());
                }
                Text name = entry.name();
                if (name != null) out.append(name.getString());
                if (team != null) {
                    Text suffix = team.getSuffix();
                    if (suffix != null) out.append(suffix.getString());
                }
                out.append(' ');
            }
            return out.toString().replaceAll("(?i)\u00a7[0-9a-fk-or]", "").toLowerCase();
        } catch (Throwable t) {
            return "";
        }
    }

    /** True when the sidebar scoreboard currently shows "Tangleburg's Path" (Galatea warp success). */
    private boolean isAtGalateaWarpPoint() {
//        ChatUtils.send("1" + scoreboardBodyText());
        return scoreboardBodyText().contains("tanglebur");
    }

    /** Enable AutoFish and its companion Failsafe module together. */
    private void enableAutoFishWithFailsafe() {
        SkyblockLiteClient.getInstance().getModuleManager()
                .getModule("AutoFish").ifPresent(m -> {
                    if (!m.isEnabled()) m.setEnabled(true);
                });
        SkyblockLiteClient.getInstance().getModuleManager()
                .getModule("Failsafe").ifPresent(m -> {
                    if (!m.isEnabled()) m.setEnabled(true);
                });
    }

    /** Disable AutoFish and its companion Failsafe module together. */
    private void disableAutoFishWithFailsafe() {
        SkyblockLiteClient.getInstance().getModuleManager()
                .getModule("AutoFish").ifPresent(m -> {
                    if (m.isEnabled()) m.setEnabled(false);
                });
        SkyblockLiteClient.getInstance().getModuleManager()
                .getModule("Failsafe").ifPresent(m -> {
                    if (m.isEnabled()) m.setEnabled(false);
                });
    }

    private void sendCommand(String cmd) {
        if (mc.getNetworkHandler() != null && cmd != null && !cmd.isEmpty()) {
            String trimmed = cmd.startsWith("/") ? cmd.substring(1) : cmd;
            mc.getNetworkHandler().sendChatCommand(trimmed);
        }
    }

    private void reelIn() {
        if (mc.player == null || mc.world == null || mc.interactionManager == null) return;
        boolean hasBobber = false;
        for (Entity e : mc.world.getEntities()) {
            if (e instanceof FishingBobberEntity bob) {
                if (bob.getPlayerOwner() != null
                        && bob.getPlayerOwner().getUuid().equals(mc.player.getUuid())) {
                    hasBobber = true;
                    break;
                }
            }
        }
        if (hasBobber) {
            ItemStack main = mc.player.getMainHandStack();
            if (main != null && main.getItem() instanceof FishingRodItem) {
                mc.interactionManager.interactItem(mc.player, Hand.MAIN_HAND);
            }
        }
    }

    private long elapsed() { return System.currentTimeMillis() - stageStart; }
}
