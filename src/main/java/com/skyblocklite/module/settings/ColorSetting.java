package com.skyblocklite.module.settings;

public class ColorSetting extends Setting<Integer> {
    private final boolean hasAlpha;

    public ColorSetting(String name, String description, int defaultRgb, boolean hasAlpha) {
        super(name, description, defaultRgb);
        this.hasAlpha = hasAlpha;
    }

    public int getRed()   { return (getValue() >> 16) & 0xFF; }
    public int getGreen() { return (getValue() >> 8)  & 0xFF; }
    public int getBlue()  { return getValue() & 0xFF; }
    public int getAlpha() { return hasAlpha ? ((getValue() >> 24) & 0xFF) : 255; }

    public boolean hasAlpha() { return hasAlpha; }

    public int getRgb() {
        return hasAlpha ? getValue() : (getValue() & 0xFFFFFF) | 0xFF000000;
    }
}