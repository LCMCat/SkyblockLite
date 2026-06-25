package com.skyblocklite.hud.impl;

import com.skyblocklite.hud.Anchor;
import com.skyblocklite.hud.HudElement;
import com.skyblocklite.util.RenderUtil;
import net.minecraft.client.gui.DrawContext;

public class CoordsHud extends HudElement {

    public CoordsHud() {
        super("coords", "Coordinates");
        setAnchor(Anchor.BOTTOM_LEFT);
        setX(2);
        setY(2);
        setWidth(100);
        setHeight(20);
    }

    @Override
    public void render(DrawContext ctx, float partialTicks) {
        if (mc.player == null) return;
        String c = String.format("XYZ: %.1f, %.1f, %.1f",
                mc.player.getX(), mc.player.getY(), mc.player.getZ());
        int w = RenderUtil.textWidth(c) + 6;
        setWidth(w);
        int sx = getScreenX();
        int sy = getScreenY();
        RenderUtil.rect(ctx, sx, sy, w, 14, 0x80000000);
        RenderUtil.text(ctx, c, sx + 3, sy + 3, 0xFFFFFFFF, true);
    }
}