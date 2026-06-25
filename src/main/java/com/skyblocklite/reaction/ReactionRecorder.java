package com.skyblocklite.reaction;

import com.skyblocklite.SkyblockLiteClient;
import com.skyblocklite.util.ChatUtils;
import com.skyblocklite.util.KeyUtil;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import org.lwjgl.glfw.GLFW;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Records player input (keyboard, mouse, chat, rotation) into a .sblreact file.
 * Recording is started/stopped via command: .record <name> / .record stop
 *
 * The recorder polls GLFW each client tick to detect key/mouse state transitions,
 * hooks the chat send event, and samples rotation deltas.
 */
public final class ReactionRecorder {

    private static ReactionRecorder instance;

    public static ReactionRecorder getInstance() {
        if (instance == null) instance = new ReactionRecorder();
        return instance;
    }

    private final MinecraftClient mc = MinecraftClient.getInstance();

    private boolean recording = false;
    private long startNanos = 0L;
    private String currentName = "";

    private final List<Action> actions = new ArrayList<>();
    private final Set<Integer> trackedKeys = new HashSet<>();
    private final Set<Integer> pressedKeys = new HashSet<>();
    private final Set<Integer> pressedMouse = new HashSet<>();

    private float startYaw = 0f;
    private float startPitch = 0f;
    private float lastRecordedDYaw = 0f;
    private float lastRecordedDPitch = 0f;
    private long lastRotSampleMs = -1L;

    private ReactionRecorder() {}

    public boolean isRecording() { return recording; }
    public String getCurrentName() { return currentName; }

    public void start(String name) {
        if (recording) {
            ChatUtils.sendError("Already recording: " + currentName);
            return;
        }
        if (name == null || name.isEmpty() || name.equals("stop")) {
            ChatUtils.sendError("Invalid recording name.");
            return;
        }
        if (mc.player == null || mc.world == null) {
            ChatUtils.sendError("Must be in-game to record.");
            return;
        }

        currentName = name;
        actions.clear();
        pressedKeys.clear();
        pressedMouse.clear();
        trackedKeys.clear();
        collectTrackedKeys();

        startYaw = mc.player.getYaw();
        startPitch = mc.player.getPitch();
        lastRecordedDYaw = 0f;
        lastRecordedDPitch = 0f;
        lastRotSampleMs = 0L;

        recording = true;
        startNanos = System.nanoTime();
        ChatUtils.sendSuccess("Started recording: " + name + " (play normally; type .record stop to finish)");
    }

    public void stop() {
        if (!recording) return;
        long elapsedMs = elapsedMs();
        actions.add(Action.end(elapsedMs));
        recording = false;

        Path file = ReactionStore.getRecordingFile(currentName);
        try {
            ReactionStore.write(file, actions);
            ChatUtils.sendSuccess("Recording saved: " + currentName + " (" + actions.size() + " actions, "
                    + (elapsedMs / 1000.0) + "s) -> " + file);
            SkyblockLiteClient.getInstance().refreshFailsafeReactionList();
        } catch (IOException e) {
            ChatUtils.sendError("Failed to save recording: " + e.getMessage());
        }
        currentName = "";
        actions.clear();
    }

    public void onTick() {
        if (!recording || mc.player == null || mc.getWindow() == null) return;
        long t = elapsedMs();
        long handle = mc.getWindow().getHandle();

        // Keys (edge detection)
        Set<Integer> nowPressed = new HashSet<>();
        for (int code : trackedKeys) {
            if (GLFW.glfwGetKey(handle, code) == GLFW.GLFW_PRESS) {
                nowPressed.add(code);
            }
        }
        for (int code : nowPressed) {
            if (!pressedKeys.contains(code)) {
                actions.add(Action.key(t, KeyUtil.getKeyName(code), true));
            }
        }
        for (int code : pressedKeys) {
            if (!nowPressed.contains(code)) {
                actions.add(Action.key(t, KeyUtil.getKeyName(code), false));
            }
        }
        pressedKeys.clear();
        pressedKeys.addAll(nowPressed);

        // Mouse buttons (left/right/middle)
        Set<Integer> nowMouse = new HashSet<>();
        for (int btn : new int[]{GLFW.GLFW_MOUSE_BUTTON_LEFT, GLFW.GLFW_MOUSE_BUTTON_RIGHT, GLFW.GLFW_MOUSE_BUTTON_MIDDLE}) {
            if (GLFW.glfwGetMouseButton(handle, btn) == GLFW.GLFW_PRESS) {
                nowMouse.add(btn);
            }
        }
        for (int btn : nowMouse) {
            if (!pressedMouse.contains(btn)) {
                actions.add(Action.mouse(t, mouseName(btn), true));
            }
        }
        for (int btn : pressedMouse) {
            if (!nowMouse.contains(btn)) {
                actions.add(Action.mouse(t, mouseName(btn), false));
            }
        }
        pressedMouse.clear();
        pressedMouse.addAll(nowMouse);
    }

