package com.skyblocklite.route;

import com.skyblocklite.SkyblockLite;
import com.skyblocklite.util.ChatUtils;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.RaycastContext;

/**
 * Singleton that executes a saved Route.
 *
 * NORMAL mode: each tick, aim at the next node's (x, z), hold forward, and let
 * vanilla free-fall + autoJump handle the Y axis. When horizontal distance to
 * the current node falls below tolerance, advance to the next node. When all
 * nodes are consumed (and loop is off), stop and notify in chat.
 *
 * AOTV mode: each node is a target block (x, y, z). Per tick: aim at the block
 * center, raycast to verify the first hit block is the target (path clear), then
 * sneak + right-click (use item) to fire the Ether Transmission. Wait for the
 * teleport to land (xz within aotvTolerance), then advance. Retries on timeout.
 *
 * Independent of ModuleManager and FailsafeManager. Public play/pause/resume/
 * stop API is intended for reuse by future automation modules.
 */
public final class RoutePlayer {

    public enum State { IDLE, RUNNING, PAUSED, DONE }

    private static RoutePlayer instance;

    public static RoutePlayer getInstance() {
        if (instance == null) instance = new RoutePlayer();
        return instance;
    }

    private final MinecraftClient mc = MinecraftClient.getInstance();

    private Route active;
    private int idx;            // 0-based index of the next node to reach
    private State state = State.IDLE;

    private boolean wasAutoJump;
    private boolean autoJumpOverridden = false;

    // ────────────── AOTV per-node state ──────────────
    private boolean aotvFired;       // has the right-click been sent for the current node?
    private int aotvWaitTicks;       // ticks since firing, waiting for arrival
    private int aotvAttempts;        // number of fire attempts for the current node

    private RoutePlayer() {}

    public State getState() { return state; }
    public Route getActive() { return active; }

    /** 1-based index of the next target node, for UI/chat. Returns -1 if idle. */
    public int getCurrentIndex() {
        if (state == State.IDLE || active == null) return -1;
        return idx + 1;
    }

    public boolean play(String name) {
        if (state == State.RUNNING || state == State.PAUSED) {
            ChatUtils.sendError("A route is already playing. Use .route stop first.");
            return false;
        }
        if (mc.player == null || mc.world == null) {
            ChatUtils.sendError("No player/world available.");
            return false;
        }
        try {
            Route route = RouteStore.load(name);
            if (route == null) {
                ChatUtils.sendError("No such route: " + name);
                return false;
            }
            if (route.size() == 0) {
                ChatUtils.sendError("Route " + name + " has no nodes.");
                return false;
            }
            active = route;
        } catch (Exception e) {
            ChatUtils.sendError("Failed to load route " + name + ": " + e.getMessage());
            return false;
        }

        idx = 0;
        resetAotvNodeState();
        state = State.RUNNING;

        if (active.getMode() == RouteMode.NORMAL) {
            enableAutoJump();
        }
        RouteSettings s = RouteSettingsHolder.getSettings();
        ChatUtils.sendSuccess("Playing route " + active.getName() + " ("
                + active.getMode() + ", " + active.size() + " nodes, "
                + s.describe() + ").");
        return true;
    }

    public void pause() {
        if (state != State.RUNNING) {
            ChatUtils.sendError("Route is not running.");
            return;
        }
        state = State.PAUSED;
        releaseMovement();
        ChatUtils.send("\u00a7eRoute paused.");
    }

    public void resume() {
        if (state != State.PAUSED) {
            ChatUtils.sendError("Route is not paused.");
            return;
        }
        if (mc.player == null) {
            ChatUtils.sendError("No player available.");
            stop();
            return;
        }
        state = State.RUNNING;
        ChatUtils.sendSuccess("Route resumed.");
    }

    public void stop() {
        if (state == State.IDLE) {
            return;
        }
        String name = active != null ? active.getName() : "?";
        releaseMovement();
        disableAutoJump();
        active = null;
        idx = 0;
        resetAotvNodeState();
        State prev = state;
        state = State.IDLE;
        if (prev != State.DONE) {
            ChatUtils.send("\u00a7eRoute " + name + " stopped.");
        }
    }

