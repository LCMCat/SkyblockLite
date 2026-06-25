package com.skyblocklite.reaction;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.option.KeyBinding;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/**
 * Replays a recorded .sblreact action list.
 *
 * Discrete events (KEY/MOUSE/CHAT/END) are applied on the client tick.
 * Continuous rotation (ROT) is applied every render frame with linear
 * interpolation between the two surrounding ROT samples, giving smooth
 * mouse-look playback independent of tick rate.
 */
public final class ReactionPlayer {

    private static ReactionPlayer instance;

    public static ReactionPlayer getInstance() {
        if (instance == null) instance = new ReactionPlayer();
        return instance;
    }

    private final MinecraftClient mc = MinecraftClient.getInstance();

    private List<Action> actions;
    private int index = 0;
    private long startNanos = 0L;
    private boolean running = false;
    private float startYaw = 0f;
    private float startPitch = 0f;
    private Consumer<Boolean> onFinish;

    // Pre-extracted ROT samples (sorted by time) for fast interpolation lookup.
    private List<Action> rotSamples;
    private int rotIndex = 0;

    private ReactionPlayer() {}

    public boolean isRunning() { return running; }

    public void play(String name, Consumer<Boolean> onFinish) {
        if (running) return;
        if (mc.player == null || mc.world == null) return;
        try {
            actions = ReactionStore.read(ReactionStore.getRecordingFile(name));
        } catch (Exception e) {
            this.onFinish = null;
            return;
        }
        if (actions.isEmpty()) {
            this.onFinish = null;
            return;
        }
        this.onFinish = onFinish;
        index = 0;
        rotIndex = 0;
        startYaw = mc.player.getYaw();
        startPitch = mc.player.getPitch();
        rotSamples = new ArrayList<>();
        for (Action a : actions) {
            if (a.type == Action.Type.ROT) rotSamples.add(a);
        }
        running = true;
        startNanos = System.nanoTime();
    }

    public void stop() {
        if (!running) return;
        releaseAllKeys();
        finish(false);
    }

    private void finish(boolean completed) {
        running = false;
        Consumer<Boolean> cb = onFinish;
        onFinish = null;
        actions = null;
        rotSamples = null;
        index = 0;
        rotIndex = 0;
        if (cb != null) cb.accept(completed);
    }

    /**
     * Tick driver: applies discrete events (keys, mouse buttons, chat, end).
     */
    public void onTick() {
        if (!running || mc.player == null) return;
        long elapsed = (System.nanoTime() - startNanos) / 1_000_000L;
        while (index < actions.size() && actions.get(index).timeMs <= elapsed) {
            Action a = actions.get(index);
            if (a.type != Action.Type.ROT) {
                applyDiscrete(a);
            }
            index++;
        }
        if (index >= actions.size()) {
            releaseAllKeys();
            finish(true);
        }
    }

    /**
     * Frame driver: applies interpolated rotation every render frame.
     */
    public void onFrame() {
        if (!running || mc.player == null || rotSamples == null || rotSamples.isEmpty()) return;
        long elapsed = (System.nanoTime() - startNanos) / 1_000_000L;

        // Advance rotIndex to the last sample whose time <= elapsed
        while (rotIndex < rotSamples.size() - 1 && rotSamples.get(rotIndex + 1).timeMs <= elapsed) {
            rotIndex++;
        }

        float yawDelta, pitchDelta;
        if (rotIndex >= rotSamples.size() - 1) {
            // Past the last sample: hold final value
            Action last = rotSamples.get(rotSamples.size() - 1);
            yawDelta = last.yawDelta();
            pitchDelta = last.pitchDelta();
        } else {
            Action a = rotSamples.get(rotIndex);
            Action b = rotSamples.get(rotIndex + 1);
            long span = b.timeMs - a.timeMs;
            if (span <= 0) {
                yawDelta = b.yawDelta();
                pitchDelta = b.pitchDelta();
            } else {
                float t = (float) (elapsed - a.timeMs) / span;
                t = Math.max(0f, Math.min(1f, t));
                yawDelta = lerpAngle(a.yawDelta(), b.yawDelta(), t);
                pitchDelta = a.pitchDelta() + (b.pitchDelta() - a.pitchDelta()) * t;
            }
        }
        mc.player.setYaw(startYaw + yawDelta);
        mc.player.setPitch(startPitch + pitchDelta);
    }

    private void applyDiscrete(Action a) {
        switch (a.type) {
            case KEY -> {
                KeyBinding kb = findKeyBinding(a.a);
                if (kb != null) kb.setPressed(a.pressed());
            }
            case MOUSE -> {
                KeyBinding mb = switch (a.a) {
                    case "left" -> mc.options.attackKey;
                    case "right" -> mc.options.useKey;
                    case "middle" -> mc.options.pickItemKey;
                    default -> null;
                };
                if (mb != null) mb.setPressed(a.pressed());
            }
            case CHAT -> {
                if (mc.getNetworkHandler() != null) {
                    try {
                        mc.getNetworkHandler().sendChatMessage(a.message());
                    } catch (Throwable ignored) {}
                }
            }
            case END -> {}
            default -> {}
        }
    }

    private static float lerpAngle(float a, float b, float t) {
        float diff = b - a;
        while (diff > 180f) diff -= 360f;
        while (diff < -180f) diff += 360f;
        return a + diff * t;
    }

    private KeyBinding findKeyBinding(String name) {
        if (mc.options == null || name == null) return null;
        String n = name.toUpperCase();
        if (n.equals("W") || n.equals("FORWARD")) return mc.options.forwardKey;
        if (n.equals("S") || n.equals("BACK")) return mc.options.backKey;
        if (n.equals("A") || n.equals("LEFT")) return mc.options.leftKey;
        if (n.equals("D") || n.equals("RIGHT")) return mc.options.rightKey;
        if (n.equals("SPACE") || n.equals("JUMP")) return mc.options.jumpKey;
        if (n.equals("SHIFT") || n.equals("SNEAK") || n.equals("LSHIFT") || n.equals("RSHIFT")) return mc.options.sneakKey;
        if (n.equals("CTRL") || n.equals("LCTRL") || n.equals("RCTRL") || n.equals("CONTROL") || n.equals("SPRINT")) return mc.options.sprintKey;
        if (n.equals("DROP") || n.equals("Q")) return mc.options.dropKey;
        if (n.equals("SWAP") || n.equals("F")) return mc.options.swapHandsKey;
        if (n.equals("PICK") || n.equals("MIDDLE")) return mc.options.pickItemKey;
        if (n.length() == 1) {
            char c = n.charAt(0);
            if (c >= '1' && c <= '9' && mc.options.hotbarKeys != null) {
                int slot = c - '1';
                if (slot < mc.options.hotbarKeys.length) return mc.options.hotbarKeys[slot];
            }
        }
        return null;
    }

    private void releaseAllKeys() {
        if (mc.options == null) return;
        KeyBinding[] all = {
                mc.options.forwardKey, mc.options.backKey, mc.options.leftKey, mc.options.rightKey,
                mc.options.jumpKey, mc.options.sneakKey, mc.options.sprintKey,
                mc.options.attackKey, mc.options.useKey, mc.options.dropKey, mc.options.swapHandsKey,
                mc.options.pickItemKey
        };
        for (KeyBinding kb : all) {
            if (kb != null) kb.setPressed(false);
        }
        if (mc.options.hotbarKeys != null) {
            for (KeyBinding kb : mc.options.hotbarKeys) {
                if (kb != null) kb.setPressed(false);
            }
        }
    }
}
