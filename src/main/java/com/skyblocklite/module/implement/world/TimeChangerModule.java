package com.skyblocklite.module.implement.world;

import com.skyblocklite.module.Category;
import com.skyblocklite.module.Module;
import com.skyblocklite.module.settings.DoubleSetting;
import com.skyblocklite.module.settings.SettingGroup;
import net.minecraft.client.world.ClientWorld;

public class TimeChangerModule extends Module {

    private static boolean active = false;
    private static double targetTime = 0;

    private final DoubleSetting time = new DoubleSetting("Time", "World time (0-24000)", 0.0, 0.0, 24000.0, 1.0);
    private final SettingGroup general = register("General", time);

    public TimeChangerModule() {
        super("TimeChanger", "Changes the world time locally.", Category.WORLD);
    }

    @Override
    public void onEnable() {
        active = true;
        targetTime = time.getValue();
    }

    @Override
    public void onDisable() {
        active = false;
    }

    @Override
    public void onTick() {
        if (active && mc.world != null) {
            targetTime = time.getValue();
            ((ClientWorld) mc.world).setTime(0L, (long) targetTime, false);
        }
    }

    public static boolean isActive() {
        return active;
    }
}
