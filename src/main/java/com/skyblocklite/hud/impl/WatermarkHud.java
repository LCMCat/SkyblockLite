package com.skyblocklite.hud.impl;

import com.skyblocklite.SkyblockLite;
import com.skyblocklite.hud.Anchor;
import com.skyblocklite.hud.HudElement;
import com.skyblocklite.util.RenderUtil;
import net.minecraft.client.gui.DrawContext;

public class WatermarkHud extends HudElement {

    public WatermarkHud() {
        super("watermark", "Watermark");
        setAnchor(Anchor.TOP_LEFT);
        setX(4);
        setY(4);
        setWidth(120);
        setHeight(20);
    }

    @Override
    public void render(DrawContext ctx, float partialTicks) {
        String text = SkyblockLite.MOD_NAME + " " + SkyblockLite.VERSION;
        setWidth(RenderUtil.textWidth(text) + 8);
        RenderUtil.rect(ctx, getScreenX(), getScreenY(), (int) getWidth(), (int) getHeight(), 0x80000000);
        RenderUtil.text(ctx, text, getScreenX() + 4, getScreenY() + 6, 0xFFFFFFFF, true);
    }
}