    /** Called every client tick from SkyblockLiteClient. */
    public void onTick() {
        if (state != State.RUNNING) return;
        if (mc.player == null || mc.world == null) {
            stop();
            return;
        }
        if (active == null || active.size() == 0) {
            stop();
            return;
        }
        switch (active.getMode()) {
            case NORMAL -> tickNormal();
            case AOTV   -> tickAOTV();
        }
    }

    // ────────────── NORMAL ──────────────

    private void tickNormal() {
        ClientPlayerEntity p = mc.player;
        RouteSettings s = RouteSettingsHolder.getSettings();

        RouteNode target = active.get(idx);
        double dx = target.x - p.getX();
        double dz = target.z - p.getZ();
        double d = Math.sqrt(dx * dx + dz * dz);

        if (d < s.tolerance) {
            idx++;
            if (idx >= active.size()) {
                if (s.loop) {
                    idx = 0;
                } else {
                    finish();
                    return;
                }
            } else {
                // recompute for new target this tick (cheap enough)
                target = active.get(idx);
                dx = target.x - p.getX();
                dz = target.z - p.getZ();
                d = Math.sqrt(dx * dx + dz * dz);
            }
        }

        // Aim at the target. yaw = atan2(-dx, dz) in degrees (MC convention).
        float yaw = (float) Math.toDegrees(Math.atan2(-dx, dz));
        p.setYaw(yaw);
        p.setPitch((float) s.pitch);

        // Hold forward.
        if (mc.options != null && mc.options.forwardKey != null) {
            mc.options.forwardKey.setPressed(true);
        }
        if (s.sprint) {
            p.setSprinting(true);
        }

        // Y is handled by vanilla: free-fall when unsupported, autoJump when
        // enabledAutoJump is true (we force it on at play()).
    }

    private void finish() {
        String name = active != null ? active.getName() : "?";
        releaseMovement();
        disableAutoJump();
        state = State.DONE;
        ChatUtils.sendSuccess("Route " + name + " finished.");
        active = null;
        idx = 0;
        resetAotvNodeState();
        state = State.IDLE;
    }

    // ────────────── AOTV ──────────────

    private void tickAOTV() {
        ClientPlayerEntity p = mc.player;
        RouteSettings s = RouteSettingsHolder.getSettings();
        RouteNode target = active.get(idx);

        // 1) Arrival check (xz only — AOTV lands beside the block face, not on top).
        double dx = target.x - p.getX();
        double dz = target.z - p.getZ();
        if (Math.sqrt(dx * dx + dz * dz) < s.aotvTolerance) {
            advanceAotv();
            return;
        }

        // 2) If we already fired, wait for the teleport to land (timeout → retry).
        if (aotvFired) {
            aotvWaitTicks++;
            if (aotvWaitTicks > s.aotvArrivalTimeout) {
                aotvFired = false;
                aotvWaitTicks = 0;
                aotvAttempts++;
                if (aotvAttempts > s.aotvRetries) {
                    ChatUtils.sendError("AOTV node " + (idx + 1) + " failed after "
                            + s.aotvRetries + " retries. Stopping.");
                    stop();
                } else {
                    SkyblockLite.LOGGER.warn("[RoutePlayer] AOTV node {} attempt {} timed out, retrying.",
                            idx + 1, aotvAttempts);
                }
            }
            return;
        }

        // 3) Aim at the target block center.
        Vec3d eye = p.getEyePos();
        Vec3d blockCenter = new Vec3d(target.x + 0.5, target.y + 0.5, target.z + 0.5);
        aimAt(eye, blockCenter, p);

        // 4) Raycast from eye to block center; the first block hit must be the
        //    target block (otherwise there is an obstruction in the path).
        BlockHitResult hit = raycastToBlock(eye, blockCenter, p);
        if (hit == null || hit.getType() != HitResult.Type.BLOCK) {
            // Not aiming at any block (e.g. too far / sky). Skip this tick.
            return;
        }
        if (!hit.getBlockPos().equals(new BlockPos((int) target.x, (int) target.y, (int) target.z))) {
            // Path is obstructed by a different block. Skip and retry next tick.
            return;
        }

        // 5) Path is clear: sneak + right-click to fire the teleport.
        if (mc.options != null && mc.options.sneakKey != null) {
            mc.options.sneakKey.setPressed(true);
        }
        try {
            ActionResult res = mc.interactionManager.interactItem(p, Hand.MAIN_HAND);
            SkyblockLite.LOGGER.debug("[RoutePlayer] AOTV interactItem @ node {} -> {}",
                    idx + 1, res);
        } catch (Throwable t) {
            SkyblockLite.LOGGER.warn("[RoutePlayer] interactItem failed: {}", t.getMessage());
        }

        aotvFired = true;
        aotvWaitTicks = 0;
    }

