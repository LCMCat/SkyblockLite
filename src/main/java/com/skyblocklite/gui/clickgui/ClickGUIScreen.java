package com.skyblocklite.gui.clickgui;

import com.skyblocklite.SkyblockLite;
import com.skyblocklite.SkyblockLiteClient;
import com.skyblocklite.config.ConfigManager;
import com.skyblocklite.module.Category;
import com.skyblocklite.module.Module;
import com.skyblocklite.module.settings.BooleanSetting;
import com.skyblocklite.module.settings.ColorSetting;
import com.skyblocklite.module.settings.DoubleSetting;
import com.skyblocklite.module.settings.EnumSetting;
import com.skyblocklite.module.settings.IntegerSetting;
import com.skyblocklite.module.settings.Setting;
import com.skyblocklite.module.settings.StringSetting;
import com.skyblocklite.module.settings.StringListSetting;
import com.skyblocklite.util.ColorUtil;
import com.skyblocklite.util.RenderUtil;
import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.input.KeyInput;
import net.minecraft.text.Text;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Faithful port of Flux's VapeLiteClickGUI to Fabric / Yarn mappings (MC 1.21.10).
 *
 * Single-window dark "Vape Lite" theme:
 *   - Header with home icon, centered title, right-side action buttons.
 *   - Left category navigation with sliding indicator bar + colored icon chips.
 *   - User info strip at the bottom of the nav area.
 *   - Middle module list: rounded cards with icon chip, name, three-dots menu, toggle switch.
 *   - Right settings panel which slides in from the window's right edge with
 *     back arrow, boolean toggles, float/int sliders and mode dropdowns.
 *   - Resizable window (bottom-right handle) + drag by header.
 */
public class ClickGUIScreen extends Screen {

    /* ---- window geometry ---- */
    private float x = -1, y = -1;
    private float windowWidth = 395;
    private float windowHeight = 280;
    private boolean dragging;
    private float dragX, dragY;

    public float getWindowX() { return x; }
    public float getWindowY() { return y; }
    public float getWindowWidth() { return windowWidth; }
    public float getWindowHeight() { return windowHeight; }
    public void setWindowX(float x) { this.x = x; }
    public void setWindowY(float y) { this.y = y; }
    public void setWindowWidth(float w) { this.windowWidth = w; }
    public void setWindowHeight(float h) { this.windowHeight = h; }

    /* ---- window resize ---- */
    private boolean dragResize;
    private boolean hoveredResizeArea;
    private float resizeStartX, resizeStartY, resizeStartW, resizeStartH;

    /* ---- category navigation ---- */
    private Category currentCategory = Category.COMBAT;
    private float categoryIndicatorY;
    private boolean categoryIndicatorInitialized = false;

    /* ---- nav animation (slides away when settings panel opens) ---- */
    private float navAnim = 1.0f;

    /* ---- settings panel ---- */
    private boolean settingPanelOpened;
    private String settingPanelName; // Module name or "Global"
    private Module selectedModule;   // module bound to the open panel (null for Global)
    private float settingsPanelAnim;
    private float settingsScrollY = 0;
    private float settingsScrollTarget = 0;

    /* ---- module list scroll ---- */
    private float moduleScrollY = 0;
    private float moduleScrollTarget = 0;

    /* ---- dropdown state ---- */
    private Object expandedDropdown = null;

    /* ---- slider drag ---- */
    private Setting<?> draggingNumber = null;

    /* ---- toggle animations (0 = off, 1 = on), keyed by Object to support Module and Setting ---- */
    private final Map<Object, Float> toggleAnims = new HashMap<>();

    /* ---- layout constants (match Flux VapeLiteClickGUI exactly) ---- */
    private static final float HEADER_H = 34;
    private static final float NAV_W = 80;
    private static final float CARD_H = 32;
    private static final float CARD_SPACING = 3;
    private static final float CARD_ROUNDING = 4;
    private static final float PANEL_W = 160;
    private static final float CARD_SIDE_PAD = 4;
    private static final float USER_INFO_H = 22;
    private static final float MIN_W = 270;
    private static final float MIN_H = 200;

    /* ---- Vape Lite dark theme colors (match Flux exactly) ---- */
    private static final int C_BG           = ColorUtil.rgba(20, 22, 24, 255);
    private static final int C_CARD         = ColorUtil.rgba(31, 31, 33, 255);
    private static final int C_CARD_HOVER   = ColorUtil.rgba(36, 36, 36, 255);
    private static final int C_CARD_ENABLED = ColorUtil.rgba(38, 38, 40, 255);
    private static final int C_ICON_BG      = ColorUtil.rgba(36, 36, 38, 255);
    private static final int C_FOCUS        = ColorUtil.rgba(66, 134, 245, 255);
    private static final int C_TEXT         = ColorUtil.rgba(255, 255, 255, 255);
    private static final int C_TEXT_DIM     = ColorUtil.rgba(188, 188, 188, 255);
    private static final int C_TEXT_DIMMER  = ColorUtil.rgba(140, 140, 150, 255);
    private static final int C_DIVIDER      = ColorUtil.rgba(42, 42, 48, 255);
    private static final int C_TITLE_BAR    = ColorUtil.rgba(38, 38, 40, 255);
    private static final int C_MENU_HOVER   = ColorUtil.rgba(47, 46, 51, 255);
    private static final int C_TOGGLE_OFF   = ColorUtil.rgba(60, 60, 65, 255);
    private static final int C_SETTING_BG   = ColorUtil.rgba(31, 31, 33, 255);
    private static final int C_DROPDOWN     = ColorUtil.rgba(45, 45, 48, 255);

    public ClickGUIScreen() {
        super(Text.literal("Skyblock"));
    }

    @Override
    protected void init() {
        if (x < 0) x = (this.width - windowWidth) / 2f;
        if (y < 0) y = (this.height - windowHeight) / 2f;
    }

    @Override
    public boolean shouldPause() {
        return false;
    }

    /* ============================================================= */
    /*                            RENDER                              */
    /* ============================================================= */

