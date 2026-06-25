package com.skyblocklite.config;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.skyblocklite.SkyblockLite;
import com.skyblocklite.SkyblockLiteClient;
import com.skyblocklite.gui.clickgui.ClickGUIScreen;
import com.skyblocklite.hud.Anchor;
import com.skyblocklite.hud.HudElement;
import com.skyblocklite.module.Module;
import com.skyblocklite.module.settings.*;
import com.skyblocklite.route.RouteSettings;
import com.skyblocklite.route.RouteSettingsHolder;
import net.fabricmc.loader.api.FabricLoader;

import java.io.*;
import java.nio.file.Path;
import java.util.*;

public class ConfigManager {

    private static ConfigManager instance;

    private final Gson gson = new GsonBuilder().setPrettyPrinting().create();
    private final Path configDir;
    private final File configFile;
    private boolean hasLoaded = false;
    private boolean dirty = false;

    public ConfigManager() {
        instance = this;
        configDir = FabricLoader.getInstance().getConfigDir().resolve(SkyblockLite.MOD_ID);
        configFile = configDir.resolve("config.json").toFile();
    }

    public static ConfigManager getInstance() {
        return instance;
    }

    public void init() {
        configDir.toFile().mkdirs();
        loadConfig();
        hasLoaded = true;
    }

    public void markDirty() {
        if (hasLoaded) dirty = true;
    }

    public void tick() {
        if (hasLoaded && (dirty || RouteSettingsHolder.isDirty())) {
            RouteSettingsHolder.clearDirty();
            saveConfig();
            dirty = false;
        }
    }

    // ────────────── Full Config Save / Load ──────────────

    public void saveConfig() {
        try {
            ConfigData data = new ConfigData();

            data.modules = collectModuleData(true);

            // HUD elements
            data.hudElements = new LinkedHashMap<>();
            if (SkyblockLiteClient.getInstance().getHudManager() != null) {
                for (HudElement e : SkyblockLiteClient.getInstance().getHudManager().getElements()) {
                    HudData hd = new HudData();
                    hd.enabled = e.isEnabled();
                    hd.x = e.getX();
                    hd.y = e.getY();
                    if (e.getAnchor() != null) hd.anchor = e.getAnchor().name();
                    data.hudElements.put(e.getId(), hd);
                }
            }

            // ClickGUI window geometry
            ClickGUIScreen cg = SkyblockLiteClient.getInstance().getClickGui();
            if (cg != null) {
                ClickGuiData cgd = new ClickGuiData();
                cgd.x = cg.getWindowX();
                cgd.y = cg.getWindowY();
                cgd.width = cg.getWindowWidth();
                cgd.height = cg.getWindowHeight();
                data.clickGui = cgd;
            }

            // Route settings
            data.routeSettings = RouteSettingsHolder.getSettings().copy();

            try (Writer w = new FileWriter(configFile)) {
                gson.toJson(data, w);
            }
        } catch (Throwable e) {
            SkyblockLite.LOGGER.error("Failed to save config", e);
        }
    }

    public void loadConfig() {
        if (!configFile.exists()) {
            saveConfig();
            return;
        }
        try (Reader r = new FileReader(configFile)) {
            ConfigData data = gson.fromJson(r, ConfigData.class);
            if (data == null) return;

            if (data.modules != null) {
                applyModuleData(data.modules);
            }

            if (data.hudElements != null) {
                for (Map.Entry<String, HudData> entry : data.hudElements.entrySet()) {
                    SkyblockLiteClient.getInstance().getHudManager().get(entry.getKey()).ifPresent(el -> {
                        HudData hd = entry.getValue();
                        el.setEnabled(hd.enabled);
                        el.setX((float) hd.x);
                        el.setY((float) hd.y);
                        if (hd.anchor != null) {
                            try {
                                el.setAnchor(Anchor.valueOf(hd.anchor));
                            } catch (Exception ignored) {}
                        }
                    });
                }
            }

            if (data.clickGui != null) {
                ClickGUIScreen cg = SkyblockLiteClient.getInstance().getClickGui();
                if (cg != null) {
                    cg.setWindowX((float) data.clickGui.x);
                    cg.setWindowY((float) data.clickGui.y);
                    cg.setWindowWidth((float) data.clickGui.width);
                    cg.setWindowHeight((float) data.clickGui.height);
                }
            }

            if (data.routeSettings != null) {
                RouteSettingsHolder.getSettings().applyFrom(data.routeSettings);
            }
        } catch (Throwable e) {
            SkyblockLite.LOGGER.error("Failed to load config", e);
        }
    }

