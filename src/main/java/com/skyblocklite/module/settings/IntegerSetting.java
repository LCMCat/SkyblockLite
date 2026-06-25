package com.skyblocklite.module.settings;

public class IntegerSetting extends Setting<Integer> {
    private final int minimum;
    private final int maximum;

    public IntegerSetting(String name, String description, int defaultValue, int minimum, int maximum) {
        super(name, description, defaultValue);
        this.minimum = minimum;
        this.maximum = maximum;
    }

    public int getMinimum() { return minimum; }
    public int getMaximum() { return maximum; }

    @Override
    public void setValue(Integer value) {
        super.setValue(Math.max(minimum, Math.min(maximum, value)));
    }
}