    @Override
    public void render(DrawContext ctx, int mouseX, int mouseY, float delta) {
        // Background dim (replaces Flux's blur backdrop)
        ctx.fill(0, 0, this.width, this.height, 0x90000000);

        // Handle drag / resize release
        if (!isMouseDown()) {
            dragging = false;
            dragResize = false;
            draggingNumber = null;
        }
        if (dragging) {
            x = mouseX - dragX;
            y = mouseY - dragY;
            markDirty();
        }
        if (dragResize) {
            float dx = mouseX - resizeStartX;
            float dy = mouseY - resizeStartY;
            windowWidth = Math.max(MIN_W, resizeStartW + dx);
            windowHeight = Math.max(MIN_H, resizeStartH + dy);
            markDirty();
        }

        // Update settings panel animation
        float panelTarget = settingPanelOpened ? 1.0f : 0.0f;
        settingsPanelAnim = animLerp(settingsPanelAnim, panelTarget, 0.18f);
        if (!settingPanelOpened && settingsPanelAnim < 0.001f) {
            settingPanelName = null;
            selectedModule = null;
            settingsPanelAnim = 0;
        }

        // Update nav animation: slide away when settings panel opens
        float navTarget = settingPanelOpened ? 0.0f : 1.0f;
        navAnim = animLerp(navAnim, navTarget, 0.18f);

        float effectiveNavW = NAV_W * navAnim;

        // Window background
        roundedRect(ctx, x, y, windowWidth, windowHeight, 6, C_BG);

        drawHeader(ctx, mouseX, mouseY);
        if (navAnim > 0.01f) {
            drawCategoryNav(ctx, mouseX, mouseY, effectiveNavW);
            drawUserInfo(ctx, effectiveNavW);
        }
        drawModuleList(ctx, mouseX, mouseY, effectiveNavW);
        drawSettingsPanel(ctx, mouseX, mouseY, effectiveNavW);

        // Resize handle indicator (bottom-right corner)
        RenderUtil.text(ctx, "l", (int) (x + windowWidth - 8), (int) (y + windowHeight - 10), C_TEXT_DIMMER, false);

        // Check resize hover
        hoveredResizeArea = isHovering(mouseX, mouseY,
                x + windowWidth - 10, y + windowHeight - 10,
                x + windowWidth, y + windowHeight);
    }

    /* ==================== Header ==================== */

    private void drawHeader(DrawContext ctx, int mouseX, int mouseY) {
        // Home icon + label (Flux used an icon-font "a"; we render a small house glyph)
        RenderUtil.text(ctx, "a", (int) (x + 8), (int) (y + 11), C_TEXT, false);
        RenderUtil.text(ctx, "Home", (int) (x + 20), (int) (y + 11), C_TEXT, false);

        // Center title
        String title = SkyblockLite.MOD_NAME + " Lite";
        float titleW = RenderUtil.textWidth(title);
        RenderUtil.text(ctx, title, (int) (x + windowWidth / 2f - titleW / 2f), (int) (y + 11), C_TEXT, false);

        // Right-side buttons: mode switch (c), cloud (y), global settings (m)
        float btnX = x + windowWidth - 20;
        boolean globalHovered = isHovering(mouseX, mouseY, btnX, y + 8, btnX + 16, y + 24);
        RenderUtil.text(ctx, "m", (int) btnX, (int) (y + 11), globalHovered ? C_FOCUS : C_TEXT_DIM, false);

        btnX -= 18;
        boolean cloudHovered = isHovering(mouseX, mouseY, btnX, y + 8, btnX + 16, y + 24);
        RenderUtil.text(ctx, "y", (int) btnX, (int) (y + 11), cloudHovered ? C_FOCUS : C_TEXT_DIM, false);

        btnX -= 18;
        boolean modeHovered = isHovering(mouseX, mouseY, btnX, y + 8, btnX + 16, y + 24);
        RenderUtil.text(ctx, "c", (int) btnX, (int) (y + 11), modeHovered ? C_FOCUS : C_TEXT_DIM, false);

        // Divider
        rect(ctx, x, y + HEADER_H, windowWidth, 1, C_DIVIDER);
    }

    /* ==================== Category Navigation ==================== */

    private void drawCategoryNav(DrawContext ctx, int mouseX, float mouseY, float effectiveNavW) {
        float navX = x;
        float navY = y + HEADER_H + 6;
        float navH = windowHeight - HEADER_H - USER_INFO_H - 12;

        RenderUtil.scissor(ctx, (int) navX, (int) navY, Math.max(1, (int) effectiveNavW), Math.max(1, (int) navH));

        Category[] cats = getDisplayCategories();
        float itemH = 22;

        // Compute indicator target Y
        float targetY = navY;
        for (Category c : cats) {
            if (c == currentCategory) break;
            targetY += itemH;
        }

        if (!categoryIndicatorInitialized) {
            categoryIndicatorY = targetY;
            categoryIndicatorInitialized = true;
        }
        categoryIndicatorY = animLerp(categoryIndicatorY, targetY, 0.25f);

        // Indicator bar
        roundedRect(ctx, navX + 4, categoryIndicatorY + itemH / 2f - 5, 2, 10, 1, C_FOCUS);

        // Category items
        float cy = navY;
        for (Category c : cats) {
            boolean selected = (c == currentCategory);
            boolean hovered = isHovering(mouseX, mouseY, navX, cy, navX + NAV_W, cy + itemH);
            int col = selected ? C_TEXT : (hovered ? ColorUtil.rgba(220, 220, 225, 255) : C_TEXT_DIMMER);

            // Icon chip: small rounded square with category color + first letter
            roundedRect(ctx, navX + 9, cy + 6, 12, 12, 3, selected ? C_FOCUS : c.getColor());
            String letter = c.getShortName().isEmpty()
                    ? c.getName().substring(0, 1)
                    : c.getShortName().substring(0, 1);
            float lw = RenderUtil.textWidth(letter);
            RenderUtil.text(ctx, letter, (int) (navX + 9 + 6 - lw / 2f), (int) (cy + 9), C_TEXT, false);

            // Name
            RenderUtil.text(ctx, c.getName(), (int) (navX + 26), (int) (cy + 8), col, false);

            cy += itemH;
        }

        RenderUtil.stopScissor(ctx);
    }

