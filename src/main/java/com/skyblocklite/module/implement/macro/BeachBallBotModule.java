package com.skyblocklite.module.implement.macro;

import com.skyblocklite.SkyblockLite;
import com.skyblocklite.module.Category;
import com.skyblocklite.module.Module;
import com.skyblocklite.util.ChatUtils;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.decoration.ArmorStandEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.Hand;

public class BeachBallBotModule extends Module {

    private boolean onUsedBall = false;
    private long lastUsedBall = 0L;
    private long lastFinishBall = 0L;
    private long lastThrow = 0L;
    private long lastWaitLog = 0L;

    public BeachBallBotModule() {
        super("BeachBallBot", "Auto do benchball (detects the ball, throws and bounces it).", Category.MACRO);
    }

    @Override
    public void onEnable() {
        onUsedBall = false;
        lastUsedBall = 0L;
        lastFinishBall = 0L;
        lastThrow = 0L;
        lastWaitLog = 0L;
        ChatUtils.send("§b[BeachBallBot] §aEnabled.");
    }

    @Override
    public void onDisable() {
        releaseKeys();
        onUsedBall = false;
        ChatUtils.send("§b[BeachBallBot] §cDisabled.");
    }

    public void onActionBar(String text) {
        if (!isEnabled()) return;
        if (mc.player == null || mc.world == null) return;
        if (text == null) return;
        String clean = stripColor(text);
        if (clean.contains("Bounces: 40")) {
            playPickupSound();
            finish(true);
        }
    }

    @Override
    public void onTick() {
        if (mc.player == null || mc.world == null || mc.interactionManager == null) return;

        ArmorStandEntity ball = findBall();

        if (onUsedBall && ball != null) {
            aimAndSprint(ball);
            return;
        }

        if (ball == null) {
//            if (onUsedBall) {
//                if (System.currentTimeMillis() - lastUsedBall >= 10000L) {
//                    ChatUtils.send("§b[BeachBallBot] §eBall session ended (no ball detected for 10s).");
//                    finish(false);
//                } else {
//                    releaseKeys();
//                }
//                return;
//            }
            if (System.currentTimeMillis() - lastFinishBall >= 3000L
                    && System.currentTimeMillis() - lastThrow >= 2000L) {
                ItemStack main = mc.player.getMainHandStack();
                if (main == null || main.isEmpty()) {
                    ChatUtils.sendError("§b[BeachBallBot] §cNo item in hand. Put the ball in your main hand.");
                    SkyblockLite.LOGGER.warn("[BeachBallBot] Main hand empty, disabling.");
                    setEnabled(false);
                    return;
                }
                mc.interactionManager.interactItem(mc.player, Hand.MAIN_HAND);
                lastThrow = System.currentTimeMillis();
                lastUsedBall = System.currentTimeMillis();
                onUsedBall = true;
                ChatUtils.send("§b[BeachBallBot] §aBall thrown, starting bounce process...");
            }
            return;
        }

        if (System.currentTimeMillis() - lastWaitLog >= 2000L) {
            ChatUtils.send("§b[BeachBallBot] §7A ball already exists in this area, waiting for it to disappear...");
            SkyblockLite.LOGGER.info("[BeachBallBot] A foreign ball is present; waiting.");
            lastWaitLog = System.currentTimeMillis();
        }
        releaseKeys();
    }

    private ArmorStandEntity findBall() {
        for (Entity it : mc.world.getEntities()) {
            if (!(it instanceof ArmorStandEntity)) continue;
            ArmorStandEntity armorStand = (ArmorStandEntity) it;
            if (armorStand.distanceTo(mc.player) > 15.0f) continue;
//            if (!mc.world.getBlockState(armorStand.getBlockPos()).isAir()) continue;
//            ItemStack head = armorStand.getEquippedStack(EquipmentSlot.HEAD);
//            if (head == null || head.isEmpty()) continue;
//            String raw = head.getName().getString();
//            if (raw == null) continue;
//            String stripped = stripColor(raw);
//            String id;
//            int lb = stripped.indexOf('[');
//            int rb = stripped.indexOf(']');
//            if (lb >= 0 && rb > lb) {
//                id = stripped.substring(lb + 1, rb);
//            } else {
//                id = stripped;
//            }
//            if (id.length() != 16) continue;
            return armorStand;
        }
        return null;
    }

    private void aimAndSprint(ArmorStandEntity target) {
        double dx = target.getX() - mc.player.getX();
        double dz = target.getZ() - mc.player.getZ();
        float yaw = (float) Math.toDegrees(Math.atan2(-dx, dz));
        mc.player.setYaw(yaw);
        mc.player.setPitch(-90.0f);
        if (mc.options != null && mc.options.forwardKey != null) {
            mc.options.forwardKey.setPressed(true);
        }
        mc.player.setSprinting(true);
    }

    private void releaseKeys() {
        if (mc.options == null) return;
        if (mc.options.forwardKey != null) mc.options.forwardKey.setPressed(false);
        if (mc.options.sprintKey != null) mc.options.sprintKey.setPressed(false);
        if (mc.player != null) mc.player.setSprinting(false);
    }

    private void finish(boolean success) {
        releaseKeys();
        onUsedBall = false;
        lastFinishBall = System.currentTimeMillis();
        if (success) {
            ChatUtils.sendSuccess("§b[BeachBallBot] §aBounces: 40 reached! Session complete.");
        }
    }

    private void playPickupSound() {
        if (mc.player == null || mc.world == null) return;
        try {
            mc.world.playSound(
                    mc.player,
                    mc.player.getBlockPos(),
                    SoundEvents.ENTITY_EXPERIENCE_ORB_PICKUP,
                    SoundCategory.PLAYERS,
                    1.0f,
                    1.0f);
        } catch (Throwable t) {
            SkyblockLite.LOGGER.warn("[BeachBallBot] Failed to play sound: {}", t.getMessage());
        }
    }

    private static String stripColor(String in) {
        if (in == null) return "";
        return in.replaceAll("(?i)§[0-9a-fk-or]", "");
    }
}