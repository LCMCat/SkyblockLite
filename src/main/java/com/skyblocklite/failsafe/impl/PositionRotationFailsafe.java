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
 * Two-stage detection (mirrors FarmHelper's grace-window pattern):
 *   1. On packet: compare packet yaw/pitch/pos to current. If delta exceeds thresholds,
 *      record the "before" snapshot and arm a re-evaluation timer (detectionTimeWindow).
 *   2. On tick: when the timer elapses, re-check current state vs snapshot.
 *      If still displaced -> possibleDetection(). If admin reverted it -> cancel (DO NOT REACT).
 */
public class PositionRotationFailsafe extends Failsafe {

    private final MinecraftClient mc = MinecraftClient.getInstance();

    private boolean armed = false;
    private long armedTime = 0L;
    private float snapshotYaw;
    private float snapshotPitch;
    private double snapshotX, snapshotY, snapshotZ;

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
                    String.format("Armed: packet yaw=%.1f pitch=%.1f pos=(%.1f,%.1f,%.1f) | cur yaw=%.1f pitch=%.1f | dYaw=%.1f dPitch=%.1f dPos=%.2f",
                            yaw, pitch, x, y, z, curYaw, curPitch, yawDelta, pitchDelta, posDelta));
        }
    }

    @Override
    public void onTickDetection() {
        if (!armed) return;
        long window = SkyblockLiteClient.getInstance().getDetectionTimeWindow();
        if (System.currentTimeMillis() - armedTime < window) return;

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
    }

    private static float normalizeAngle(float a) {
        while (a > 180f) a -= 360f;
        while (a < -180f) a += 360f;
        return a;
    }

    private static double square(double v) { return v * v; }
}
