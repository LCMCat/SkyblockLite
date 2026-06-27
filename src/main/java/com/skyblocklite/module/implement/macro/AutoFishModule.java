package com.skyblocklite.module.implement.macro;

import com.skyblocklite.failsafe.FailsafeManager;
import com.skyblocklite.module.Category;
import com.skyblocklite.module.Module;
import com.skyblocklite.module.settings.BooleanSetting;
import com.skyblocklite.module.settings.DoubleSetting;
import com.skyblocklite.module.settings.EnumSetting;
import com.skyblocklite.module.settings.SettingGroup;
import com.skyblocklite.util.ChatUtils;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.entity.Entity;
import net.minecraft.entity.projectile.FishingBobberEntity;
import net.minecraft.item.FishingRodItem;
import net.minecraft.item.ItemStack;
import net.minecraft.util.Hand;

import java.util.Random;

public class AutoFishModule extends Module {

    public enum MoveMethod {
        WS, AD
    }

    public enum HookDetectMode {
        SPLASH, ENTITY_NEAR
    }

    private final BooleanSetting enableMove = new BooleanSetting("Move", "Allow move when finish fishing", true);
    private final BooleanSetting enableSneak = new BooleanSetting("SneakMove", "Allow sneak when move", true);
    private final BooleanSetting alwaysSneak = new BooleanSetting("Always Sneak", "Sneak continuously while fishing", false);
    private final BooleanSetting enableAutoRethrow = new BooleanSetting("AutoReset", "Auto reset after 20s if no fish hooked", true);
    private final EnumSetting<MoveMethod> moveMethod = new EnumSetting<>("Move Method", "How to move when finish fishing", MoveMethod.WS, MoveMethod.values());
    private final DoubleSetting throwDelay = new DoubleSetting("Throw Delay (tick)", "Ticks to wait after reeling in", 10.0, 1.0, 30.0, 1.0);
    private final BooleanSetting enableRotate = new BooleanSetting("Rotate", "Allow rotate when finish fishing", true);
    private final BooleanSetting pauseOnFailsafe = new BooleanSetting("PauseOnFailsafe", "React to Failsafe triggers (reel in, disable, play reaction)", true);
    private final EnumSetting<HookDetectMode> hookDetectMode = new EnumSetting<>("Hook Detect Mode", "How to detect fish hooked", HookDetectMode.SPLASH, HookDetectMode.values());
    private final DoubleSetting entityNearDist = new DoubleSetting("Entity Near Dist", "Distance threshold for ENTITY_NEAR mode", 1.5, 0.5, 5.0, 0.1);
    private final SettingGroup general = register("General",
            enableMove, enableSneak, alwaysSneak, enableAutoRethrow, moveMethod, throwDelay, enableRotate, pauseOnFailsafe, hookDetectMode, entityNearDist);

    private boolean fishHooked = false;
    private int tickAfterHook = 0;
    private long lastThrow = 0L;
    private boolean lastRotate = false;
    private boolean lastMove = false;
    private long lastFishUP = 0L;
    private float originYaw = 0f;
    private float originPitch = 0f;
    private boolean isThrowed = false;
    private boolean prevThrowed = false;
    private final Random random = new Random();

    public AutoFishModule() {
        super("AutoFish", "Fishing automatically.", Category.MACRO);
    }

    @Override
    public void onEnable() {
        fishHooked = false;
        if (mc.player != null) {
            originYaw = mc.player.getYaw();
            originPitch = mc.player.getPitch();
        }
        if (alwaysSneak.getValue() && mc.options != null && mc.options.sneakKey != null) {
            mc.options.sneakKey.setPressed(true);
        }
        // Register as the active macro only if nothing else (e.g. AutoGalatea) has claimed it.
        FailsafeManager fm = FailsafeManager.getInstance();
        if (fm.getActiveMacro() == null) fm.setActiveMacro(this);
        registerFailsafeCallbacks();
    }

    @Override
    public void onDisable() {
        if (mc.options != null) {
            if (mc.options.sneakKey != null) mc.options.sneakKey.setPressed(false);
            if (mc.options.forwardKey != null) mc.options.forwardKey.setPressed(false);
            if (mc.options.backKey != null) mc.options.backKey.setPressed(false);
            if (mc.options.leftKey != null) mc.options.leftKey.setPressed(false);
            if (mc.options.rightKey != null) mc.options.rightKey.setPressed(false);
        }
        FailsafeManager fm = FailsafeManager.getInstance();
        fm.clearActiveMacro(this);
        fm.clearCallbacks();
    }

