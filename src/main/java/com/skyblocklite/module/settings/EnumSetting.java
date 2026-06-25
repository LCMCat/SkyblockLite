package com.skyblocklite.module.settings;

import java.util.Arrays;
import java.util.List;

public class EnumSetting<T extends Enum<T>> extends Setting<T> {
    private final List<T> modes;

    @SafeVarargs
    public EnumSetting(String name, String description, T defaultValue, T... modes) {
        super(name, description, defaultValue);
        this.modes = Arrays.asList(modes);
    }

    public List<T> getModes() {
        return modes;
    }

    public void setNext() {
        int i = modes.indexOf(getValue());
        setValue(modes.get((i + 1) % modes.size()));
    }
}