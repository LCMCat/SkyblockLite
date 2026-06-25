package com.skyblocklite.util;

import com.skyblocklite.SkyblockLite;
import net.minecraft.client.MinecraftClient;
import net.minecraft.text.Text;

public final class ChatUtils {

    private ChatUtils() {}

    public static void send(String msg) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc == null || mc.player == null) return;
        mc.player.sendMessage(Text.literal("\u00a77[\u00a7f" + SkyblockLite.MOD_NAME + "\u00a77]\u00a7r " + msg), false);
    }

    public static void sendError(String msg) {
        send("\u00a7c" + msg);
    }

    public static void sendSuccess(String msg) {
        send("\u00a7a" + msg);
    }
}