    @Override
    public void onTick() {
        if (mc.player == null || mc.world == null) return;
        // If a failsafe is active, AutoFish yields entirely (reaction player owns input).
        if (pauseOnFailsafe.getValue() && FailsafeManager.getInstance().hasTriggeredFailsafe()) {
            return;
        }
        float randomYaw = random.nextFloat() * 4.5f - 2.25f;
        float randomPitch = random.nextFloat() * 4.5f - 2.25f;

        // Detect fish hooked based on selected mode
        if (System.currentTimeMillis() - lastFishUP >= 500L) {
            if (hookDetectMode.getValue() == HookDetectMode.SPLASH) {
                // Mode 1: Reel in when entity named "!!!" appears
                for (Entity entity : mc.world.getEntities()) {
                    if (entity == null || entity.isRemoved()) continue;
                    if (!entity.getName().getString().contains("!!!")) continue;
                    fishHooked = true;
                    tickAfterHook = 0;
                    lastFishUP = System.currentTimeMillis();
                    break;
                }
            } else {
                // Mode 2: Reel in when entity with "?" in name is near the player's bobber
                FishingBobberEntity playerBobber = null;
                for (Entity entity : mc.world.getEntities()) {
                    if (!(entity instanceof FishingBobberEntity)) continue;
                    FishingBobberEntity hook = (FishingBobberEntity) entity;
                    if (hook.getPlayerOwner() == null) continue;
                    if (!hook.getPlayerOwner().getUuid().equals(mc.player.getUuid())) continue;
                    playerBobber = hook;
                    break;
                }
                if (playerBobber != null) {
                    double distThreshold = entityNearDist.getValue();
                    for (Entity entity : mc.world.getEntities()) {
                        if (entity == null || entity.isRemoved()) continue;
                        if (entity == playerBobber) continue;
                        if (entity instanceof FishingBobberEntity) continue;
                        if (!entity.getName().getString().contains("?")) continue;
                        if (entity.squaredDistanceTo(playerBobber) <= distThreshold * distThreshold) {
                            fishHooked = true;
                            tickAfterHook = 0;
                            lastFishUP = System.currentTimeMillis();
                            break;
                        }
                    }
                }
            }
        }

        // Determine whether the player's bobber is currently in the world
        isThrowed = false;
        for (Entity entity : mc.world.getEntities()) {
            if (!(entity instanceof FishingBobberEntity)) continue;
            FishingBobberEntity hook = (FishingBobberEntity) entity;
            if (hook.getPlayerOwner() == null) continue;
            if (!hook.getPlayerOwner().getUuid().equals(mc.player.getUuid())) continue;
            isThrowed = true;
            break;
        }

        // Auto-reset when no bite for too long
        ItemStack mainHand = mc.player.getMainHandStack();
        boolean holdingRod = mainHand != null && mainHand.getItem() instanceof FishingRodItem;
        if (enableAutoRethrow.getValue()
                && System.currentTimeMillis() - lastThrow >= (isThrowed ? 20000L : 3000L)
                && !mc.player.isUsingItem()
                && holdingRod) {
            useItem();
            lastThrow = System.currentTimeMillis();
            if (isThrowed) {
                new java.util.Timer().schedule(new java.util.TimerTask() {
                    @Override
                    public void run() {
                        useItem();
                        lastThrow = System.currentTimeMillis();
                    }
                }, 1000L);
            }
        }

        if (isThrowed && !prevThrowed) {
            lastThrow = System.currentTimeMillis();
        }

        if (fishHooked) {
            if (tickAfterHook == 0) {
                useItem();
                lastThrow = System.currentTimeMillis();
                if (enableRotate.getValue()) {
                    rotate(mc.player.getYaw() + randomYaw, mc.player.getPitch() + randomPitch);
                }
            }
            if (tickAfterHook == 3 && enableRotate.getValue()) {
                rotate(mc.player.getYaw() - randomYaw, mc.player.getPitch() - randomPitch);
            }
            if (tickAfterHook == (int) (double) throwDelay.getValue()) {
                if (Math.abs(mc.player.getYaw() - originYaw) > 2.5f || Math.abs(mc.player.getPitch() - originPitch) > 2.5f) {
                    rotate(originYaw, originPitch);
                }
                useItem();
                if (enableRotate.getValue()) {
                    mc.player.setYaw(mc.player.getYaw() + (lastRotate ? 3f : -3f));
                }
                lastRotate = !lastRotate;
                lastThrow = System.currentTimeMillis();
            }
            if (tickAfterHook == 2 && enableSneak.getValue()) {
                mc.options.sneakKey.setPressed(true);
            }
            if (tickAfterHook == 3 && enableMove.getValue()) {
                pressMove(true);
            }
            if (tickAfterHook == 4 && enableMove.getValue()) {
                pressMove(false);
                lastMove = !lastMove;
            }
            if (tickAfterHook == 5 && enableSneak.getValue()) {
                mc.options.sneakKey.setPressed(false);
            }
            if (tickAfterHook > 31) {
                fishHooked = false;
            }
            tickAfterHook++;
        }

        // Always-sneak while waiting (between cycles)
        if (alwaysSneak.getValue() && !fishHooked && !mc.player.isUsingItem()) {
            mc.options.sneakKey.setPressed(true);
        }

        prevThrowed = isThrowed;
    }