    /* ==================== User Info (bottom left, nav area only) ==================== */

    private void drawUserInfo(DrawContext ctx, float effectiveNavW) {
        float bottom = y + windowHeight;
        float infoY = bottom - USER_INFO_H;

        int col1 = ColorUtil.rgba(28, 28, 30, 255);
        rect(ctx, x, infoY, effectiveNavW, USER_INFO_H, col1);
        rect(ctx, x, infoY, effectiveNavW, 1, C_DIVIDER);

        RenderUtil.scissor(ctx, (int) x, (int) infoY, Math.max(1, (int) effectiveNavW), (int) USER_INFO_H);

        // Avatar: colored circle + first letter (Flux drew a real avatar; we use the fallback)
        float avatarCX = x + 14;
        float avatarCY = infoY + USER_INFO_H / 2f;
        float avatarR = 7;
        roundedRect(ctx, avatarCX - avatarR, avatarCY - avatarR, avatarR * 2, avatarR * 2, avatarR, C_ICON_BG);

        String username = "User";
        try {
            if (this.client != null && this.client.player != null && this.client.player.getName() != null) {
                username = this.client.player.getName().getString();
            }
        } catch (Exception ignored) {}

        if (username.length() > 0) {
            String firstLetter = username.substring(0, 1).toUpperCase();
            float letterW = RenderUtil.textWidth(firstLetter);
            RenderUtil.text(ctx, firstLetter,
                    (int) (avatarCX - letterW / 2f),
                    (int) (avatarCY - 4), C_TEXT, false);
        }

        // Username
        RenderUtil.text(ctx, username, (int) (x + 26), (int) (infoY + 3), C_TEXT, false);
        // UID line (Flux showed "#0000"; we show the mod version as a subtle secondary line)
        RenderUtil.text(ctx, "v" + SkyblockLite.VERSION, (int) (x + 26), (int) (infoY + 13), C_TEXT_DIMMER, false);

        RenderUtil.stopScissor(ctx);
    }

    /* ==================== Module List ==================== */

    private void drawModuleList(DrawContext ctx, int mouseX, int mouseY, float effectiveNavW) {
        float listX = x + effectiveNavW;
        float listY = y + HEADER_H + 6;
        float listH = windowHeight - HEADER_H - 12;

        float panelOffset = (PANEL_W + 4) * settingsPanelAnim;
        float listW = windowWidth - effectiveNavW - panelOffset - 4;
        if (listW < 60) listW = 60;

        List<Module> modules = getModulesInCurrentCategory();

        float contentH = modules.size() * (CARD_H + CARD_SPACING);
        float maxScroll = Math.max(0, contentH - listH);
        moduleScrollTarget = Math.max(0, Math.min(maxScroll, moduleScrollTarget));
        moduleScrollY = animLerp(moduleScrollY, moduleScrollTarget, 0.25f);

        RenderUtil.scissor(ctx, (int) listX, (int) listY, Math.max(1, (int) listW), Math.max(1, (int) listH));

        float cardY = listY - moduleScrollY;
        float cardW = listW - CARD_SIDE_PAD * 2;
        float cardX = listX + CARD_SIDE_PAD;

        for (Module module : modules) {
            if (cardY + CARD_H < listY) {
                cardY += CARD_H + CARD_SPACING;
                continue;
            }
            if (cardY > listY + listH) break;

            drawModuleCard(ctx, module, cardX, cardY, cardW, mouseX, mouseY);
            cardY += CARD_H + CARD_SPACING;
        }

        RenderUtil.stopScissor(ctx);
    }

    private void drawModuleCard(DrawContext ctx, Module module, float cx, float cy, float cw, int mouseX, int mouseY) {
        boolean enabled = module.isEnabled();
        boolean cardHovered = isHovering(mouseX, mouseY, cx, cy, cx + cw, cy + CARD_H);

        float anim = toggleAnims.getOrDefault(module, enabled ? 1f : 0f);
        anim = animLerp(anim, enabled ? 1f : 0f, 0.25f);
        toggleAnims.put(module, anim);

        int bgCol = enabled ? C_CARD_ENABLED : (cardHovered ? C_CARD_HOVER : C_CARD);
        roundedRect(ctx, cx, cy, cw, CARD_H, CARD_ROUNDING, bgCol);

        // Icon background (left portion)
        float iconW = 28;
        int iconBgCol = enabled ? C_FOCUS : C_ICON_BG;
        roundedRectLeft(ctx, cx, cy, iconW, CARD_H, CARD_ROUNDING, iconBgCol);

        // Icon: category letter centered in icon area
        String letter = module.getCategory().getShortName().isEmpty()
                ? module.getCategory().getName().substring(0, 1)
                : module.getCategory().getShortName().substring(0, 1);
        float letterW = RenderUtil.textWidth(letter);
        RenderUtil.text(ctx, letter,
                (int) (cx + iconW / 2f - letterW / 2f),
                (int) (cy + CARD_H / 2f - 4),
                enabled ? C_TEXT : C_TEXT_DIM, false);

        // Module name
        RenderUtil.text(ctx, module.getName(),
                (int) (cx + iconW + 6),
                (int) (cy + CARD_H / 2f - 4),
                enabled ? C_TEXT : C_TEXT_DIM, false);

        // Settings button (three dots, far right)
        float menuW = 18;
        float menuX = cx + cw - menuW;
        boolean menuHovered = isHovering(mouseX, mouseY, menuX, cy, menuX + menuW, cy + CARD_H);
        int menuBg = (menuHovered || enabled) ? C_MENU_HOVER : C_CARD_ENABLED;
        roundedRectRight(ctx, menuX, cy, menuW, CARD_H, CARD_ROUNDING, menuBg);

        // Three dots
        float dotR = 1.2f;
        float dotSpacing = 3f;
        float dotCx = menuX + menuW / 2f;
        float dotCy = cy + CARD_H / 2f;
        int dotCol = menuHovered ? ColorUtil.rgba(255, 255, 255, 230) : ColorUtil.rgba(180, 180, 190, 150);
        roundedRect(ctx, dotCx - dotR, dotCy - dotSpacing - dotR, dotR * 2, dotR * 2, dotR, dotCol);
        roundedRect(ctx, dotCx - dotR, dotCy - dotR, dotR * 2, dotR * 2, dotR, dotCol);
        roundedRect(ctx, dotCx - dotR, dotCy + dotSpacing - dotR, dotR * 2, dotR * 2, dotR, dotCol);

        // Toggle button (closer to settings button)
        float toggleW = 24, toggleH = 12;
        float toggleX = menuX - 6 - toggleW;
        float toggleY = cy + (CARD_H - toggleH) / 2f;
        drawToggleButton(ctx, toggleX, toggleY, toggleW, toggleH, anim);
    }

