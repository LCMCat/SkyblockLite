package com.skyblocklite.failsafe;

import com.skyblocklite.SkyblockLiteClient;
import com.skyblocklite.failsafe.impl.InventoryFullFailsafe;
import com.skyblocklite.failsafe.impl.PositionRotationFailsafe;
import com.skyblocklite.reaction.ReactionPlayer;
import com.skyblocklite.reaction.ReactionStore;
import net.minecraft.client.MinecraftClient;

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

    // Callbacks set by the integrating module (e.g. AutoFish)
    private Runnable onTrigger = null;
    private Runnable onReactionEnd = null;

    // Test trigger flag (used by ClickGUI "Test Trigger")
    private boolean testTriggerRequested = false;

    // Inventory-full specific state: waiting for AutoSell to finish.
    private boolean inventoryFullPending = false;

    private FailsafeManager() {
        failsafes.add(new PositionRotationFailsafe());
        failsafes.add(new InventoryFullFailsafe());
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

    public void refreshReactionList() {
        SkyblockLiteClient.getInstance().refreshFailsafeReactionList();
    }

    /** Per-failsafe enable check, driven by the FailsafeModule toggles. */
    private boolean isFailsafeEnabled(EmergencyType type) {
        com.skyblocklite.SkyblockLiteClient c = com.skyblocklite.SkyblockLiteClient.getInstance();
        switch (type) {
            case POSITION_ROTATION_CHECK: return c.isPositionRotationEnabled();
            case INVENTORY_FULL:         return c.isInventoryFullEnabled();
            default:                     return true;
        }
    }

    /* ============== detection entry point ============== */

    public void possibleDetection(Failsafe failsafe) {
        if (emergencyQueue.contains(failsafe)) return;
        emergencyQueue.add(failsafe);
        FailsafeLog.getInstance().begin(failsafe.getType().name());
        FailsafeLog.getInstance().log("Warning", "Possible detection: " + failsafe.getType().name());
        // INVENTORY_FULL bypasses the grace window (it's a game state, not a staff check).
        if (failsafe.getType() == EmergencyType.INVENTORY_FULL) {
            FailsafeLog.getInstance().log("Triggered", "Bypassing grace window for INVENTORY_FULL");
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
        for (Failsafe f : failsafes) {
            if (!isFailsafeEnabled(f.getType())) continue;
            f.onPositionLookPacket(x, y, z, yaw, pitch);
        }
    }

    /* ============== tick driver ============== */

    public void onTick() {
        FailsafeLog.getInstance().tick();

        if (!triggered) {
            // Run detection ticks
            if (SkyblockLiteClient.getInstance().isFailsafeEnabled()) {
                for (Failsafe f : failsafes) {
                    if (!isFailsafeEnabled(f.getType())) continue;
                    f.onTickDetection();
                }
            }

            // Handle test trigger request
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
                    // Bypass grace delay for test: commit immediately next phase
                    commitTriggered();
                }
            }

            // Grace window elapsed -> commit
            if (detectionScheduled && !emergencyQueue.isEmpty()) {
                long graceMs = SkyblockLiteClient.getInstance().getFailsafeGraceDelay();
                if (System.currentTimeMillis() - possibleDetectionTime >= graceMs) {
                    commitTriggered();
                }
            }
            return;
        }

        // Triggered: run reaction phase
        Failsafe f = triggeredFailsafe;
        if (f == null) {
            resetAll();
            return;
        }

        if (!reactionDelayElapsed) {
            if (System.currentTimeMillis() >= reactionDelayEnd) {
                reactionDelayElapsed = true;
                FailsafeLog.getInstance().log("Triggered", "Reaction delay elapsed; invoking onTrigger");
                if (onTrigger != null) {
                    try { onTrigger.run(); } catch (Throwable t) {
                        FailsafeLog.getInstance().log("Triggered", "onTrigger threw: " + t);
                    }
                }

                // INVENTORY_FULL: no reaction recording; disable AutoFish + enable AutoSell.
                if (f.getType() == EmergencyType.INVENTORY_FULL) {
                    FailsafeLog.getInstance().log("Reaction", "INVENTORY_FULL: disabling AutoFish, enabling AutoSell");
                    triggerInventoryFullFlow();
                    reactionStarted = true;
                    return;
                }

                // Normal: start the reaction recording playback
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

        // For INVENTORY_FULL: wait for AutoSell to call notifyInventoryFullResolved()
        if (inventoryFullPending) {
            try { f.duringFailsafeTrigger(); } catch (Throwable ignored) {}
            return;
        }

        if (reactionStarted && !reactionEnded) {
            // Reaction player drives itself via onTick; nothing extra here
            // The failsafe's duringFailsafeTrigger can run alongside if needed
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
        long delayMs = SkyblockLiteClient.getInstance().getReactionDelayMs();
        reactionDelayEnd = triggerTime + delayMs;
        FailsafeLog.getInstance().log("Triggered", "Failsafe committed: " + chosen.getType().name()
                + " | reaction delay=" + delayMs + "ms");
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
        resetAll();
        if (shouldDisconnect) {
            FailsafeLog.getInstance().log("Recovery", "Disconnecting from server (Disconnect After enabled)");
            disconnect();
        }
    }

    private void disconnect() {
        try {
            net.minecraft.client.MinecraftClient mc = net.minecraft.client.MinecraftClient.getInstance();
            if (mc.getNetworkHandler() != null && mc.getNetworkHandler().getConnection() != null) {
                mc.getNetworkHandler().getConnection().disconnect(
                        net.minecraft.text.Text.literal("Failsafe: Disconnect After enabled"));
            }
        } catch (Throwable t) {
            FailsafeLog.getInstance().log("Recovery", "Disconnect threw: " + t);
        }
    }

    /* ============== InventoryFull flow ============== */

    private void triggerInventoryFullFlow() {
        inventoryFullPending = true;
        com.skyblocklite.SkyblockLiteClient client = com.skyblocklite.SkyblockLiteClient.getInstance();
        // Disable AutoFish
        client.getModuleManager().getModule("AutoFish").ifPresent(m -> {
            if (m.isEnabled()) m.setEnabled(false);
        });
        // Enable AutoSell with re-enable flag
        client.getModuleManager().getModule("AutoSell").ifPresent(m -> {
            if (m instanceof com.skyblocklite.module.implement.macro.AutoSellModule asm) {
                asm.setReenableAutoFishAfter(true);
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
}
