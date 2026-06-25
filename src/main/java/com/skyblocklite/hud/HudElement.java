package com.skyblocklite.hud;

import com.skyblocklite.config.ConfigManager;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.MinecraftClient;

import java.util.function.Supplier;

/**
 * Abstract base class for HUD elements.
 * Mirrors Flux's HudModule / AbstractHudElement but rewritten for 1.21.10 DrawContext.
 */
public abstract class HudElement {

    protected static final MinecraftClient mc = MinecraftClient.getInstance();

    private final String id;
    private final String name;
    private boolean enabled = true;
    private Anchor anchor = Anchor.TOP_LEFT;
    private float x;
    private float y;
    private float width;
    private float height;
    private Supplier<Boolean> visibleWhen;
    private boolean dragging = false;
    private boolean resizable = false;
    private boolean selected = false;

    public HudElement(String id, String name) {
        this.id = id;
        this.name = name;
    }

    public abstract void render(DrawContext ctx, float partialTicks);

    public void onTick() {}

    public final int getScreenX() {
        int sw = mc.getWindow().getScaledWidth();
        int sh = mc.getWindow().getScaledHeight();
        return switch (anchor) {
            case TOP_LEFT, CENTER_LEFT, BOTTOM_LEFT -> (int) x;
            case TOP_CENTER, CENTER, BOTTOM_CENTER -> (int) (x + sw / 2f - getWidth() / 2f);
            case TOP_RIGHT, CENTER_RIGHT, BOTTOM_RIGHT -> (int) (sw - x - getWidth());
        };
    }

    public final int getScreenY() {
        int sh = mc.getWindow().getScaledHeight();
        return switch (anchor) {
            case TOP_LEFT, TOP_CENTER, TOP_RIGHT -> (int) y;
            case CENTER_LEFT, CENTER, CENTER_RIGHT -> (int) (y + sh / 2f - getHeight() / 2f);
            case BOTTOM_LEFT, BOTTOM_CENTER, BOTTOM_RIGHT -> (int) (sh - y - getHeight());
        };
    }

    public boolean isVisible() {
        return enabled && (visibleWhen == null || visibleWhen.get());
    }

    public boolean hitTest(int mouseX, int mouseY) {
        int sx = getScreenX();
        int sy = getScreenY();
        return mouseX >= sx && mouseX <= sx + getWidth()
                && mouseY >= sy && mouseY <= sy + getHeight();
    }

    /* ---- accessors ---- */
    public String getId() { return id; }
    public String getName() { return name; }
    public boolean isEnabled() { return enabled; }
    public void setEnabled(boolean enabled) { this.enabled = enabled; markDirty(); }
    public Anchor getAnchor() { return anchor; }
    public void setAnchor(Anchor anchor) { this.anchor = anchor; markDirty(); }
    public float getX() { return x; }
    public void setX(float x) { this.x = x; markDirty(); }
    public float getY() { return y; }
    public void setY(float y) { this.y = y; markDirty(); }
    public float getWidth() { return width; }
    public void setWidth(float width) { this.width = width; }
    public float getHeight() { return height; }
    public void setHeight(float height) { this.height = height; }
    public boolean isDragging() { return dragging; }
    public void setDragging(boolean dragging) { this.dragging = dragging; }
    public boolean isResizable() { return resizable; }
    public void setResizable(boolean resizable) { this.resizable = resizable; }
    public boolean isSelected() { return selected; }
    public void setSelected(boolean selected) { this.selected = selected; }
    public void setVisibleWhen(Supplier<Boolean> visibleWhen) { this.visibleWhen = visibleWhen; }

    private void markDirty() {
        ConfigManager cm = ConfigManager.getInstance();
        if (cm != null) cm.markDirty();
    }
}