    /**
     * High-frequency rotation sampler, called every render frame (~60Hz+).
     * Records absolute delta (relative to recording start yaw/pitch) so that
     * playback can interpolate between samples smoothly.
     */
    public void onFrame() {
        if (!recording || mc.player == null) return;
        long t = elapsedMs();
        float yaw = mc.player.getYaw();
        float pitch = mc.player.getPitch();
        float dYaw = normalizeAngleDelta(yaw - startYaw);
        float dPitch = pitch - startPitch;
        // Record when change since last sample exceeds a small threshold,
        // or every 200ms regardless (to keep timeline anchors for interpolation).
        boolean changed = Math.abs(dYaw - lastRecordedDYaw) > 0.1f || Math.abs(dPitch - lastRecordedDPitch) > 0.1f;
        boolean anchor = t - lastRotSampleMs >= 200;
        if (changed || anchor) {
            actions.add(Action.rot(t, dYaw, dPitch));
            lastRecordedDYaw = dYaw;
            lastRecordedDPitch = dPitch;
            lastRotSampleMs = t;
        }
    }

    /**
     * Called by the chat hook when the player sends a chat message during recording.
     * Returns true if the message was consumed (it never is — chat is allowed through).
     */
    public boolean onChatSend(String message) {
        if (!recording) return false;
        if (message == null) return false;
        // Don't record the .record stop command itself
        if (message.startsWith(".")) return false;
        actions.add(Action.chat(elapsedMs(), message));
        return false;
    }

    private long elapsedMs() {
        return (System.nanoTime() - startNanos) / 1_000_000L;
    }

    private void collectTrackedKeys() {
        trackedKeys.clear();
        // Movement + sneak + sprint + jump + attack/use via keybindings
        if (mc.options != null) {
            addKeyBinding(mc.options.forwardKey);
            addKeyBinding(mc.options.backKey);
            addKeyBinding(mc.options.leftKey);
            addKeyBinding(mc.options.rightKey);
            addKeyBinding(mc.options.jumpKey);
            addKeyBinding(mc.options.sneakKey);
            addKeyBinding(mc.options.sprintKey);
            addKeyBinding(mc.options.attackKey);
            addKeyBinding(mc.options.useKey);
            addKeyBinding(mc.options.dropKey);
            addKeyBinding(mc.options.swapHandsKey);
        }
        // Hotbar slots 1-9
        if (mc.options != null && mc.options.hotbarKeys != null) {
            for (KeyBinding kb : mc.options.hotbarKeys) {
                addKeyBinding(kb);
            }
        }
    }

    private void addKeyBinding(KeyBinding kb) {
        if (kb == null) return;
        InputUtil.Key key = kb.getDefaultKey();
        if (key == null) return;
        int code = key.getCode();
        if (code > 0 && key.getCategory() == InputUtil.Type.KEYSYM) {
            trackedKeys.add(code);
        }
    }

    private static String mouseName(int btn) {
        return switch (btn) {
            case GLFW.GLFW_MOUSE_BUTTON_LEFT -> "left";
            case GLFW.GLFW_MOUSE_BUTTON_RIGHT -> "right";
            case GLFW.GLFW_MOUSE_BUTTON_MIDDLE -> "middle";
            default -> "mouse" + btn;
        };
    }

    private static float normalizeAngleDelta(float delta) {
        while (delta > 180f) delta -= 360f;
        while (delta < -180f) delta += 360f;
        return delta;
    }
}
