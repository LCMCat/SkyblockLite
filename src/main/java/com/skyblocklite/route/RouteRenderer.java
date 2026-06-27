package com.skyblocklite.route;

import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderEvents;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.Camera;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.math.Vec3d;

/**
 * Renders the active route's node polyline and the current target node
 * highlight in the world, while RoutePlayer is RUNNING or PAUSED.
 *
 * Registered against WorldRenderEvents.AFTER_ENTITIES. The matrices provided
 * by the context are camera-relative, so world positions are offset by the
 * camera position before being drawn.
 */
public final class RouteRenderer {

    private static boolean registered = false;

    private static final int LINE_COLOR = 0x33FFFFFF;   // ARGB, translucent cyan-ish white
    private static final int TARGET_COLOR = 0xFFE6A800; // ARGB, orange
    private static final int NODE_COLOR = 0xFF4CAF50;   // ARGB, green

    private RouteRenderer() {}

    public static void register() {
        if (registered) return;
        registered = true;
        WorldRenderEvents.AFTER_ENTITIES.register(RouteRenderer::onRender);
    }

    private static void onRender(WorldRenderContext ctx) {
        RouteSettings settings = RouteSettingsHolder.getSettings();
        if (!settings.render) return;

        RoutePlayer rp = RoutePlayer.getInstance();
        RoutePlayer.State st = rp.getState();
        if (st != RoutePlayer.State.RUNNING && st != RoutePlayer.State.PAUSED) return;
        Route route = rp.getActive();
        if (route == null || route.size() == 0) return;

        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.player == null) return;

        Camera camera = mc.gameRenderer.getCamera();
        Vec3d cam = camera.getPos();
        double cx = cam.x, cy = cam.y, cz = cam.z;

        MatrixStack matrices = ctx.matrices();
        VertexConsumer lines = ctx.consumers().getBuffer(RenderLayer.getLines());

        matrices.push();

        // NORMAL: render at player eye height so the line sits near the player's path.
        // AOTV: each node has its own Y (block center = y + 0.5), lines follow the actual Y.
        boolean isAotv = route.getMode() == RouteMode.AOTV;
        double playerY = mc.player.getY() + 0.5;

        int currentIdx = rp.getCurrentIndex() - 1; // 0-based
        if (currentIdx < 0) currentIdx = 0;

        // Draw the player -> first target segment, then node-to-node segments.
        double prevX = mc.player.getX();
        double prevY = playerY;
        double prevZ = mc.player.getZ();
        for (int i = 0; i < route.size(); i++) {
            RouteNode n = route.get(i);
            double nodeY = isAotv ? (n.y + 0.5) : playerY;
            int color = (i == currentIdx) ? TARGET_COLOR : LINE_COLOR;
            drawLine(lines, matrices,
                    prevX - cx, prevY - cy, prevZ - cz,
                    n.x - cx, nodeY - cy, n.z - cz,
                    color);
            // node marker (small cross)
            drawNodeMarker(lines, matrices, n.x - cx, nodeY - cy, n.z - cz,
                    (i == currentIdx) ? TARGET_COLOR : NODE_COLOR);
            prevX = n.x;
            prevY = nodeY;
            prevZ = n.z;
        }

        matrices.pop();
    }

    private static void drawLine(VertexConsumer vc, MatrixStack matrices,
                                 double x1, double y1, double z1,
                                 double x2, double y2, double z2,
                                 int argb) {
        float r = ((argb >> 16) & 0xFF) / 255f;
        float g = ((argb >> 8) & 0xFF) / 255f;
        float b = (argb & 0xFF) / 255f;
        float a = ((argb >> 24) & 0xFF) / 255f;

        float dx = (float) (x2 - x1);
        float dy = (float) (y2 - y1);
        float dz = (float) (z2 - z1);
        float len = (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
        float nx = len > 0 ? dx / len : 0f;
        float ny = len > 0 ? dy / len : 1f;
        float nz = len > 0 ? dz / len : 0f;

        MatrixStack.Entry entry = matrices.peek();
        vc.vertex(entry, (float) x1, (float) y1, (float) z1)
                .color(r, g, b, a)
                .normal(entry, nx, ny, nz);
        vc.vertex(entry, (float) x2, (float) y2, (float) z2)
                .color(r, g, b, a)
                .normal(entry, nx, ny, nz);
    }

    private static void drawNodeMarker(VertexConsumer vc, MatrixStack matrices,
                                       double x, double y, double z, int argb) {
        float r = ((argb >> 16) & 0xFF) / 255f;
        float g = ((argb >> 8) & 0xFF) / 255f;
        float b = (argb & 0xFF) / 255f;
        float a = ((argb >> 24) & 0xFF) / 255f;
        float s = 0.3f;

        // a small 3-axis cross centered on the node
        MatrixStack.Entry e = matrices.peek();
        // x axis
        vc.vertex(e, (float) (x - s), (float) y, (float) z).color(r, g, b, a).normal(e, 1f, 0f, 0f);
        vc.vertex(e, (float) (x + s), (float) y, (float) z).color(r, g, b, a).normal(e, 1f, 0f, 0f);
        // y axis
        vc.vertex(e, (float) x, (float) (y - s), (float) z).color(r, g, b, a).normal(e, 0f, 1f, 0f);
        vc.vertex(e, (float) x, (float) (y + s), (float) z).color(r, g, b, a).normal(e, 0f, 1f, 0f);
        // z axis
        vc.vertex(e, (float) x, (float) y, (float) (z - s)).color(r, g, b, a).normal(e, 0f, 0f, 1f);
        vc.vertex(e, (float) x, (float) y, (float) (z + s)).color(r, g, b, a).normal(e, 0f, 0f, 1f);
    }
}
