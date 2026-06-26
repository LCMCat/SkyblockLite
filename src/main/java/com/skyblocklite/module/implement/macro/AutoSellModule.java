package com.skyblocklite.module.implement.macro;

import com.skyblocklite.SkyblockLiteClient;
import com.skyblocklite.module.Category;
import com.skyblocklite.module.Module;
import com.skyblocklite.module.settings.IntegerSetting;
import com.skyblocklite.module.settings.SettingGroup;
import com.skyblocklite.util.ChatUtils;
import net.minecraft.client.gui.screen.ingame.HandledScreen;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.screen.slot.SlotActionType;
import net.minecraft.text.Text;

/**
 * Automatically opens the Bazaar, sells inventory + sacks, then closes.
 * Can be toggled manually or triggered by InventoryFullFailsafe.
 *
 * Ported from Flexbone's Forge AutoSell to Fabric 1.21.10.
 */
public class AutoSellModule extends Module {

    private final IntegerSetting stepDelay = new IntegerSetting(
            "Step Delay (ms)", "Delay between each sell step", 1500, 200, 5000);
    private final IntegerSetting openDelay = new IntegerSetting(
            "Open Delay (ms)", "Delay before opening Bazaar", 1000, 200, 5000);
    private final SettingGroup general = register("General", stepDelay, openDelay);

    private Stage currentStage = Stage.NONE;
    private long stageStartTime = 0L;
    private boolean containerLoaded = false;
    private String containerTitle = "";

    /** Set by InventoryFullFailsafe to indicate the active macro should be re-enabled after sell. */
    private boolean reenableMacroAfter = false;

    /** @deprecated kept for source compatibility; aliases to {@link #setReenableMacroAfter(boolean)}. */
    @Deprecated
    public void setReenableAutoFishAfter(boolean value) { this.reenableMacroAfter = value; }

    public void setReenableMacroAfter(boolean value) { this.reenableMacroAfter = value; }

    public AutoSellModule() {
        super("AutoSell", "Automatically sell inventory at Bazaar.", Category.MACRO);
    }

    @Override
    public void onEnable() {
        currentStage = Stage.OPEN_BAZAAR;
        stageStartTime = System.currentTimeMillis();
        ChatUtils.sendSuccess("AutoSell started, opening Bazaar...");
    }

    @Override
    public void onDisable() {
        currentStage = Stage.NONE;
        containerLoaded = false;
        containerTitle = "";
        reenableMacroAfter = false;
    }

    @Override
    public void onTick() {
        if (mc.player == null || mc.world == null) return;

        updateContainerState();

        switch (currentStage) {
            case NONE -> {}

            case OPEN_BAZAAR -> {
                if (elapsed() >= openDelay.getValue()) {
                    if (mc.player != null && mc.getNetworkHandler() != null) {
                        mc.getNetworkHandler().sendChatCommand("bz");
                        ChatUtils.sendSuccess("Opening Bazaar...");
                        nextStage(Stage.SELL_INV);
                    }
                }
            }

            case SELL_INV -> {
                if (containerLoaded && containerTitle.contains("Bazaar") && elapsed() >= stepDelay.getValue()) {
                    clickSlot(47, 0, SlotActionType.PICKUP);
                    ChatUtils.sendSuccess("Clicking Sell Inventory...");
                    nextStage(Stage.SELL_INV_CONFIRM);
                }
            }

            case SELL_INV_CONFIRM -> {
                if (containerLoaded && containerTitle.contains("Are you sure?") && elapsed() >= stepDelay.getValue()) {
                    clickSlot(11, 0, SlotActionType.PICKUP);
                    ChatUtils.sendSuccess("Confirming sell...");
                    nextStage(Stage.SELL_SACK);
                }
            }

            case SELL_SACK -> {
                if (containerLoaded && containerTitle.contains("Bazaar") && elapsed() >= stepDelay.getValue()) {
                    // Check slot 48: if not a cauldron or has "No items could be matched to buyers!" lore, skip.
                    if (shouldSkipSellSack()) {
                        ChatUtils.sendSuccess("Sell Sack not available (no sack items), skipping...");
                        nextStage(Stage.CLOSE_MENU);
                    } else {
                        clickSlot(48, 0, SlotActionType.PICKUP);
                        ChatUtils.sendSuccess("Clicking Sell Sack...");
                        nextStage(Stage.SELL_SACK_CONFIRM);
                    }
                }
            }

            case SELL_SACK_CONFIRM -> {
                if (containerLoaded && containerTitle.contains("Are you sure?") && elapsed() >= stepDelay.getValue()) {
                    clickSlot(11, 0, SlotActionType.PICKUP);
                    ChatUtils.sendSuccess("Confirming sell...");
                    nextStage(Stage.CLOSE_MENU);
                }
            }

            case CLOSE_MENU -> {
                if (elapsed() >= openDelay.getValue()) {
                    if (mc.player != null) {
                        mc.player.closeHandledScreen();
                        ChatUtils.sendSuccess("Closing menu...");
                        finish();
                    }
                }
            }
        }
    }

