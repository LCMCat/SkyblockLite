package com.skyblocklite.module.settings;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * A setting holding a String value chosen from a dynamically mutable list of modes.
 * Rendered in ClickGUI as a dropdown identical to EnumSetting.
 */
public class StringListSetting extends Setting<String> {
    private final List<String> modes = new ArrayList<>();

    public StringListSetting(String name, String description, String defaultValue) {
        super(name, description, defaultValue);
    }

    public List<String> getModes() {
        return Collections.unmodifiableList(modes);
    }

    public void setModes(List<String> modes) {
        this.modes.clear();
        this.modes.addAll(modes);
        if (!modes.contains(getValue())) {
            setValue(modes.isEmpty() ? "" : modes.get(0));
        }
    }

    public void addMode(String mode) {
        if (!modes.contains(mode)) modes.add(mode);
    }

    public void removeMode(String mode) {
        modes.remove(mode);
        if (mode.equals(getValue())) {
            setValue(modes.isEmpty() ? "" : modes.get(0));
        }
    }

    public void setNext() {
        if (modes.isEmpty()) return;
        int i = modes.indexOf(getValue());
        setValue(modes.get((i + 1) % modes.size()));
    }

    @Override
    public void setValue(String value) {
        super.setValue(value == null ? "" : value);
    }
}
