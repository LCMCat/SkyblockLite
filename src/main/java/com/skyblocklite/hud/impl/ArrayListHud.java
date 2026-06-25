package com.skyblocklite.hud.impl;

import com.skyblocklite.SkyblockLiteClient;
import com.skyblocklite.hud.Anchor;
import com.skyblocklite.hud.HudElement;
import com.skyblocklite.module.Module;
import com.skyblocklite.util.RenderUtil;
import net.minecraft.client.gui.DrawContext;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

public class ArrayListHud extends HudElement {

    public ArrayListHud() {
        super("arraylist", "Active Modules");
        setAnchor(Anchor.TOP_RIGHT);
        setX(2);
        setY(24);
        setWidth(100);
        setHeight(60);
    }

    @Override
    public void render(DrawContext ctx, float partialTicks) {
        List<Module> active = new ArrayList<>();
        for (Module m : SkyblockLiteClient.getInstance().getModuleManager().getModules()) {
            if (m.isEnabled()) active.add(m);
        }
        active.sort(Comparator.comparing(m -> -RenderUtil.textWidth(m.getName())));

        int sx = getScreenX();
        int sy = getScreenY();
        int lineH = RenderUtil.fontHeight() + 1;
        int i = 0;
        for (Module m : active) {
            int tw = RenderUtil.textWidth(m.getName());
            int rx = mc.getWindow().getScaledWidth() - sx - tw - 4;
            RenderUtil.rect(ctx, rx, sy + i * lineH, tw + 4, lineH, 0x80000000);
            RenderUtil.text(ctx, m.getName(), rx + 2, sy + i * lineH + 1, m.getCategory().getColor(), true);
            i++;
        }
        setHeight(Math.max(20, i * lineH + 2));
        setWidth(mc.getWindow().getScaledWidth() - sx);
    }
}