    private void finish() {
        boolean reenable = reenableMacroAfter;
        setEnabled(false);
        if (reenable) {
            com.skyblocklite.module.Module am = com.skyblocklite.failsafe.FailsafeManager.getInstance().getActiveMacro();
            if (am != null) {
                am.setEnabled(true);
                ChatUtils.sendSuccess(am.getName() + " re-enabled after AutoSell.");
            } else {
                SkyblockLiteClient.getInstance().getModuleManager()
                        .getModule("AutoFish").ifPresent(m -> {
                            m.setEnabled(true);
                            ChatUtils.sendSuccess("AutoFish re-enabled after AutoSell.");
                        });
            }
            com.skyblocklite.failsafe.FailsafeManager.getInstance().notifyInventoryFullResolved();
        }
    }

    private void updateContainerState() {
        if (mc.currentScreen instanceof HandledScreen<?> handledScreen) {
            if (handledScreen.getTitle() != null) {
                containerTitle = handledScreen.getTitle().getString();
                if (mc.player != null && mc.player.currentScreenHandler != null) {
                    int containerSize = mc.player.currentScreenHandler.slots.size();
                    if (containerSize > 0) {
                        ItemStack lastSlotItem = mc.player.currentScreenHandler.getSlot(containerSize - 1).getStack();
                        containerLoaded = !lastSlotItem.isEmpty();
                    }
                }
            }
        } else {
            containerLoaded = false;
            containerTitle = "";
        }
    }

    private void clickSlot(int slotId, int mouseButton, SlotActionType clickType) {
        if (mc.player != null && mc.player.currentScreenHandler != null && mc.interactionManager != null) {
            mc.interactionManager.clickSlot(
                    mc.player.currentScreenHandler.syncId,
                    slotId,
                    mouseButton,
                    clickType,
                    mc.player
            );
        }
    }

    /**
     * Returns true if the SELL_SACK step should be skipped.
     * Skip when slot 48 is not a cauldron, or when its lore contains
     * "No items could be matched to buyers!".
     */
    private boolean shouldSkipSellSack() {
        if (mc.player == null || mc.player.currentScreenHandler == null) return true;
        int size = mc.player.currentScreenHandler.slots.size();
        if (48 >= size) return true;
        ItemStack stack = mc.player.currentScreenHandler.getSlot(48).getStack();
        if (stack.isEmpty()) return true;
        // Check if the item is a cauldron (Hypixel Bazaar sell-sack button uses a cauldron item)
        if (stack.getItem() != Items.CAULDRON) {
            return true;
        }
        // Check lore for "No items could be matched to buyers!"
        if (hasLoreContaining(stack, "No items could be matched to buyers!")) {
            return true;
        }
        return false;
    }

    private boolean hasLoreContaining(ItemStack stack, String needle) {
        if (mc.player == null || mc.world == null) return false;
        try {
            Item.TooltipContext ctx = Item.TooltipContext.create(mc.world);
            java.util.List<Text> tooltip = stack.getTooltip(ctx, mc.player, net.minecraft.item.tooltip.TooltipType.BASIC);
            if (tooltip == null) return false;
            for (Text line : tooltip) {
                if (line != null && line.getString() != null && line.getString().contains(needle)) {
                    return true;
                }
            }
        } catch (Throwable ignored) {}
        return false;
    }

    private long elapsed() {
        return System.currentTimeMillis() - stageStartTime;
    }

    private void nextStage(Stage next) {
        currentStage = next;
        stageStartTime = System.currentTimeMillis();
    }

    private enum Stage {
        NONE,
        OPEN_BAZAAR,
        SELL_INV,
        SELL_INV_CONFIRM,
        SELL_SACK,
        SELL_SACK_CONFIRM,
        CLOSE_MENU
    }
}
