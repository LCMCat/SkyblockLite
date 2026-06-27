package com.skyblocklite.route;

import com.skyblocklite.util.ChatUtils;
import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.RaycastContext;

/**
 * Singleton that holds the route currently being recorded/edited in memory.
 * Acts like ReactionRecorder: keeps an in-memory Route until the user saves
 * (RouteStore.save) or stops (discards).
 *
 * Only one route can be open for editing at a time.
 *
 * NORMAL nodes store the player's (x, z). AOTV nodes store the (x, y, z) of
 * the block the player is aiming at (via raycast), since AOTV teleports to
 * the targeted block.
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

    /**
     * Capture a point based on the editing route's mode and set/append node n.
     * Returns true on success, false if capture failed (e.g. AOTV not aiming at a block).
     */
    public boolean markNode(int n) {
        ensureOpen();
        if (n < 1 || n > editing.size() + 1) {
            ChatUtils.sendError("Index out of range: " + n + " (current size = "
                    + editing.size() + ", allowed 1.." + (editing.size() + 1) + ").");
            return false;
        }
        RouteNode node = capturePoint();
        if (node == null) return false;
        if (n == editing.size() + 1) {
            editing.add(node);
        } else {
            editing.set(n - 1, node);
        }
        dirty = true;
        ChatUtils.send("\u00a7aNode " + n + " set to \u00a7f" + describe(node)
                + "\u00a7a (total " + editing.size() + ").");
        return true;
    }

    /** Capture a point based on mode and insert at index n. */
    public boolean markInsert(int n) {
        ensureOpen();
        if (n < 1 || n > editing.size() + 1) {
            ChatUtils.sendError("Insert index out of range: " + n);
            return false;
        }
        RouteNode node = capturePoint();
        if (node == null) return false;
        editing.insert(n - 1, node);
        dirty = true;
        ChatUtils.send("\u00a7aInserted node " + n + " at \u00a7f" + describe(node)
                + "\u00a7a (total " + editing.size() + ").");
        return true;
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
            ChatUtils.send("\u00a77  first=" + describe(editing.get(0))
                    + "  last=" + describe(editing.get(editing.size() - 1)));
        }
    }

    private void ensureOpen() {
        if (editing == null) {
            throw new IllegalStateException("No route is being recorded. Start one with .route <name>.");
        }
    }

    // ────────────── point capture ──────────────

    /**
     * Capture a RouteNode from the current player state, according to the editing
     * route's mode. NORMAL: player xz. AOTV: the block the player is aiming at
     * (xyz), or null if not aiming at any block within reach.
     */
    private RouteNode capturePoint() {
        if (editing.getMode() == RouteMode.AOTV) {
            BlockPos pos = raycastBlockPos();
            if (pos == null) {
                ChatUtils.sendError("AOTV: not aiming at a block. Aim at the target block and retry.");
                return null;
            }
            return new RouteNode(pos.getX(), pos.getY(), pos.getZ());
        }
        return new RouteNode(currentPlayerX(), currentPlayerZ());
    }

    private static String describe(RouteNode n) {
        if (Double.isNaN(n.y) || n.y == 0.0) {
            return "(" + String.format("%.2f", n.x) + ", " + String.format("%.2f", n.z) + ")";
        }
        return "(" + String.format("%.2f", n.x) + ", " + String.format("%.2f", n.y)
                + ", " + String.format("%.2f", n.z) + ")";
    }

    /**
     * Raycast from the player's eye along their look vector, returning the block
     * hit (as a BlockPos) or null if nothing is hit within interaction range.
     */
    public static BlockPos raycastBlockPos() {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.player == null || mc.world == null) return null;
        PlayerEntity p = mc.player;
        double reach;
        try {
            reach = p.getBlockInteractionRange();
        } catch (Throwable t) {
            reach = 5.0;
        }
        Vec3d eye = p.getEyePos();
        Vec3d look = p.getRotationVec(1.0f);
        Vec3d end = eye.add(look.multiply(reach));
        BlockHitResult hit = mc.world.raycast(new RaycastContext(
                eye, end,
                RaycastContext.ShapeType.OUTLINE,
                RaycastContext.FluidHandling.NONE,
                p));
        if (hit == null || hit.getType() != HitResult.Type.BLOCK) return null;
        return hit.getBlockPos();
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
