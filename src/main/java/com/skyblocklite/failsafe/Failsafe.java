package com.skyblocklite.failsafe;

/**
 * Abstract base class for a failsafe detector.
 * Subclasses implement detection hooks and the reaction lifecycle.
 *
 * Detection flow:
 *   1. onXxxDetection() decides something suspicious happened
 *   2. calls FailsafeManager.possibleDetection(this) -> enters emergency queue
 *   3. FailsafeManager waits the grace window, then commits the highest priority
 *   4. duringFailsafeTrigger() is called each tick while active
 *   5. endOfFailsafeTrigger() performs cleanup
 */
public abstract class Failsafe {

    public abstract int getPriority();

    public abstract EmergencyType getType();

    /**
     * Called every tick while this failsafe is the active triggered failsafe.
     */
    public abstract void duringFailsafeTrigger();

    /**
     * Called once when the failsafe finishes its reaction.
     */
    public abstract void endOfFailsafeTrigger();

    /**
     * Reset internal state (called when failsafes are stopped or macro disabled).
     */
    public abstract void resetStates();

    /**
     * Hook called when a PlayerPositionLookS2CPacket is received.
     * Default no-op; override in subclasses that detect position/rotation changes.
     */
    public void onPositionLookPacket(double x, double y, double z, float yaw, float pitch) {
    }

    /**
     * Hook called every client tick (only while macro is running and no failsafe active).
     */
    public void onTickDetection() {
    }

    protected void possibleDetection() {
        FailsafeManager.getInstance().possibleDetection(this);
    }
}
