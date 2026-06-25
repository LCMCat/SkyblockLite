package com.skyblocklite.module.settings;

public class DoubleSetting extends Setting<Double> {
    private final double minimum;
    private final double maximum;
    private final double step;

    public DoubleSetting(String name, String description, double defaultValue, double minimum, double maximum, double step) {
        super(name, description, defaultValue);
        this.minimum = minimum;
        this.maximum = maximum;
        this.step = step;
    }

    public double getMinimum() { return minimum; }
    public double getMaximum() { return maximum; }
    public double getStep() { return step; }

    @Override
    public void setValue(Double value) {
        double clamped = Math.max(minimum, Math.min(maximum, value));
        if (step > 0) {
            clamped = minimum + Math.round((clamped - minimum) / step) * step;
        }
        super.setValue(clamped);
    }
}