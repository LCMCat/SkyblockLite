package com.skyblocklite.route;

/**
 * Holds the singleton RouteSettings instance. The actual persistence is done
 * by ConfigManager (it reads/writes the routeSettings field on ConfigData);
 * this holder just keeps a stable reference and a dirty flag.
 */
public final class RouteSettingsHolder {

    private static final RouteSettings SETTINGS = new RouteSettings();

    private RouteSettingsHolder() {}

    public static RouteSettings getSettings() {
        return SETTINGS;
    }

    public static boolean isDirty() {
        return SETTINGS.dirty;
    }

    public static void clearDirty() {
        SETTINGS.dirty = false;
    }

    public static void markDirty() {
        SETTINGS.dirty = true;
    }
}
