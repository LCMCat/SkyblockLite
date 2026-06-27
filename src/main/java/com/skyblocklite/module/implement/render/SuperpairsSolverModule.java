package com.skyblocklite.module.implement.render;

import com.skyblocklite.module.Category;
import com.skyblocklite.module.Module;
import com.skyblocklite.module.settings.BooleanSetting;
import com.skyblocklite.module.settings.SettingGroup;
import net.minecraft.client.gui.screen.ingame.GenericContainerScreen;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.screen.GenericContainerScreenHandler;
import net.minecraft.screen.slot.Slot;
import net.minecraft.util.collection.DefaultedList;

import java.util.*;

/**
 * Renders colour highlights on matching Superpairs slots so the player can
 * easily identify pairs.  Ported from Danker's SkyblockMod SuperpairsSolver
 * to Fabric 1.21.10 / Yarn mappings.
 */
public class SuperpairsSolverModule extends Module {

    private final BooleanSetting showTooltip = new BooleanSetting("Show Tooltip", "Show remembered item name on stained-glass tooltip", true);
    private final SettingGroup general = register("General", showTooltip);

    /** Remembers the item hidden behind each slot, indexed by slot id (0–53). */
    private ItemStack[] rememberedSlots = new ItemStack[54];

    /** Tracks the last open screen so we can reset on change. */
    private GenericContainerScreen lastScreen;

    public SuperpairsSolverModule() {
        super("SuperpairsSolver", "Highlights matching Superpairs slots", Category.RENDER);
    }

    @Override
    public void onEnable() {
        rememberedSlots = new ItemStack[54];
        lastScreen = null;
    }

    @Override
    public void onDisable() {
        rememberedSlots = new ItemStack[54];
        lastScreen = null;
    }

    @Override
    public void onTick() {
        if (mc.player == null) return;

        // Reset when screen changes
        if (mc.currentScreen != lastScreen) {
            lastScreen = null;
            if (mc.currentScreen instanceof GenericContainerScreen container) {
                String chestName = container.getTitle().getString();
                if (chestName.startsWith("Superpairs (")) {
                    lastScreen = container;
                    rememberedSlots = new ItemStack[54];
                }
            }
            if (mc.currentScreen == null) {
                rememberedSlots = new ItemStack[54];
            }
        }

        if (!(mc.currentScreen instanceof GenericContainerScreen container)) return;
        String chestName = container.getTitle().getString();
        if (!chestName.startsWith("Superpairs (")) return;

        if (!(mc.player.currentScreenHandler instanceof GenericContainerScreenHandler handler)) return;
        DefaultedList<Slot> invSlots = handler.slots;

        // Record items in slots (skip stained glass / stained glass pane / Instant Find / Gained)
        for (int i = 0; i < Math.min(54, invSlots.size()); i++) {
            ItemStack stack = invSlots.get(i).getStack();
            if (stack.isEmpty()) continue;

            if (isStainedGlass(stack.getItem())) continue;

            String itemName = stack.getName().getString();
            if (itemName.contains("Instant Find") || itemName.contains("Gained +")) continue;

            if (stack.getCount() > 1) {
                itemName = stack.getCount() + " " + itemName;
            }

            if (rememberedSlots[i] != null) continue;
            rememberedSlots[i] = stack.copy();
        }
    }

