package com.skyblocklite.failsafe.impl;

import com.skyblocklite.SkyblockLiteClient;
import com.skyblocklite.failsafe.EmergencyType;
import com.skyblocklite.failsafe.Failsafe;
import com.skyblocklite.failsafe.FailsafeLog;
import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.player.PlayerEntity;

/**
 * Detects forced position/rotation changes via PlayerPositionLookS2CPacket (S08).
 *
 * Three-stage detection:
 *   1. On packet: compare packet yaw/pitch/pos to current. If delta exceeds thresholds,
 *      check if target position is a known lobby location. If lobby -> cancel (server transfer).
 *      Otherwise record the "before" snapshot and arm a re-evaluation timer (detectionTimeWindow).
 *   2. On tick: when the timer elapses, re-check current state vs snapshot.
 *      If still displaced -> possibleDetection(). If admin reverted it -> cancel (DO NOT REACT).
 *   3. Special handling: Evacuate messages temporarily disable S08 detection for 2 minutes.
 *
 * Lobby positions (Hypixel known transfer points):
 *   - (-547.5, 109, -22.5) ±0.5
 *   - (0.5, 77, -0.5) ±0.5
 *   - (-23.5, 31, 21.5) ±0.5
 */
public class PositionRotationFailsafe extends Failsafe {

    private final MinecraftClient mc = MinecraftClient.getInstance();

    private boolean armed = false;
    private long armedTime = 0L;
    private float snapshotYaw;
    private float snapshotPitch;
    private double snapshotX, snapshotY, snapshotZ;

    // S08 packet target position (used to detect lobby transfers)
    private double packetX, packetY, packetZ;
    private boolean isLobbyTransfer = false;

    @Override
    public int getPriority() { return 1; }

    @Override
    public EmergencyType getType() { return EmergencyType.POSITION_ROTATION_CHECK; }

    @Override
    public void onPositionLookPacket(double x, double y, double z, float yaw, float pitch) {
        if (mc.player == null) return;

        float curYaw = mc.player.getYaw();
        float curPitch = mc.player.getPitch();
        double curX = mc.player.getX();
        double curY = mc.player.getY();
        double curZ = mc.player.getZ();

        float yawDelta = Math.abs(normalizeAngle(yaw - curYaw));
        float pitchDelta = Math.abs(pitch - curPitch);
        double posDelta = Math.sqrt(square(x - curX) + square(y - curY) + square(z - curZ));

        float rotSens = SkyblockLiteClient.getInstance().getRotationSensitivity();
        double posThr = SkyblockLiteClient.getInstance().getPositionThreshold();

        boolean rotExceeded = yawDelta >= rotSens || pitchDelta >= rotSens;
        boolean posExceeded = posDelta >= posThr;

        if (!rotExceeded && !posExceeded) return;

        // Record the S08 packet target position
        packetX = x;
        packetY = y;
        packetZ = z;

        // Check if target position is a known lobby location (server transfer)
        isLobbyTransfer = isLobbyPosition(x, y, z);

        // Arm: snapshot current real state for re-evaluation
        if (!armed) {
            armed = true;
            armedTime = System.currentTimeMillis();
            snapshotYaw = curYaw;
            snapshotPitch = curPitch;
            snapshotX = curX;
            snapshotY = curY;
            snapshotZ = curZ;
            FailsafeLog.getInstance().log("Detection",
                    String.format("Armed: packet yaw=%.1f pitch=%.1f pos=(%.1f,%.1f,%.1f) | cur yaw=%.1f pitch=%.1f | dYaw=%.1f dPitch=%.1f dPos=%.2f | isLobby=%s",
                            yaw, pitch, x, y, z, curYaw, curPitch, yawDelta, pitchDelta, posDelta, isLobbyTransfer));
        }
    }

    /**
     * Check if the target position matches known Hypixel lobby locations.
     * Lobby positions (±0.5 tolerance):
     *   - (-547.5, 109, -22.5)
     *   - (0.5, 77, -0.5)
     *   - (-23.5, 31, 21.5)
     */
    private boolean isLobbyPosition(double x, double y, double z) {
        // Lobby position 1: (-547.5, 109, -22.5) ±0.5
        if (Math.abs(x - (-547.5)) <= 0.5 &&
            Math.abs(y - 109) <= 0.5 &&
            Math.abs(z - (-22.5)) <= 0.5) {
            return true;
        }

        // Lobby position 2: (0.5, 77, -0.5) ±0.5
        if (Math.abs(x - 0.5) <= 0.5 &&
            Math.abs(y - 77) <= 0.5 &&
            Math.abs(z - (-0.5)) <= 0.5) {
            return true;
        }

        // Lobby position 3: (-23.5, 31, 21.5) ±0.5
        if (Math.abs(x - (-23.5)) <= 0.5 &&
            Math.abs(y - 31) <= 0.5 &&
            Math.abs(z - 21.5) <= 0.5) {
            return true;
        }

        return false;
    }

    @Override
    public void onTickDetection() {
        if (!armed) return;
        long window = SkyblockLiteClient.getInstance().getDetectionTimeWindow();
        if (System.currentTimeMillis() - armedTime < window) return;

        // Special case: lobby transfer (server restart/transfer)
        // Do NOT trigger failsafe; AutoGalatea's drift detection will handle recovery
        if (isLobbyTransfer) {
            FailsafeLog.getInstance().log("Detection",
                    String.format("Detected lobby transfer to (%.1f, %.1f, %.1f) -> DO NOT REACT (server transfer)",
                            packetX, packetY, packetZ));
            armed = false;
            isLobbyTransfer = false;
            return;
        }

        // Re-evaluate: is the player still displaced vs snapshot?
        if (mc.player == null) {
            armed = false;
            return;
        }
        float curYaw = mc.player.getYaw();
        float curPitch = mc.player.getPitch();
        double curX = mc.player.getX();
        double curY = mc.player.getY();
        double curZ = mc.player.getZ();

        float yawDelta = Math.abs(normalizeAngle(curYaw - snapshotYaw));
        float pitchDelta = Math.abs(curPitch - snapshotPitch);
        double posDelta = Math.sqrt(square(curX - snapshotX) + square(curY - snapshotY) + square(curZ - snapshotZ));

        float rotSens = SkyblockLiteClient.getInstance().getRotationSensitivity();
        double posThr = SkyblockLiteClient.getInstance().getPositionThreshold();

        boolean stillDisplaced = yawDelta >= rotSens || pitchDelta >= rotSens || posDelta >= posThr;

        if (stillDisplaced) {
            FailsafeLog.getInstance().log("Detection",
                    String.format("Confirmed displacement after grace: dYaw=%.1f dPitch=%.1f dPos=%.2f -> triggering",
                            yawDelta, pitchDelta, posDelta));
            armed = false;
            possibleDetection();
        } else {
            // Admin reverted the change; do NOT react
            FailsafeLog.getInstance().log("Detection",
                    String.format("Displacement reverted within grace window (dYaw=%.1f dPitch=%.1f dPos=%.2f) -> DO NOT REACT",
                            yawDelta, pitchDelta, posDelta));
            armed = false;
        }
    }

    @Override
    public void duringFailsafeTrigger() {
        // The actual reaction is driven by ReactionPlayer; nothing to do here.
    }

    @Override
    public void endOfFailsafeTrigger() {
        armed = false;
    }

    @Override
    public void resetStates() {
        armed = false;
        isLobbyTransfer = false;
    }

    private static float normalizeAngle(float a) {
        while (a > 180f) a -= 360f;
        while (a < -180f) a += 360f;
        return a;
    }

    private static double square(double v) { return v * v; }
}
