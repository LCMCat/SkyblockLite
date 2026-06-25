package com.skyblocklite.module;

public enum Category {
    COMBAT("Combat", "C", 0xFFE74C3C),
    MOVEMENT("Movement", "M", 0x3498DB),
    PLAYER("Player", "P", 0x2ECC71),
    RENDER("Render", "R", 0x9B59B6),
    WORLD("World", "W", 0xF39C12),
    MISC("Misc", "X", 0x95A5A6),
    MACRO("Macro", "M", 0x1ABC9C),
    HUD("HUD", "H", 0xECF0F1),
    FAILSAFE("Failsafe", "F", 0xE74C3C);

    private final String name;
    private final String shortName;
    private final int color;

    Category(String name, String shortName, int color) {
        this.name = name;
        this.shortName = shortName;
        this.color = color;
    }

    public String getName() {
        return name;
    }

    public String getShortName() {
        return shortName;
    }

    public int getColor() {
        return color;
    }
}