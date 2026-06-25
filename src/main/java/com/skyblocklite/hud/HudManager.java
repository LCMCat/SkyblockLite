package com.skyblocklite.hud;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.MinecraftClient;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Optional;

public class HudManager {

    private final List<HudElement> elements = new ArrayList<>();
    private boolean editMode = false;
    private HudElement dragging;
    private float dragOffsetX;
    private float dragOffsetY;

    public void register(HudElement element) {
        elements.add(element);
    }

    public void registerDefaults() {
        register(new com.skyblocklite.hud.impl.WatermarkHud());
        register(new com.skyblocklite.hud.impl.ArrayListHud());
        register(new com.skyblocklite.hud.impl.CoordsHud());
    }

    public List<HudElement> getElements() {
        return Collections.unmodifiableList(elements);
    }

    public Optional<HudElement> get(String id) {
        return elements.stream().filter(e -> e.getId().equalsIgnoreCase(id)).findFirst();
    }

    public boolean isEditMode() {
        return editMode;
    }

    public void toggleEditMode() {
        editMode = !editMode;
    }

    public void setEditMode(boolean on) {
        editMode = on;
    }

    public void tick() {
        for (HudElement e : elements) {
            if (e.isVisible()) e.onTick();
        }
    }

    public void updateDragPoll() {
        if (!editMode) return;
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc == null || mc.mouse == null || mc.getWindow() == null) return;

        double mx = mc.mouse.getScaledX(mc.getWindow());
        double my = mc.mouse.getScaledY(mc.getWindow());

        if (dragging != null) {
            dragging.setX((float) (mx - dragOffsetX));
            dragging.setY((float) (my - dragOffsetY));
            dragging.setAnchor(Anchor.TOP_LEFT);

            long handle = mc.getWindow().getHandle();
            if (org.lwjgl.glfw.GLFW.glfwGetMouseButton(handle, org.lwjgl.glfw.GLFW.GLFW_MOUSE_BUTTON_LEFT)
                    == org.lwjgl.glfw.GLFW.GLFW_RELEASE) {
                dragging.setDragging(false);
                dragging = null;
            }
        }
    }

    public void render(DrawContext ctx, float partialTicks) {
        for (HudElement e : elements) {
            if (e.isVisible()) {
                try {
                    e.render(ctx, partialTicks);
                } catch (Throwable ignored) {}
            }
        }
        if (editMode) renderEditOverlay(ctx);
    }

    private void renderEditOverlay(DrawContext ctx) {
        for (HudElement e : elements) {
            if (!e.isEnabled()) continue;
            int sx = e.getScreenX();
            int sy = e.getScreenY();
            int w = (int) e.getWidth();
            int h = (int) e.getHeight();
            int border = e.isSelected() ? 0xFFFFFFFF : 0x80FFFFFF;
            com.skyblocklite.util.RenderUtil.border(ctx, sx, sy, w, h, 1, border);
            com.skyblocklite.util.RenderUtil.text(ctx, e.getName(), sx + 2, sy - 9,
                    0xFFFFFF, true);
        }
    }

    public boolean onMouseClicked(double mouseX, double mouseY, int button) {
        if (!editMode) return false;
        if (button == 0) {
            for (HudElement e : elements) {
                if (e.isEnabled() && e.hitTest((int) mouseX, (int) mouseY)) {
                    dragging = e;
                    e.setDragging(true);
                    e.setSelected(true);
                    dragOffsetX = (float) mouseX - e.getScreenX();
                    dragOffsetY = (float) mouseY - e.getScreenY();
                    return true;
                }
            }
            clearSelection();
        }
        return false;
    }

    public boolean onMouseDragged(double mouseX, double mouseY, int button, double deltaX, double deltaY) {
        if (dragging == null || !editMode) return false;
        dragging.setX((float) (mouseX - dragOffsetX));
        dragging.setY((float) (mouseY - dragOffsetY));
        dragging.setAnchor(Anchor.TOP_LEFT);
        return true;
    }

    public boolean onMouseReleased(double mouseX, double mouseY, int button) {
        if (dragging != null && button == 0) {
            dragging.setDragging(false);
            dragging = null;
            return true;
        }
        return false;
    }

    private void clearSelection() {
        for (HudElement e : elements) e.setSelected(false);
    }
}