    /* ==================== Settings Panel ==================== */

    private void drawSettingsPanel(DrawContext ctx, int mouseX, int mouseY, float effectiveNavW) {
        if (settingsPanelAnim < 0.001f || settingPanelName == null) return;

        float panelY = y + HEADER_H + 6;
        float panelH = windowHeight - HEADER_H - 12;

        float panelX = x + windowWidth - PANEL_W * settingsPanelAnim;

        float clipLeft = x + effectiveNavW;
        float clipW = windowWidth - effectiveNavW;

        RenderUtil.scissor(ctx, (int) clipLeft, (int) panelY, Math.max(1, (int) clipW), Math.max(1, (int) panelH));

        // Panel background
        roundedRect(ctx, panelX, panelY, PANEL_W, panelH, 5, C_TITLE_BAR);

        // Title bar with back arrow "<"
        RenderUtil.text(ctx, "<", (int) (panelX + 8), (int) (panelY + 8), C_TEXT, false);
        RenderUtil.text(ctx, settingPanelName, (int) (panelX + 22), (int) (panelY + 10), C_TEXT, false);

        // Divider
        rect(ctx, panelX, panelY + 24, PANEL_W, 1, C_DIVIDER);

        // Content background
        float contentY = panelY + 26;
        rect(ctx, panelX, contentY, PANEL_W, panelH - 26, C_SETTING_BG);

        float contentClipX = Math.max(panelX + 2, clipLeft);
        float contentClipRight = Math.min(panelX + PANEL_W - 2, x + windowWidth);
        float contentClipW = contentClipRight - contentClipX;
        float contentClipH = panelH - (contentY - panelY);

        if (contentClipW > 0 && contentClipH > 0) {
            RenderUtil.scissor(ctx, (int) contentClipX, (int) contentY,
                    Math.max(1, (int) contentClipW), Math.max(1, (int) contentClipH));

            List<Setting<?>> values = getSettingsForPanel();

            // Compute total content height for scroll bounds
            float totalContentH = 8;
            for (Setting<?> value : values) {
                totalContentH += settingHeight(value);
            }

            float maxSettingsScroll = Math.max(0, totalContentH - contentClipH);
            settingsScrollTarget = Math.max(0, Math.min(maxSettingsScroll, settingsScrollTarget));
            settingsScrollY = animLerp(settingsScrollY, settingsScrollTarget, 0.25f);

            float sy = contentY + 8 - settingsScrollY;

            for (Setting<?> value : values) {
                if (sy > contentY + contentClipH + 30) break;
                if (value instanceof BooleanSetting) {
                    sy = drawBooleanSetting(ctx, (BooleanSetting) value, panelX, sy, PANEL_W, mouseX, mouseY);
                } else if (value instanceof DoubleSetting) {
                    sy = drawDoubleSetting(ctx, (DoubleSetting) value, panelX, sy, PANEL_W, mouseX, mouseY);
                } else if (value instanceof IntegerSetting) {
                    sy = drawIntSetting(ctx, (IntegerSetting) value, panelX, sy, PANEL_W, mouseX, mouseY);
                } else if (value instanceof EnumSetting) {
                    sy = drawEnumSetting(ctx, (EnumSetting<?>) value, panelX, sy, PANEL_W, mouseX, mouseY);
                } else if (value instanceof ColorSetting) {
                    sy = drawColorSetting(ctx, (ColorSetting) value, panelX, sy, PANEL_W, mouseX, mouseY);
                } else if (value instanceof StringSetting) {
                    sy = drawStringSetting(ctx, (StringSetting) value, panelX, sy, PANEL_W, mouseX, mouseY);
                } else if (value instanceof StringListSetting) {
                    sy = drawStringListSetting(ctx, (StringListSetting) value, panelX, sy, PANEL_W, mouseX, mouseY);
                } else {
                    sy += 22;
                }
            }
        }

        RenderUtil.stopScissor(ctx);
    }

    private float drawBooleanSetting(DrawContext ctx, BooleanSetting value, float px, float sy, float pw, int mouseX, int mouseY) {
        boolean val = value.getValue();
        RenderUtil.text(ctx, value.getName(), (int) (px + 8), (int) (sy + 2), val ? C_TEXT : C_TEXT_DIM, false);

        float tw = 28, th = 14;
        float tx = px + pw - 8 - tw;
        float ty = sy + 1;

        float anim = toggleAnims.getOrDefault(value, val ? 1f : 0f);
        anim = animLerp(anim, val ? 1f : 0f, 0.25f);
        toggleAnims.put(value, anim);

        drawToggleButton(ctx, tx, ty, tw, th, anim);
        return sy + 22;
    }

