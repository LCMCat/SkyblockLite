package com.skyblocklite.module.settings;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public class SettingGroup {
    private final String name;
    private final List<Setting<?>> settings = new ArrayList<>();

    public SettingGroup(String name) {
        this.name = name;
    }

    public String getName() {
        return name;
    }

    public List<Setting<?>> getSettings() {
        return Collections.unmodifiableList(settings);
    }

    public SettingGroup add(Setting<?> setting) {
        settings.add(setting);
        return this;
    }

    public <T extends Setting<?>> T register(T setting) {
        settings.add(setting);
        return setting;
    }
}