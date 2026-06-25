package com.skyblocklite.route;

import com.skyblocklite.SkyblockLite;
import com.skyblocklite.util.ChatUtils;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.entity.player.PlayerEntity;

/**
 * Singleton that executes a saved Route.
 *
 * NORMAL mode: each tick, aim at the next node's (x, z), hold forward, and let
 * vanilla free-fall + autoJump handle the Y axis. When horizontal distance to
 * the current node falls below tolerance, advance to the next node. When all
 * nodes are consumed (and loop is off), stop and notify in chat.
 *
 * AOTV mode: reserved for future server-item-skill based teleport playback.
 * The skeleton dispatches to tickAOTV() which currently bails out.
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
            ChatUtils.send("No route is active.");
            return;
        }
        String name = active != null ? active.getName() : "?";
        releaseMovement();
        disableAutoJump();
        active = null;
        idx = 0;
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
        PlayerEntity p = mc.player;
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
        state = State.IDLE;
    }

    // ────────────── AOTV (reserved) ──────────────

    private void tickAOTV() {
        SkyblockLite.LOGGER.warn("[RoutePlayer] AOTV playback not implemented; stopping.");
        ChatUtils.sendError("AOTV playback is not implemented yet.");
        stop();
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