    private float drawDoubleSetting(DrawContext ctx, DoubleSetting value, float px, float sy, float pw, int mouseX, int mouseY) {
        RenderUtil.text(ctx, value.getName(), (int) (px + 8), (int) sy, C_TEXT_DIMMER, false);
        String valStr = String.format("%.1f", value.getValue());
        float valW = RenderUtil.textWidth(valStr);
        RenderUtil.text(ctx, valStr, (int) (px + pw - 8 - valW), (int) sy, C_TEXT_DIM, false);

        sy += 14;

        float trackX = px + 8;
        float trackW = pw - 16;
        float trackH = 3;
        float trackY = sy + 3;

        roundedRect(ctx, trackX, trackY, trackW, trackH, 1.5f, C_TOGGLE_OFF);

        double pct = (value.getMaximum() == value.getMinimum())
                ? 0 : (value.getValue() - value.getMinimum()) / (value.getMaximum() - value.getMinimum());
        float fillW = (float) (trackW * Math.max(0, Math.min(1, pct)));
        roundedRect(ctx, trackX, trackY, fillW, trackH, 1.5f, C_FOCUS);

        float knobX = trackX + fillW - 4;
        roundedRect(ctx, knobX, trackY - 2, 8, 8, 4, C_TEXT);

        if (draggingNumber == value) {
            float rel = (mouseX - trackX) / trackW;
            rel = Math.max(0, Math.min(1, rel));
            double newVal = value.getMinimum() + rel * (value.getMaximum() - value.getMinimum());
            value.setValue(newVal);
        }

        return sy + 14;
    }

    private float drawIntSetting(DrawContext ctx, IntegerSetting value, float px, float sy, float pw, int mouseX, int mouseY) {
        RenderUtil.text(ctx, value.getName(), (int) (px + 8), (int) sy, C_TEXT_DIMMER, false);
        String valStr = String.valueOf(value.getValue());
        float valW = RenderUtil.textWidth(valStr);
        RenderUtil.text(ctx, valStr, (int) (px + pw - 8 - valW), (int) sy, C_TEXT_DIM, false);

        sy += 14;

        float trackX = px + 8;
        float trackW = pw - 16;
        float trackH = 3;
        float trackY = sy + 3;

        roundedRect(ctx, trackX, trackY, trackW, trackH, 1.5f, C_TOGGLE_OFF);

        double pct = (value.getMaximum() == value.getMinimum())
                ? 0 : (value.getValue() - value.getMinimum()) / (double) (value.getMaximum() - value.getMinimum());
        float fillW = (float) (trackW * Math.max(0, Math.min(1, pct)));
        roundedRect(ctx, trackX, trackY, fillW, trackH, 1.5f, C_FOCUS);

        float knobX = trackX + fillW - 4;
        roundedRect(ctx, knobX, trackY - 2, 8, 8, 4, C_TEXT);

        if (draggingNumber == value) {
            float rel = (mouseX - trackX) / trackW;
            rel = Math.max(0, Math.min(1, rel));
            int newVal = (int) Math.round(value.getMinimum() + rel * (value.getMaximum() - value.getMinimum()));
            value.setValue(newVal);
        }

        return sy + 14;
    }

    @SuppressWarnings("rawtypes")
    private float drawEnumSetting(DrawContext ctx, EnumSetting<?> value, float px, float sy, float pw, int mouseX, int mouseY) {
        boolean expanded = (expandedDropdown == value);

        RenderUtil.text(ctx, value.getName(), (int) (px + 8), (int) sy, C_TEXT_DIMMER, false);

        float boxX = px + 8;
        float boxW = pw - 16;
        float boxH = 18;
        float boxY = sy + 13;

        boolean boxHovered = isHovering(mouseX, mouseY, boxX, boxY, boxX + boxW, boxY + boxH);
        roundedRect(ctx, boxX, boxY, boxW, boxH, 3, C_DROPDOWN);

        String cur = String.valueOf(value.getValue());
        RenderUtil.text(ctx, cur, (int) (boxX + 6), (int) (boxY + 5), C_TEXT, false);

        String arrow = expanded ? "v" : "^";
        RenderUtil.text(ctx, arrow, (int) (boxX + boxW - 12), (int) (boxY + 5), C_TEXT_DIM, false);

        float result = sy + 13 + boxH + 6;

        if (expanded) {
            float optY = boxY + boxH + 1;
            for (Object mode : value.getModes()) {
                boolean optHovered = isHovering(mouseX, mouseY, boxX, optY, boxX + boxW, optY + boxH);
                boolean isCurrent = String.valueOf(mode).equals(cur);

                if (optHovered) {
                    roundedRect(ctx, boxX, optY, boxW, boxH, 3, C_MENU_HOVER);
                }
                RenderUtil.text(ctx, String.valueOf(mode), (int) (boxX + 6), (int) (optY + 5), isCurrent ? C_FOCUS : C_TEXT_DIM, false);
                optY += boxH;
            }
            result = optY + 3;
        }

        return result;
    }

    private float drawColorSetting(DrawContext ctx, ColorSetting value, float px, float sy, float pw, int mouseX, int mouseY) {
        boolean val = true;
        RenderUtil.text(ctx, value.getName(), (int) (px + 8), (int) (sy + 2), C_TEXT_DIM, false);

        float sw = 20, sh = 14;
        float sx = px + pw - 8 - sw;
        float sy2 = sy + 1;
        roundedRect(ctx, sx, sy2, sw, sh, 3, value.getRgb());
        roundedRect(ctx, sx, sy2, sw, sh, 3, ColorUtil.withAlpha(C_DIVIDER, 255));
        rect(ctx, sx + 1, sy2 + 1, sw - 2, sh - 2, value.getRgb());
        return sy + 22;
    }

    private float drawStringSetting(DrawContext ctx, StringSetting value, float px, float sy, float pw, int mouseX, int mouseY) {
        RenderUtil.text(ctx, value.getName(), (int) (px + 8), (int) sy, C_TEXT_DIMMER, false);

        float boxX = px + 8;
        float boxW = pw - 16;
        float boxH = 18;
        float boxY = sy + 13;

        roundedRect(ctx, boxX, boxY, boxW, boxH, 3, C_DROPDOWN);
        String v = value.getValue() == null ? "" : value.getValue();
        RenderUtil.text(ctx, v, (int) (boxX + 6), (int) (boxY + 5), C_TEXT, false);
        return sy + 13 + boxH + 6;
    }

