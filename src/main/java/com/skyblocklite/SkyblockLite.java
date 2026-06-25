package com.skyblocklite;

import net.fabricmc.api.ModInitializer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class SkyblockLite implements ModInitializer {
    public static final String MOD_ID = "skyblocklite";
    public static final String MOD_NAME = "SkyblockLite";
    public static final String VERSION = "1.0.0";
    public static final Logger LOGGER = LoggerFactory.getLogger(MOD_NAME);

    @Override
    public void onInitialize() {
        LOGGER.info("[SkyblockLite] Common initialization finished.");
    }
}