    private void pressMove(boolean firstHalf) {
        if (mc.options == null) return;
        KeyBinding forward = mc.options.forwardKey;
        KeyBinding back = mc.options.backKey;
        KeyBinding left = mc.options.leftKey;
        KeyBinding right = mc.options.rightKey;

        if (moveMethod.getValue() == MoveMethod.WS) {
            if (firstHalf) {
                (lastMove ? forward : back).setPressed(true);
            } else {
                if (lastMove) {
                    forward.setPressed(false);
                    back.setPressed(true);
                } else {
                    back.setPressed(false);
                    forward.setPressed(true);
                }
            }
        } else {
            if (firstHalf) {
                (lastMove ? left : right).setPressed(true);
            } else {
                if (lastMove) {
                    left.setPressed(false);
                    right.setPressed(true);
                } else {
                    right.setPressed(false);
                    left.setPressed(true);
                }
            }
        }
        if (!firstHalf) {
            // release the press started in firstHalf counterpart
            if (moveMethod.getValue() == MoveMethod.WS) {
                if (lastMove) back.setPressed(false); else forward.setPressed(false);
            } else {
                if (lastMove) right.setPressed(false); else left.setPressed(false);
            }
        }
    }

    private void useItem() {
        if (mc.player == null || mc.interactionManager == null) return;
        ItemStack mainHand = mc.player.getMainHandStack();
        if (mainHand == null || !(mainHand.getItem() instanceof FishingRodItem)) return;
        mc.interactionManager.interactItem(mc.player, Hand.MAIN_HAND);
    }

    private void rotate(float yaw, float pitch) {
        if (mc.player == null) return;
        mc.player.setYaw(yaw);
        mc.player.setPitch(pitch);
    }

    /* ============== Failsafe integration ============== */

    private void registerFailsafeCallbacks() {
        if (!pauseOnFailsafe.getValue()) return;
        FailsafeManager fm = FailsafeManager.getInstance();
        fm.clearCallbacks();
        fm.setOnTrigger(() -> {
            // Reel in the bobber if it's out, then disable AutoFish.
            // For INVENTORY_FULL, FailsafeManager also enables AutoSell after this.
            if (mc.player != null && mc.world != null) {
                if (hasActiveBobber()) {
                    reelInBobber();
                    ChatUtils.send("\u00a7e[Failsafe] Reeled in fishing rod.");
                }
            }
            if (isEnabled()) {
                setEnabled(false);
                ChatUtils.send("\u00a7e[Failsafe] AutoFish disabled for failsafe.");
            }
        });
        fm.setOnReactionEnd(() -> {
            com.skyblocklite.failsafe.EmergencyType type = fm.getTriggeredType();
            if (type == com.skyblocklite.failsafe.EmergencyType.INVENTORY_FULL) {
                // AutoSell already re-enabled AutoFish
            } else {
                ChatUtils.send("\u00a7a[Failsafe] Reaction finished; AutoFish stays off. Re-enable manually.");
            }
        });
    }

    private boolean hasActiveBobber() {
        if (mc.player == null || mc.world == null) return false;
        for (Entity entity : mc.world.getEntities()) {
            if (!(entity instanceof FishingBobberEntity)) continue;
            FishingBobberEntity hook = (FishingBobberEntity) entity;
            if (hook.getPlayerOwner() == null) continue;
            if (!hook.getPlayerOwner().getUuid().equals(mc.player.getUuid())) continue;
            return true;
        }
        return false;
    }

    private void reelInBobber() {
        useItem();
    }
}