    private static boolean isStainedGlass(Item item) {
        return item == Items.WHITE_STAINED_GLASS || item == Items.ORANGE_STAINED_GLASS
                || item == Items.MAGENTA_STAINED_GLASS || item == Items.LIGHT_BLUE_STAINED_GLASS
                || item == Items.YELLOW_STAINED_GLASS || item == Items.LIME_STAINED_GLASS
                || item == Items.PINK_STAINED_GLASS || item == Items.GRAY_STAINED_GLASS
                || item == Items.LIGHT_GRAY_STAINED_GLASS || item == Items.CYAN_STAINED_GLASS
                || item == Items.PURPLE_STAINED_GLASS || item == Items.BLUE_STAINED_GLASS
                || item == Items.BROWN_STAINED_GLASS || item == Items.GREEN_STAINED_GLASS
                || item == Items.RED_STAINED_GLASS || item == Items.BLACK_STAINED_GLASS
                || item == Items.WHITE_STAINED_GLASS_PANE || item == Items.ORANGE_STAINED_GLASS_PANE
                || item == Items.MAGENTA_STAINED_GLASS_PANE || item == Items.LIGHT_BLUE_STAINED_GLASS_PANE
                || item == Items.YELLOW_STAINED_GLASS_PANE || item == Items.LIME_STAINED_GLASS_PANE
                || item == Items.PINK_STAINED_GLASS_PANE || item == Items.GRAY_STAINED_GLASS_PANE
                || item == Items.LIGHT_GRAY_STAINED_GLASS_PANE || item == Items.CYAN_STAINED_GLASS_PANE
                || item == Items.PURPLE_STAINED_GLASS_PANE || item == Items.BLUE_STAINED_GLASS_PANE
                || item == Items.BROWN_STAINED_GLASS_PANE || item == Items.GREEN_STAINED_GLASS_PANE
                || item == Items.RED_STAINED_GLASS_PANE || item == Items.BLACK_STAINED_GLASS_PANE;
    }

    // ======================== Data access for Mixin ========================

    /**
     * Returns matching slot groups for the current Superpairs screen.
     * Each entry maps a group of slot indices that share the same hidden item.
     * Only groups with 2+ matches are returned.
     */
    public List<SlotMatch> getMatches() {
        if (!isEnabled()) return List.of();

        List<SlotMatch> result = new ArrayList<>();
        LinkedHashMap<String, Set<Integer>> matches = new LinkedHashMap<>();

        for (int i = 0; i < rememberedSlots.length; i++) {
            ItemStack itemStack = rememberedSlots[i];
            if (itemStack == null) continue;

            String itemName = itemStack.getName().getString();
            if (itemStack.getCount() > 1) {
                itemName = itemStack.getCount() + " " + itemName;
            }
            String key = itemName + "|" + itemStack.getItem().toString();
            matches.computeIfAbsent(key, k -> new LinkedHashSet<>());
            matches.get(key).add(i);
        }

        int colorIdx = 0;
        for (Set<Integer> slotSet : matches.values()) {
            if (slotSet.size() < 2) continue;
            result.add(new SlotMatch(slotSet, COLORS[colorIdx % COLORS.length]));
            colorIdx++;
        }
        return result;
    }

    /**
     * Returns the remembered item name for a slot, or null if none.
     */
    public String getRememberedItemName(int slotIndex) {
        if (!isEnabled() || !showTooltip.getValue()) return null;
        if (slotIndex < 0 || slotIndex >= rememberedSlots.length) return null;
        ItemStack stack = rememberedSlots[slotIndex];
        if (stack == null) return null;
        return stack.getName().getString();
    }

    public static SuperpairsSolverModule getInstance() {
        return (SuperpairsSolverModule) com.skyblocklite.SkyblockLiteClient.getInstance()
                .getModuleManager().getModule("SuperpairsSolver").orElse(null);
    }

    // Colour palette (same as original Danker's mod), ARGB format with alpha=0x64=100
    private static final int[] COLORS = {
            0x64FF0000, 0x640000FF, 0x6464B371, 0x64FF72FF,
            0x64FFC757, 0x647769C6, 0x6487C770, 0x64F025F0,
            0x64B284BE, 0x643F87A3, 0x64924A0A, 0x64FFFFFF,
            0x64D9FC8C, 0x64FF5252
    };

    /** A group of matching slot indices and the colour to highlight them with. */
    public record SlotMatch(Set<Integer> slotIndices, int color) {}
}