    private float drawStringListSetting(DrawContext ctx, StringListSetting value, float px, float sy, float pw, int mouseX, int mouseY) {
        boolean expanded = (expandedDropdown == value);

        RenderUtil.text(ctx, value.getName(), (int) (px + 8), (int) sy, C_TEXT_DIMMER, false);

        float boxX = px + 8;
        float boxW = pw - 16;
        float boxH = 18;
        float boxY = sy + 13;

        boolean boxHovered = isHovering(mouseX, mouseY, boxX, boxY, boxX + boxW, boxY + boxH);
        roundedRect(ctx, boxX, boxY, boxW, boxH, 3, C_DROPDOWN);

        String cur = value.getValue() == null ? "" : value.getValue();
        if (cur.isEmpty()) cur = "(none)";
        RenderUtil.text(ctx, cur, (int) (boxX + 6), (int) (boxY + 5), C_TEXT, false);

        String arrow = expanded ? "v" : "^";
        RenderUtil.text(ctx, arrow, (int) (boxX + boxW - 12), (int) (boxY + 5), C_TEXT_DIM, false);

        float result = sy + 13 + boxH + 6;

        if (expanded) {
            float optY = boxY + boxH + 1;
            for (String mode : value.getModes()) {
                boolean optHovered = isHovering(mouseX, mouseY, boxX, optY, boxX + boxW, optY + boxH);
                boolean isCurrent = mode.equals(value.getValue());

                if (optHovered) {
                    roundedRect(ctx, boxX, optY, boxW, boxH, 3, C_MENU_HOVER);
                }
                RenderUtil.text(ctx, mode, (int) (boxX + 6), (int) (optY + 5), isCurrent ? C_FOCUS : C_TEXT_DIM, false);
                optY += boxH;
            }
            result = optY + 3;
        }

        return result;
    }

    /* ==================== Toggle Button ==================== */

    private void drawToggleButton(DrawContext ctx, float bx, float by, float w, float h, float anim) {
        int bg = ColorUtil.lerp(C_TOGGLE_OFF, C_FOCUS, anim);
        roundedRect(ctx, bx, by, w, h, h / 2f, bg);

        float knobSize = h - 4;
        float knobX = bx + 2 + (w - knobSize - 4) * anim;
        roundedRect(ctx, knobX, by + 2, knobSize, knobSize, knobSize / 2f, C_TEXT);
    }

    /* ============================================================= */
    /*                            INPUT                               */
    /* ============================================================= */

    @Override
    public boolean mouseClicked(Click click, boolean doubled) {
        if (click.button() != 0) return false;
        float mouseX = (float) click.x();
        float mouseY = (float) click.y();

        // Resize handle
        if (isHovering(mouseX, mouseY,
                x + windowWidth - 10, y + windowHeight - 10,
                x + windowWidth, y + windowHeight)) {
            dragResize = true;
            resizeStartX = mouseX;
            resizeStartY = mouseY;
            resizeStartW = windowWidth;
            resizeStartH = windowHeight;
            return true;
        }

        // Header drag area
        if (isHovering(mouseX, mouseY, x, y, x + windowWidth, y + HEADER_H)) {
            float btnX = x + windowWidth - 20;
            // Global settings (m)
            if (isHovering(mouseX, mouseY, btnX, y + 8, btnX + 16, y + 24)) {
                if (settingPanelOpened && "Global".equals(settingPanelName)) {
                    settingPanelOpened = false;
                } else {
                    openGlobalSettings();
                }
                return true;
            }
            btnX -= 18;
            // Cloud (y) - not implemented (matches Flux behavior)
            if (isHovering(mouseX, mouseY, btnX, y + 8, btnX + 16, y + 24)) {
                return true;
            }
            btnX -= 18;
            // Mode switch (c) - no PlayMode in SkyblockLite; no-op (matches Flux's cloud behavior)
            if (isHovering(mouseX, mouseY, btnX, y + 8, btnX + 16, y + 24)) {
                return true;
            }

            dragging = true;
            dragX = mouseX - x;
            dragY = mouseY - y;
            return true;
        }

        // Settings panel (if visible)
        if (settingsPanelAnim > 0.5f && settingPanelName != null) {
            float panelX = x + windowWidth - PANEL_W;
            float panelY = y + HEADER_H + 6;
            float panelH = windowHeight - HEADER_H - 12;

            if (isHovering(mouseX, mouseY, panelX, panelY, panelX + PANEL_W, panelY + panelH)) {
                handleSettingsPanelClick(mouseX, mouseY, panelX, panelY, panelH);
                return true;
            }
        }

        // Close dropdown if clicking outside
        if (expandedDropdown != null) {
            expandedDropdown = null;
            return true;
        }

        // Category navigation
        float effectiveNavW = NAV_W * navAnim;
        if (navAnim > 0.5f) {
            float navY = y + HEADER_H + 6;
            Category[] cats = getDisplayCategories();
            float itemH = 22;
            float cy = navY;
            for (Category c : cats) {
                if (isHovering(mouseX, mouseY, x, cy, x + effectiveNavW, cy + itemH)) {
                    if (currentCategory != c) {
                        currentCategory = c;
                        moduleScrollTarget = 0;
                    }
                    return true;
                }
                cy += itemH;
            }
        }

        // Module cards
        float listX = x + effectiveNavW;
        float listY = y + HEADER_H + 6;
        float listH = windowHeight - HEADER_H - 12;
        float panelOffset = (PANEL_W + 4) * settingsPanelAnim;
        float listW = windowWidth - effectiveNavW - panelOffset - 4;
        if (listW < 60) listW = 60;

        List<Module> modules = getModulesInCurrentCategory();

        float cardW = listW - CARD_SIDE_PAD * 2;
        float cardX = listX + CARD_SIDE_PAD;
        float cardY = listY - moduleScrollY;

        for (Module module : modules) {
            if (cardY + CARD_H < listY || cardY > listY + listH) {
                cardY += CARD_H + CARD_SPACING;
                continue;
            }

            if (isHovering(mouseX, mouseY, cardX, cardY, cardX + cardW, cardY + CARD_H)) {
                float menuW = 20;
                float menuX = cardX + cardW - menuW;
                if (isHovering(mouseX, mouseY, menuX, cardY, menuX + menuW, cardY + CARD_H)) {
                    settingPanelOpened = true;
                    settingPanelName = module.getName();
                    selectedModule = module;
                    expandedDropdown = null;
                    settingsScrollTarget = 0;
                    settingsScrollY = 0;
                    return true;
                }
                module.toggle();
                return true;
            }
            cardY += CARD_H + CARD_SPACING;
        }
        return false;
    }

