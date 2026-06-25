package com.skyblocklite.module.implement.macro;

import com.skyblocklite.module.Category;
import com.skyblocklite.module.Module;
import com.skyblocklite.module.settings.DoubleSetting;
import com.skyblocklite.module.settings.SettingGroup;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.ingame.GenericContainerScreen;
import net.minecraft.client.gui.screen.ingame.HandledScreen;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.network.packet.s2c.play.ScreenHandlerSlotUpdateS2CPacket;
import net.minecraft.registry.Registries;
import net.minecraft.screen.GenericContainerScreenHandler;
import net.minecraft.screen.ScreenHandler;
import net.minecraft.screen.slot.SlotActionType;
import net.minecraft.util.Identifier;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.atomic.AtomicInteger;

public class HarpBotModule extends Module {

    private final DoubleSetting delay = new DoubleSetting("Delay", "Click delay (ms)", 200.0, 0.0, 1000.0, 0.1);
    private final SettingGroup general = register("General", delay);

    private static final ExecutorService EXECUTOR = Executors.newCachedThreadPool(new NamedThreadFactory("SkyblockLite-HarpBot-%d"));

    public HarpBotModule() {
        super("HarpBot", "Do harp automatically.", Category.MACRO);
    }

    public void onSlotUpdate(ScreenHandlerSlotUpdateS2CPacket packet) {
        if (!isEnabled()) return;
        if (mc.player == null || mc.interactionManager == null) return;

        Screen currentScreen = mc.currentScreen;
        if (!(currentScreen instanceof HandledScreen<?>)) return;
        HandledScreen<?> handledScreen = (HandledScreen<?>) currentScreen;
        if (!(handledScreen.getScreenHandler() instanceof GenericContainerScreenHandler)) return;
        if (!handledScreen.getTitle().getString().contains("Harp")) return;

        GenericContainerScreenHandler container = (GenericContainerScreenHandler) handledScreen.getScreenHandler();

        ItemStack itemStack = packet.getStack();
        if (itemStack == null || itemStack.isEmpty()) return;
        Item item = itemStack.getItem();
        Identifier itemId = Registries.ITEM.getId(item);
        String itemPath = itemId.getPath();

        int slotNumber = packet.getSlot();

        if (slotNumber > 26 && slotNumber < 36 && itemPath.contains("wool")) {
            EXECUTOR.submit(() -> {
                try {
                    Thread.sleep(50L);
                    Thread.sleep((long) (double) this.delay.getValue());
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    return;
                }
                mc.interactionManager.clickSlot(container.syncId, slotNumber + 9, 0, SlotActionType.PICKUP, mc.player);
            });
            return;
        }

        if (slotNumber > 35 && slotNumber < 44 && itemPath.contains("quartz")) {
            try {
                ItemStack targetSlotStack = container.getSlot(slotNumber - 18).getStack();
                String targetPath = Registries.ITEM.getId(targetSlotStack.getItem()).getPath();
                if (targetPath.contains("wool")) {
                    EXECUTOR.submit(() -> {
                        try {
                            Thread.sleep(50L);
                            Thread.sleep((long) (double) this.delay.getValue());
                            Thread.sleep(50L);
                        } catch (InterruptedException e) {
                            Thread.currentThread().interrupt();
                            return;
                        }
                        mc.interactionManager.clickSlot(container.syncId, slotNumber, 0, SlotActionType.PICKUP, mc.player);
                    });
                }
            } catch (Throwable ignored) {}
        }
    }

    private static final class NamedThreadFactory implements ThreadFactory {
        private final String pattern;
        private final AtomicInteger counter = new AtomicInteger(0);

        NamedThreadFactory(String pattern) {
            this.pattern = pattern;
        }

        @Override
        public Thread newThread(Runnable r) {
            Thread t = new Thread(r, String.format(pattern, counter.getAndIncrement()));
            t.setDaemon(true);
            return t;
        }
    }
}
