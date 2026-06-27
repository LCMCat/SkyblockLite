package com.skyblocklite.module;

import com.skyblocklite.SkyblockLite;
import com.skyblocklite.module.implement.failsafe.FailsafeModule;
import com.skyblocklite.module.implement.macro.AutoExperimentModule;
import com.skyblocklite.module.implement.macro.AutoFishModule;
import com.skyblocklite.module.implement.macro.AutoGalateaModule;
import com.skyblocklite.module.implement.macro.AutoSellModule;
import com.skyblocklite.module.implement.macro.BeachBallBotModule;
import com.skyblocklite.module.implement.macro.HarpBotModule;
import com.skyblocklite.module.implement.render.FullBrightModule;
import com.skyblocklite.module.implement.render.NameProtectModule;
import com.skyblocklite.module.implement.render.SuperpairsSolverModule;
import com.skyblocklite.module.implement.world.TimeChangerModule;
import net.minecraft.client.MinecraftClient;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Optional;

public class ModuleManager {

    private final List<Module> modules = new ArrayList<>();

    public void register(Module module) {
        modules.add(module);
        SkyblockLite.LOGGER.info("[ModuleManager] Registered module: {} ({})", module.getName(), module.getCategory());
    }

    public void registerDefaults() {
        register(new FullBrightModule());
        register(new NameProtectModule());
        register(new HarpBotModule());
        register(new AutoFishModule());
        register(new AutoGalateaModule());
        register(new AutoSellModule());
        register(new AutoExperimentModule());
        register(new BeachBallBotModule());
        register(new FailsafeModule());
        register(new TimeChangerModule());
        register(new SuperpairsSolverModule());
        // Add more default modules here
    }

    public void onTick() {
        for (Module m : modules) {
            if (m.isEnabled()) {
                try {
                    m.onTick();
                } catch (Exception e) {
                    SkyblockLite.LOGGER.error("Error ticking module {}", m.getName(), e);
                }
            }
        }
    }

    public List<Module> getModules() {
        return Collections.unmodifiableList(modules);
    }

    public Optional<Module> getModule(String name) {
        return modules.stream().filter(m -> m.getName().equalsIgnoreCase(name)).findFirst();
    }

    public List<Module> getModulesByCategory(Category category) {
        List<Module> list = new ArrayList<>();
        for (Module m : modules) if (m.getCategory() == category) list.add(m);
        return list;
    }
}