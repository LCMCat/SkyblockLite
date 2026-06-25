package com.skyblocklite.event.impl;

public class ModuleToggleEvent {
    private final String moduleName;
    private final boolean enabled;

    public ModuleToggleEvent(com.skyblocklite.module.Module module, boolean enabled) {
        this.moduleName = module.getName();
        this.enabled = enabled;
    }

    public String getModuleName() { return moduleName; }
    public boolean isEnabled() { return enabled; }
}