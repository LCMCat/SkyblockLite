package com.skyblocklite.module.implement.macro;

import com.skyblocklite.module.Category;
import com.skyblocklite.module.Module;
import com.skyblocklite.module.settings.BooleanSetting;
import com.skyblocklite.module.settings.DoubleSetting;
import com.skyblocklite.module.settings.SettingGroup;
import net.minecraft.block.Blocks;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.ingame.GenericContainerScreen;
import net.minecraft.item.DyeItem;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.screen.GenericContainerScreenHandler;
import net.minecraft.screen.slot.Slot;
import net.minecraft.screen.slot.SlotActionType;
import net.minecraft.util.collection.DefaultedList;

import java.util.AbstractMap;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Automatically finishes Hypixel SkyBlock experiment tables
 * (Chronomatron / Ultrasequencer / Superpairs).
 *
 * Ported from Shimmer's ExperimentBot to Fabric 1.21.10 Yarn mappings.
 */
public class AutoExperimentModule extends Module {

    private final DoubleSetting delay = new DoubleSetting("Delay", "Click delay (ms)", 200.0, 0.0, 1000.0, 0.1);
    private final BooleanSetting autoExit = new BooleanSetting(
            "Auto Exit", "Auto exit experiment table when got all superpair clicks", true);
    private final SettingGroup general = register("General", delay, autoExit);

    private ExperimentType currentExperiment = ExperimentType.NONE;
    private boolean hasAdded = false;
    private int clicks = 0;
    private long lastClickTime = 0L;
    private final List<Map.Entry<Integer, String>> chronomatronOrder = new ArrayList<>(28);
    private int lastAdded = 0;
    private final HashMap<Integer, Integer> ultrasequencerOrder = new HashMap<>();
    private Screen lastTrackedScreen = null;

    public AutoExperimentModule() {
        super("AutoExperiment", "Auto finish experiment table", Category.MACRO);
    }

    @Override
    public void onEnable() {
        resetState();
        lastTrackedScreen = null;
    }

    @Override
    public void onDisable() {
        resetState();
        lastTrackedScreen = null;
    }

    @Override
    public void onTick() {
        if (mc.player == null || mc.interactionManager == null) return;

        // Detect screen open / change (port of OnScreenOpenEvent).
        if (mc.currentScreen != lastTrackedScreen) {
            lastTrackedScreen = mc.currentScreen;
            resetState();
            if (mc.currentScreen instanceof GenericContainerScreen container) {
                String chestName = container.getTitle().getString();
                if (chestName.contains("Chronomatron") && !chestName.contains("Sta")) {
                    currentExperiment = ExperimentType.CHRONOMATRON;
                } else if (chestName.contains("Ultrasequencer") && !chestName.contains("Sta")) {
                    currentExperiment = ExperimentType.ULTRASEQUENCER;
                } else if (chestName.startsWith("Superpairs (")) {
                    currentExperiment = ExperimentType.SUPERPAIRS;
                }
            }
        }

        if (!(mc.currentScreen instanceof GenericContainerScreen)) return;
        if (!(mc.player.currentScreenHandler instanceof GenericContainerScreenHandler)) return;
        GenericContainerScreenHandler handler = (GenericContainerScreenHandler) mc.player.currentScreenHandler;
        DefaultedList<Slot> invSlots = handler.slots;

        switch (currentExperiment) {
            case CHRONOMATRON -> handleChronomatron(invSlots, handler);
            case ULTRASEQUENCER -> handleUltrasequencer(invSlots, handler);
            // Superpairs original implementation was not present in the upstream source.
            case SUPERPAIRS, NONE -> {}
        }
    }

