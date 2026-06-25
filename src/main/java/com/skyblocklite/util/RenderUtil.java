package com.skyblocklite.util;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.util.Identifier;

/**
 * Modern DrawContext based rendering helpers (replaces Flux's GL11 based RenderUtils).
 * Designed for Minecraft 1.21.10 Fabric / Yarn mappings.
 */
public final class RenderUtil {

    private RenderUtil() {}

    public static void rect(DrawContext ctx, int x, int y, int width, int height, int color) {
        ctx.fill(x, y, x + width, y + height, color);
    }

    public static void rect(DrawContext ctx, float x, float y, float width, float height, int color) {
        ctx.fill((int) x, (int) y, (int) (x + width), (int) (y + height), color);
    }

    public static void border(DrawContext ctx, int x, int y, int width, int height, int thickness, int color) {
        rect(ctx, x, y, width, thickness, color);              // top
        rect(ctx, x, y + height - thickness, width, thickness, color); // bottom
        rect(ctx, x, y, thickness, height, color);             // left
        rect(ctx, x + width - thickness, y, thickness, height, color);  // right
    }

    public static void gradientH(DrawContext ctx, int x, int y, int width, int height, int leftColor, int rightColor) {
        int segs = Math.max(1, width);
        for (int i = 0; i < segs; i++) {
            float t = (float) i / segs;
            int c = ColorUtil.lerp(leftColor, rightColor, t);
            ctx.fill(x + i, y, x + i + 1, y + height, c);
        }
    }

    public static void gradientV(DrawContext ctx, int x, int y, int width, int height, int topColor, int bottomColor) {
        int segs = Math.max(1, height);
        for (int i = 0; i < segs; i++) {
            float t = (float) i / segs;
            int c = ColorUtil.lerp(topColor, bottomColor, t);
            ctx.fill(x, y + i, x + width, y + i + 1, c);
        }
    }

    public static void text(DrawContext ctx, String text, int x, int y, int color, boolean shadow) {
        ctx.drawText(net.minecraft.client.MinecraftClient.getInstance().textRenderer, text, x, y, color, shadow);
    }

    public static int textWidth(String text) {
        return net.minecraft.client.MinecraftClient.getInstance().textRenderer.getWidth(text);
    }

    public static int fontHeight() {
        return net.minecraft.client.MinecraftClient.getInstance().textRenderer.fontHeight;
    }

    public static void scissor(DrawContext ctx, int x, int y, int width, int height) {
        ctx.enableScissor(x, y, x + width, y + height);
    }

    public static void stopScissor(DrawContext ctx) {
        ctx.disableScissor();
    }
}