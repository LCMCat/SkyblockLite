package com.skyblocklite.module.implement.render;

import com.skyblocklite.module.Category;
import com.skyblocklite.module.Module;
import com.skyblocklite.module.settings.DoubleSetting;
import com.skyblocklite.module.settings.SettingGroup;

public class FullBrightModule extends Module {

    private static final double DEFAULT_GAMMA = 1.0;

    private static boolean active = false;
    private static double targetGamma = DEFAULT_GAMMA;

    private double previousGamma = DEFAULT_GAMMA;

    private final DoubleSetting brightness = new DoubleSetting("Brightness", "Gamma value used while enabled", 16.0, 1.0, 100.0, 1.0);
    private final SettingGroup general = register("General", brightness);

    public FullBrightModule() {
        super("FullBright", "Sets the world to full brightness.", Category.RENDER);
    }

    @Override
    public void onEnable() {
        previousGamma = mc.options.getGamma().getValue();
        active = true;
        targetGamma = brightness.getValue();
    }

    @Override
    public void onDisable() {
        active = false;
        targetGamma = previousGamma;
    }

    @Override
    public void onTick() {
        if (active) {
            targetGamma = brightness.getValue();
        }
    }

    public static boolean isActive() {
        return active;
    }

    public static double getTargetGamma() {
        return targetGamma;
    }
}
