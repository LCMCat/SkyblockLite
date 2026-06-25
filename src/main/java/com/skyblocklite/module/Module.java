package com.skyblocklite.module;

import com.skyblocklite.config.ConfigManager;
import com.skyblocklite.event.GameEventManager;
import com.skyblocklite.event.impl.ModuleToggleEvent;
import com.skyblocklite.module.settings.Setting;
import com.skyblocklite.module.settings.SettingGroup;
import net.minecraft.client.MinecraftClient;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public abstract class Module {

    protected static final MinecraftClient mc = MinecraftClient.getInstance();

    private final String name;
    private final String description;
    private final Category category;
    private boolean enabled = false;
    private int keyCode = -1;
    private final List<SettingGroup> groups = new ArrayList<>();
    private boolean expanded = false;

    public Module(String name, String description, Category category) {
        this.name = name;
        this.description = description;
        this.category = category;
    }

    public Module(String name, String description, Category category, int keyCode) {
        this(name, description, category);
        this.keyCode = keyCode;
    }

    protected SettingGroup register(String groupName, Setting<?>... settings) {
        SettingGroup group = new SettingGroup(groupName);
        for (Setting<?> s : settings) {
            group.add(s);
        }
        this.groups.add(group);
        return group;
    }

    public void onEnable() {}
    public void onDisable() {}
    public void onTick() {}

    public final void toggle() {
        setEnabled(!enabled);
    }

    public final void setEnabled(boolean enabled) {
        if (this.enabled == enabled) return;
        this.enabled = enabled;
        if (enabled) onEnable();
        else onDisable();
        GameEventManager.post(new ModuleToggleEvent(this, enabled));
        markDirty();
    }

    public String getName() { return name; }
    public String getDescription() { return description; }
    public Category getCategory() { return category; }
    public boolean isEnabled() { return enabled; }
    public int getKeyCode() { return keyCode; }
    public void setKeyCode(int keyCode) { this.keyCode = keyCode; markDirty(); }
    public boolean isExpanded() { return expanded; }
    public void setExpanded(boolean expanded) { this.expanded = expanded; }
    public List<SettingGroup> getGroups() { return Collections.unmodifiableList(groups); }

    public List<Setting<?>> getAllSettings() {
        List<Setting<?>> list = new ArrayList<>();
        for (SettingGroup g : groups) list.addAll(g.getSettings());
        return list;
    }

    private void markDirty() {
        ConfigManager cm = ConfigManager.getInstance();
        if (cm != null) cm.markDirty();
    }
}