    // ────────────── Module Data Helpers ──────────────

    public Map<String, ModuleData> collectModuleData(boolean saveBinds) {
        Map<String, ModuleData> map = new LinkedHashMap<>();
        for (Module m : SkyblockLiteClient.getInstance().getModuleManager().getModules()) {
            ModuleData md = new ModuleData();
            md.enabled = m.isEnabled();
            if (saveBinds) md.keyBind = m.getKeyCode();
            md.settings = new LinkedHashMap<>();
            for (Setting<?> s : m.getAllSettings()) {
                md.settings.put(s.getName(), serializeSetting(s));
            }
            map.put(m.getName(), md);
        }
        return map;
    }

    public void applyModuleData(Map<String, ModuleData> moduleMap) {
        for (Map.Entry<String, ModuleData> entry : moduleMap.entrySet()) {
            SkyblockLiteClient.getInstance().getModuleManager().getModule(entry.getKey()).ifPresent(m -> {
                ModuleData md = entry.getValue();
                m.setEnabled(md.enabled);
                m.setKeyCode(md.keyBind);
                if (md.settings != null) {
                    for (Setting<?> s : m.getAllSettings()) {
                        Object val = md.settings.get(s.getName());
                        if (val != null) applySettingValue(s, val);
                    }
                }
            });
        }
    }

    public Object serializeSetting(Setting<?> s) {
        if (s instanceof BooleanSetting) return ((BooleanSetting) s).getValue();
        if (s instanceof DoubleSetting) return ((DoubleSetting) s).getValue();
        if (s instanceof IntegerSetting) return ((IntegerSetting) s).getValue();
        if (s instanceof EnumSetting) return ((EnumSetting<?>) s).getValue().name();
        if (s instanceof ColorSetting) return ((ColorSetting) s).getValue();
        if (s instanceof StringSetting) return ((StringSetting) s).getValue();
        if (s instanceof StringListSetting) return ((StringListSetting) s).getValue();
        return null;
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private void applySettingValue(Setting<?> s, Object val) {
        if (s instanceof BooleanSetting && val instanceof Boolean) {
            ((BooleanSetting) s).setValue((Boolean) val);
        } else if (s instanceof DoubleSetting && val instanceof Number) {
            ((DoubleSetting) s).setValue(((Number) val).doubleValue());
        } else if (s instanceof IntegerSetting && val instanceof Number) {
            ((IntegerSetting) s).setValue(((Number) val).intValue());
        } else if (s instanceof EnumSetting && val instanceof String) {
            EnumSetting es = (EnumSetting) s;
            for (Enum<?> mode : (Enum<?>[]) es.getModes().toArray(new Enum[0])) {
                if (mode.name().equals(val)) {
                    es.setValue(mode);
                    break;
                }
            }
        } else if (s instanceof ColorSetting && val instanceof Number) {
            ((ColorSetting) s).setValue(((Number) val).intValue());
        } else if (s instanceof StringSetting && val instanceof String) {
            ((StringSetting) s).setValue((String) val);
        } else if (s instanceof StringListSetting && val instanceof String) {
            ((StringListSetting) s).setValue((String) val);
        }
    }

    // ────────────── Data POJOs ──────────────

    static class ConfigData {
        Map<String, ModuleData> modules;
        Map<String, HudData> hudElements;
        ClickGuiData clickGui;
        RouteSettings routeSettings;
    }

    public static class ModuleData {
        public boolean enabled;
        public int keyBind;
        public Map<String, Object> settings;
    }

    static class HudData {
        boolean enabled;
        double x, y;
        String anchor;
    }

    static class ClickGuiData {
        double x, y, width, height;
    }
}
