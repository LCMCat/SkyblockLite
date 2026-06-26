package com.skyblocklite.failsafe;

/**
 * Type of emergency detected by a failsafe.
 */
public enum EmergencyType {
    NONE(""),
    POSITION_ROTATION_CHECK("Your position or rotation was forcefully changed!"),
    INVENTORY_FULL("Your inventory is full!"),
    DISCONNECT("You were disconnected from the server!");

    public final String label;

    EmergencyType(String label) {
        this.label = label;
    }
}
