package com.skyblocklite.module.implement.render;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayNetworkHandler;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.network.PlayerListEntry;
import net.minecraft.client.world.ClientWorld;

import java.util.Collections;
import java.util.List;

final class MinecraftClientLike {

    private MinecraftClientLike() {}

    private static MinecraftClient mc;

    static void ensureMc() {
        if (mc == null) mc = MinecraftClient.getInstance();
    }

    static ClientPlayerEntity player() {
        ensureMc();
        return mc.player;
    }

    static ClientWorld world() {
        ensureMc();
        return mc.world;
    }

    static String playerName() {
        ensureMc();
        return mc.player != null ? mc.player.getName().getString() : null;
    }

    static List<PlayerListEntry> playerList() {
        ensureMc();
        ClientPlayNetworkHandler handler = mc.getNetworkHandler();
        if (handler == null) return Collections.emptyList();
        return new java.util.ArrayList<>(handler.getListedPlayerListEntries());
    }
}