    private void openGlobalSettings() {
        settingPanelOpened = true;
        settingPanelName = "Global";
        selectedModule = null;
        expandedDropdown = null;
        settingsScrollTarget = 0;
        settingsScrollY = 0;
    }

    private void handleSettingsPanelClick(float mouseX, float mouseY, float panelX, float panelY, float panelH) {
        // Back button
        if (isHovering(mouseX, mouseY, panelX + 4, panelY + 4, panelX + 24, panelY + 22)) {
            settingPanelOpened = false;
            return;
        }

        float contentY = panelY + 26;
        List<Setting<?>> values = getSettingsForPanel();
        float sy = contentY + 8 - settingsScrollY;

        for (Setting<?> value : values) {
            if (value instanceof BooleanSetting) {
                BooleanSetting bv = (BooleanSetting) value;
                float tw = 28, th = 14;
                float tx = panelX + PANEL_W - 8 - tw;
                float ty = sy + 1;
                if (isHovering(mouseX, mouseY, tx, ty, tx + tw, ty + th)) {
                    bv.toggle();
                }
                sy += 22;
            } else if (value instanceof DoubleSetting) {
                DoubleSetting dv = (DoubleSetting) value;
                float trackX = panelX + 8;
                float trackW = PANEL_W - 16;
                float trackY = sy + 17;
                if (isHovering(mouseX, mouseY, trackX - 4, trackY - 4, trackX + trackW + 4, trackY + 8)) {
                    draggingNumber = dv;
                    float rel = (mouseX - trackX) / trackW;
                    rel = Math.max(0, Math.min(1, rel));
                    double newVal = dv.getMinimum() + rel * (dv.getMaximum() - dv.getMinimum());
                    dv.setValue(newVal);
                }
                sy += 28;
            } else if (value instanceof IntegerSetting) {
                IntegerSetting iv = (IntegerSetting) value;
                float trackX = panelX + 8;
                float trackW = PANEL_W - 16;
                float trackY = sy + 17;
                if (isHovering(mouseX, mouseY, trackX - 4, trackY - 4, trackX + trackW + 4, trackY + 8)) {
                    draggingNumber = iv;
                    float rel = (mouseX - trackX) / trackW;
                    rel = Math.max(0, Math.min(1, rel));
                    int newVal = (int) Math.round(iv.getMinimum() + rel * (iv.getMaximum() - iv.getMinimum()));
                    iv.setValue(newVal);
                }
                sy += 28;
            } else if (value instanceof EnumSetting) {
                EnumSetting<?> mv = (EnumSetting<?>) value;
                float boxX = panelX + 8;
                float boxW = PANEL_W - 16;
                float boxH = 18;
                float boxY = sy + 13;

                if (expandedDropdown == mv) {
                    boolean clickedHeader = isHovering(mouseX, mouseY, boxX, boxY, boxX + boxW, boxY + boxH);
                    if (clickedHeader) {
                        expandedDropdown = null;
                    } else {
                        float optY = boxY + boxH + 1;
                        for (Object mode : mv.getModes()) {
                            if (isHovering(mouseX, mouseY, boxX, optY, boxX + boxW, optY + boxH)) {
                                setEnumValue(mv, mode);
                                expandedDropdown = null;
                                return;
                            }
                            optY += boxH;
                        }
                        expandedDropdown = null;
                    }
                } else {
                    if (isHovering(mouseX, mouseY, boxX, boxY, boxX + boxW, boxY + boxH)) {
                        expandedDropdown = mv;
                    }
                }

                sy += settingHeight(mv);
            } else if (value instanceof StringListSetting) {
                StringListSetting mv = (StringListSetting) value;
                float boxX = panelX + 8;
                float boxW = PANEL_W - 16;
                float boxH = 18;
                float boxY = sy + 13;

                if (expandedDropdown == mv) {
                    boolean clickedHeader = isHovering(mouseX, mouseY, boxX, boxY, boxX + boxW, boxY + boxH);
                    if (clickedHeader) {
                        expandedDropdown = null;
                    } else {
                        float optY = boxY + boxH + 1;
                        for (String mode : mv.getModes()) {
                            if (isHovering(mouseX, mouseY, boxX, optY, boxX + boxW, optY + boxH)) {
                                mv.setValue(mode);
                                expandedDropdown = null;
                                return;
                            }
                            optY += boxH;
                        }
                        expandedDropdown = null;
                    }
                } else {
                    if (isHovering(mouseX, mouseY, boxX, boxY, boxX + boxW, boxY + boxH)) {
                        expandedDropdown = mv;
                    }
                }

                sy += settingHeight(mv);
            } else {
                sy += settingHeight(value);
            }
        }
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private void setEnumValue(EnumSetting es, Object mode) {
        es.setValue((Enum) mode);
    }

    @Override
    public boolean mouseDragged(Click click, double offsetX, double offsetY) {
        if (click.button() != 0) return false;
        float mouseX = (float) click.x();
        float mouseY = (float) click.y();
        if (dragging) {
            x = mouseX - dragX;
            y = mouseY - dragY;
            return true;
        }
        if (dragResize) {
            float dx = mouseX - resizeStartX;
            float dy = mouseY - resizeStartY;
            windowWidth = Math.max(MIN_W, resizeStartW + dx);
            windowHeight = Math.max(MIN_H, resizeStartH + dy);
            return true;
        }
        return false;
    }

    @Override
    public boolean mouseReleased(Click click) {
        if (click.button() == 0) {
            dragging = false;
            dragResize = false;
            draggingNumber = null;
        }
        return super.mouseReleased(click);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
        float effectiveNavW = NAV_W * navAnim;
        float listX = x + effectiveNavW;
        float listY = y + HEADER_H + 6;
        float listH = windowHeight - HEADER_H - 12;
        float panelOffset = (PANEL_W + 4) * settingsPanelAnim;
        float listW = windowWidth - effectiveNavW - panelOffset - 4;
        if (listW < 60) listW = 60;

        float amt = (float) (-verticalAmount * 12);

        if (settingsPanelAnim > 0.5f && settingPanelName != null) {
            float panelX = x + windowWidth - PANEL_W;
            if (mouseX >= panelX && mouseX <= panelX + PANEL_W && mouseY >= listY && mouseY <= listY + listH) {
                settingsScrollTarget -= amt;
                return true;
            }
        }

        if (mouseX >= listX && mouseX <= listX + listW && mouseY >= listY && mouseY <= listY + listH) {
            moduleScrollTarget -= amt;
            return true;
        }
        return false;
    }

    @Override
    public boolean keyPressed(KeyInput input) {
        if (input.key() == GLFW.GLFW_KEY_ESCAPE) {
            close();
            return true;
        }
        return super.keyPressed(input);
    }

    /* ============================================================= */
    /*                          HELPERS                               */
    /* ============================================================= */

    private Category[] getDisplayCategories() {
        Category[] all = Category.values();
        List<Category> result = new ArrayList<>();
        for (Category c : all) {
            boolean hasVisible = false;
            for (Module m : SkyblockLiteClient.getInstance().getModuleManager().getModules()) {
                if (m.getCategory() == c) { hasVisible = true; break; }
            }
            if (hasVisible) result.add(c);
        }
        return result.toArray(new Category[0]);
    }

    private List<Module> getModulesInCurrentCategory() {
        return SkyblockLiteClient.getInstance().getModuleManager().getModulesByCategory(currentCategory);
    }

    private List<Setting<?>> getSettingsForPanel() {
        if (selectedModule != null) return selectedModule.getAllSettings();
        return new ArrayList<>(); // Global: no values in SkyblockLite
    }

    private float settingHeight(Setting<?> value) {
        if (value instanceof BooleanSetting) return 22;
        if (value instanceof DoubleSetting) return 28;
        if (value instanceof IntegerSetting) return 28;
        if (value instanceof EnumSetting) {
            EnumSetting<?> mv = (EnumSetting<?>) value;
            if (expandedDropdown == mv) return 13 + 18 + 1 + mv.getModes().size() * 18 + 3;
            return 13 + 18 + 6;
        }
        if (value instanceof ColorSetting) return 22;
        if (value instanceof StringSetting) return 13 + 18 + 6;
        if (value instanceof StringListSetting) {
            StringListSetting mv = (StringListSetting) value;
            if (expandedDropdown == mv) return 13 + 18 + 1 + mv.getModes().size() * 18 + 3;
            return 13 + 18 + 6;
        }
        return 22;
    }

    private boolean isHovering(float mouseX, float mouseY, float x1, float y1, float x2, float y2) {
        return mouseX >= x1 && mouseX <= x2 && mouseY >= y1 && mouseY <= y2;
    }

    private boolean isMouseDown() {
        try {
            if (this.client == null || this.client.getWindow() == null) return false;
            return org.lwjgl.glfw.GLFW.glfwGetMouseButton(this.client.getWindow().getHandle(), GLFW.GLFW_MOUSE_BUTTON_LEFT) == GLFW.GLFW_PRESS;
        } catch (Throwable t) {
            return false;
        }
    }

    private float animLerp(float current, float target, float speed) {
        return current + (target - current) * Math.min(1f, speed);
    }

    private void markDirty() {
        ConfigManager cm = ConfigManager.getInstance();
        if (cm != null) cm.markDirty();
    }

    /* ---- primitive draw helpers (DrawContext based) ---- */

    private void rect(DrawContext ctx, float rx, float ry, float w, float h, int color) {
        if (w <= 0 || h <= 0) return;
        ctx.fill((int) rx, (int) ry, (int) (rx + w), (int) (ry + h), color);
    }

    private void roundedRect(DrawContext ctx, float rx, float ry, float w, float h, float radius, int color) {
        if (w <= 0 || h <= 0) return;
        radius = Math.min(radius, Math.min(w, h) / 2f);
        int r = (int) Math.ceil(radius);
        int W = (int) Math.ceil(w);
        int H = (int) Math.ceil(h);
        if (r <= 0) {
            ctx.fill((int) rx, (int) ry, (int) rx + W, (int) ry + H, color);
            return;
        }
        for (int yy = 0; yy < H; yy++) {
            float inset = 0;
            if (yy < r) {
                float d = radius - (yy + 0.5f);
                float cw = (float) Math.sqrt(Math.max(0, radius * radius - d * d));
                inset = radius - cw;
            } else if (yy >= H - r) {
                float d = radius - (H - yy - 0.5f);
                float cw = (float) Math.sqrt(Math.max(0, radius * radius - d * d));
                inset = radius - cw;
            }
            int xStart = (int) (rx + inset);
            int xEnd = (int) (rx + W - inset);
            if (xEnd > xStart) {
                ctx.fill(xStart, (int) ry + yy, xEnd, (int) ry + yy + 1, color);
            }
        }
    }

    private void roundedRectLeft(DrawContext ctx, float rx, float ry, float w, float h, float radius, int color) {
        if (w <= 0 || h <= 0) return;
        roundedRect(ctx, rx, ry, w, h, radius, color);
        rect(ctx, rx + w - radius, ry, radius, h, color);
    }

    private void roundedRectRight(DrawContext ctx, float rx, float ry, float w, float h, float radius, int color) {
        if (w <= 0 || h <= 0) return;
        roundedRect(ctx, rx, ry, w, h, radius, color);
        rect(ctx, rx, ry, radius, h, color);
    }
}