    private void handleChronomatron(DefaultedList<Slot> invSlots, GenericContainerScreenHandler handler) {
        ItemStack slot49 = invSlots.get(49).getStack();

        // When slot 49 holds GLOWSTONE and the previously-recorded wool is no longer
        // glowing, the demonstration round has finished -> allow recording the next one.
        if (!slot49.isEmpty() && slot49.getItem() == Item.fromBlock(Blocks.GLOWSTONE)
                && !invSlots.get(lastAdded).getStack().hasGlint()) {
            hasAdded = false;
            if (chronomatronOrder.size() > 12 && autoExit.getValue()) {
                mc.setScreen(null);
            }
        }

        // When slot 49 is a CLOCK and a slot in the play grid (10..43) is glowing,
        // record it as the next item in the Chronomatron sequence.
        if (!hasAdded && !slot49.isEmpty() && slot49.getItem() == Items.CLOCK) {
            Optional<Slot> opt = invSlots.stream()
                    .filter(it -> it.id >= 10 && it.id <= 43)
                    .filter(item -> item.getStack().hasGlint())
                    .findFirst();
            if (opt.isPresent()) {
                Slot slot = opt.get();
                chronomatronOrder.add(new AbstractMap.SimpleEntry<>(
                        slot.id, slot.getStack().getName().getString()));
                lastAdded = slot.id;
                hasAdded = true;
                clicks = 0;
            }
        }

        // Click through the recorded sequence.
        if (hasAdded && !slot49.isEmpty() && slot49.getItem() == Items.CLOCK
                && chronomatronOrder.size() > clicks
                && System.currentTimeMillis() - lastClickTime > delay.getValue()) {
            int slotId = chronomatronOrder.get(clicks).getKey();
            mc.interactionManager.clickSlot(handler.syncId, slotId, 0, SlotActionType.CLONE, mc.player);
            lastClickTime = System.currentTimeMillis();
            clicks++;
        }
    }

    private void handleUltrasequencer(DefaultedList<Slot> invSlots, GenericContainerScreenHandler handler) {
        ItemStack slot49 = invSlots.get(49).getStack();

        // CLOCK in slot 49 = player turn has ended, reset for the next round.
        if (!slot49.isEmpty() && slot49.getItem() == Items.CLOCK) {
            hasAdded = false;
        }

        // GLOWSTONE in slot 49 = demonstration phase; scan the grid for the order indicators.
        if (!hasAdded && !slot49.isEmpty() && slot49.getItem() == Item.fromBlock(Blocks.GLOWSTONE)) {
            if (!invSlots.get(44).hasStack()) return;
            ultrasequencerOrder.clear();
            invSlots.stream()
                    .filter(it -> it.id >= 9 && it.id <= 44)
                    .forEach(this::setUltrasequencerOrder);
            hasAdded = true;
            clicks = 0;
            if (ultrasequencerOrder.size() > 10 && autoExit.getValue()) {
                mc.setScreen(null);
            }
        }

        // Click the recorded slots in sequence.
        if (!slot49.isEmpty() && slot49.getItem() == Items.CLOCK
                && ultrasequencerOrder.containsKey(clicks)
                && System.currentTimeMillis() - lastClickTime > delay.getValue()) {
            Integer slotId = ultrasequencerOrder.get(clicks);
            if (slotId != null) {
                mc.interactionManager.clickSlot(handler.syncId, slotId, 0, SlotActionType.CLONE, mc.player);
            }
            lastClickTime = System.currentTimeMillis();
            clicks++;
        }
    }

    private void setUltrasequencerOrder(Slot slot) {
        ItemStack stack = slot.getStack();
        if (stack.isEmpty()) return;
        Item item = stack.getItem();
        if (item instanceof DyeItem || item == Items.LAPIS_LAZULI || item == Items.BONE_MEAL) {
            ultrasequencerOrder.put(stack.getCount() - 1, slot.id);
        }
    }

    private void resetState() {
        currentExperiment = ExperimentType.NONE;
        hasAdded = false;
        clicks = 0;
        lastClickTime = 0L;
        chronomatronOrder.clear();
        lastAdded = 0;
        ultrasequencerOrder.clear();
    }

    private enum ExperimentType {
        CHRONOMATRON,
        ULTRASEQUENCER,
        SUPERPAIRS,
        NONE
    }
}