    private void advanceAotv() {
        idx++;
        resetAotvNodeState();
        if (idx >= active.size()) {
            RouteSettings s = RouteSettingsHolder.getSettings();
            if (s.loop) {
                idx = 0;
            } else {
                finish();
            }
        }
    }

    private void resetAotvNodeState() {
        aotvFired = false;
        aotvWaitTicks = 0;
        aotvAttempts = 0;
    }

    /** Set the player's yaw/pitch to look from `eye` toward `target`. */
    private void aimAt(Vec3d eye, Vec3d target, ClientPlayerEntity p) {
        double dx = target.x - eye.x;
        double dy = target.y - eye.y;
        double dz = target.z - eye.z;
        double horiz = Math.sqrt(dx * dx + dz * dz);
        float yaw = (float) Math.toDegrees(Math.atan2(-dx, dz));
        float pitch = (float) -Math.toDegrees(Math.atan2(dy, horiz));
        p.setYaw(yaw);
        p.setPitch(pitch);
    }

    /** Raycast from eye to target; returns the BlockHitResult or null. */
    private BlockHitResult raycastToBlock(Vec3d eye, Vec3d target, ClientPlayerEntity p) {
        double reach;
        try {
            reach = p.getBlockInteractionRange();
        } catch (Throwable t) {
            reach = 5.0;
        }
        // Extend slightly past the block center so the ray reliably enters the block.
        Vec3d dir = target.subtract(eye).normalize();
        Vec3d end = target.add(dir.multiply(0.5));
        // But clamp to interaction range so we don't raycast absurdly far.
        if (eye.distanceTo(end) > reach + 0.5) {
            end = eye.add(dir.multiply(reach + 0.5));
        }
        return mc.world.raycast(new RaycastContext(
                eye, end,
                RaycastContext.ShapeType.OUTLINE,
                RaycastContext.FluidHandling.NONE,
                p));
    }

    // ────────────── helpers ──────────────

    private void enableAutoJump() {
        if (mc.options == null) return;
        try {
            wasAutoJump = mc.options.getAutoJump().getValue();
            mc.options.getAutoJump().setValue(true);
            autoJumpOverridden = true;
        } catch (Throwable t) {
            SkyblockLite.LOGGER.warn("[RoutePlayer] Could not toggle autoJump: {}", t.getMessage());
        }
    }

    private void disableAutoJump() {
        if (!autoJumpOverridden) return;
        try {
            if (mc.options != null) {
                mc.options.getAutoJump().setValue(wasAutoJump);
            }
        } catch (Throwable ignored) {
        }
        autoJumpOverridden = false;
    }

    private void releaseMovement() {
        if (mc.options == null) return;
        KeyBinding[] keys = {
                mc.options.forwardKey, mc.options.backKey,
                mc.options.leftKey, mc.options.rightKey,
                mc.options.jumpKey, mc.options.sneakKey, mc.options.sprintKey
        };
        for (KeyBinding kb : keys) {
            if (kb != null) kb.setPressed(false);
        }
    }
}
