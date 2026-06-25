package com.skyblocklite.route;

import com.skyblocklite.util.ChatUtils;
import net.minecraft.client.MinecraftClient;

/**
 * Singleton that holds the route currently being recorded/edited in memory.
 * Acts like ReactionRecorder: keeps an in-memory Route until the user saves
 * (RouteStore.save) or stops (discards).
 *
 * Only one route can be open for editing at a time.
 */
public final class RouteRecorder {

    private static RouteRecorder instance;

    public static RouteRecorder getInstance() {
        if (instance == null) instance = new RouteRecorder();
        return instance;
    }

    private Route editing;
    private boolean dirty = false;

    private RouteRecorder() {}

    public boolean isRecording() { return editing != null; }

    public Route getEditing() { return editing; }

    public void start(String name, RouteMode mode) {
        // If a saved file exists, load and continue editing it; otherwise create new.
        try {
            Route loaded = RouteStore.load(name);
            if (loaded != null) {
                editing = loaded;
                ChatUtils.send("\u00a7aLoaded existing route \u00a7f" + name
                        + "\u00a7a (" + loaded.getMode() + ", " + loaded.size() + " nodes).");
            } else {
                editing = new Route(name, mode);
                ChatUtils.send("\u00a7aStarted new route \u00a7f" + name
                        + "\u00a7a (" + mode + "). Use \u00a7e.route " + name
                        + " <n>\u00a7a to mark nodes.");
            }
        } catch (Exception e) {
            editing = new Route(name, mode);
            ChatUtils.send("\u00a7aStarted new route \u00a7f" + name
                    + "\u00a7a (" + mode + ").");
        }
        dirty = false;
    }

    public void stop() {
        if (editing == null) {
            ChatUtils.sendError("Not currently recording.");
            return;
        }
        String name = editing.getName();
        if (dirty) {
            ChatUtils.send("\u00a7eStopped recording \u00a7f" + name
                    + "\u00a7e. Unsaved changes discarded. (use \u00a7f.route " + name
                    + " save\u00a7e before stopping next time)");
        } else {
            ChatUtils.send("\u00a7aStopped recording \u00a7f" + name + "\u00a7a.");
        }
        editing = null;
        dirty = false;
    }

    public void setNode(int n, double x, double z) {
        ensureOpen();
        if (n < 1 || n > editing.size() + 1) {
            ChatUtils.sendError("Index out of range: " + n + " (current size = "
                    + editing.size() + ", allowed 1.." + (editing.size() + 1) + ").");
            return;
        }
        RouteNode node = new RouteNode(x, z);
        if (n == editing.size() + 1) {
            editing.add(node);
        } else {
            editing.set(n - 1, node);
        }
        dirty = true;
        ChatUtils.send("\u00a7aNode " + n + " set to \u00a7f("
                + String.format("%.2f", x) + ", " + String.format("%.2f", z)
                + ")\u00a7a (total " + editing.size() + ").");
    }

    public void insertNode(int n, double x, double z) {
        ensureOpen();
        if (n < 1 || n > editing.size() + 1) {
            ChatUtils.sendError("Insert index out of range: " + n);
            return;
        }
        editing.insert(n - 1, new RouteNode(x, z));
        dirty = true;
        ChatUtils.send("\u00a7aInserted node " + n + " at \u00a7f("
                + String.format("%.2f", x) + ", " + String.format("%.2f", z)
                + ")\u00a7a (total " + editing.size() + ").");
    }

    public void deleteNode(int n) {
        ensureOpen();
        if (n < 1 || n > editing.size()) {
            ChatUtils.sendError("Delete index out of range: " + n + " (size = "
                    + editing.size() + ").");
            return;
        }
        editing.remove(n - 1);
        dirty = true;
        ChatUtils.send("\u00a7aDeleted node " + n + " (total " + editing.size() + ").");
    }

    public void clear() {
        ensureOpen();
        if (editing.size() == 0) {
            ChatUtils.send("Route is already empty.");
            return;
        }
        editing.clear();
        dirty = true;
        ChatUtils.send("\u00a7aCleared all nodes of \u00a7f" + editing.getName() + "\u00a7a.");
    }

    public void save() {
        ensureOpen();
        try {
            RouteStore.save(editing);
            dirty = false;
            ChatUtils.sendSuccess("Saved route " + editing.getName() + " ("
                    + editing.size() + " nodes, " + editing.getMode() + ").");
        } catch (Exception e) {
            ChatUtils.sendError("Failed to save route: " + e.getMessage());
        }
    }

    public void info() {
        if (editing == null) {
            ChatUtils.send("Not currently recording. Use \u00a7e.route <name>\u00a77 to start.");
            return;
        }
        ChatUtils.send("\u00a7aEditing route \u00a7f" + editing.getName()
                + "\u00a7a mode=" + editing.getMode()
                + " nodes=" + editing.size()
                + (dirty ? " \u00a7c(unsaved)" : " \u00a77(saved)"));
        if (editing.size() > 0) {
            RouteNode first = editing.get(0);
            RouteNode last = editing.get(editing.size() - 1);
            ChatUtils.send("\u00a77  first=(" + String.format("%.2f", first.x) + ", "
                    + String.format("%.2f", first.z) + ")"
                    + "  last=(" + String.format("%.2f", last.x) + ", "
                    + String.format("%.2f", last.z) + ")");
        }
    }

    private void ensureOpen() {
        if (editing == null) {
            throw new IllegalStateException("No route is being recorded. Start one with .route <name>.");
        }
    }

    private static double playerX() {
        MinecraftClient mc = MinecraftClient.getInstance();
        return mc.player == null ? 0 : mc.player.getX();
    }

    private static double playerZ() {
        MinecraftClient mc = MinecraftClient.getInstance();
        return mc.player == null ? 0 : mc.player.getZ();
    }

    public static double currentPlayerX() { return playerX(); }
    public static double currentPlayerZ() { return playerZ(); }
}
