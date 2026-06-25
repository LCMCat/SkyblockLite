package com.skyblocklite.failsafe.impl;

import com.skyblocklite.SkyblockLiteClient;
import com.skyblocklite.failsafe.EmergencyType;
import com.skyblocklite.failsafe.Failsafe;
import com.skyblocklite.failsafe.FailsafeLog;
import com.skyblocklite.failsafe.FailsafeManager;
import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.item.ItemStack;

/**
 * Detects when the player's inventory is (nearly) full.
 *
 * This is a special failsafe that does NOT go through the reaction playback pipeline.
 * Instead, FailsafeManager handles it by immediately disabling AutoFish and enabling
 * AutoSell. When AutoSell finishes, it re-enables AutoFish and calls
 * FailsafeManager.notifyInventoryFullResolved().
 *
 * Detection: counts non-empty slots in the player inventory (36 slots total).
 * Triggers when the count reaches the configurable threshold.
 */
public class InventoryFullFailsafe extends Failsafe {

    private final MinecraftClient mc = MinecraftClient.getInstance();

    private boolean triggered = false;

    @Override
    public int getPriority() { return 2; }

    @Override
    public EmergencyType getType() { return EmergencyType.INVENTORY_FULL; }

    @Override
    public void onTickDetection() {
        if (triggered) return;
        if (mc.player == null) return;

        int threshold = SkyblockLiteClient.getInstance().getInventoryFullThreshold();
        int filled = countFilledSlots();
        if (filled >= threshold) {
            triggered = true;
            FailsafeLog.getInstance().begin(getType().name());
            FailsafeLog.getInstance().log("Detection",
                    "Inventory full: " + filled + "/36 slots filled (threshold=" + threshold + ")");
            possibleDetection();
        }
    }

    private int countFilledSlots() {
        if (mc.player == null || mc.player.getInventory() == null) return 0;
        PlayerInventory inv = mc.player.getInventory();
        int count = 0;
        for (int i = 0; i < inv.size(); i++) {
            ItemStack stack = inv.getStack(i);
            if (!stack.isEmpty()) count++;
        }
        return count;
    }

    @Override
    public void duringFailsafeTrigger() {
        // Handled by FailsafeManager directly (no reaction playback for this type)
    }

    @Override
    public void endOfFailsafeTrigger() {
        triggered = false;
    }

    @Override
    public void resetStates() {
        triggered = false;
    }
}
