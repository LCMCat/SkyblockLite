package com.skyblocklite.remote;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.Framebuffer;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.client.util.ScreenshotRecorder;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Base64;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;

/**
 * Asynchronous framebuffer screenshot capture.
 *
 * Uses Minecraft's {@link ScreenshotRecorder#takeScreenshot} which is the
 * version-safe way to read the framebuffer (the 1.21.10 render backend uses
 * GpuTexture, not raw GL handles). The capture + PNG encode runs on the render
 * thread (inside the takeScreenshot callback), then base64 encoding of the PNG
 * bytes is offloaded to a worker so the WebSocket response stays non-blocking.
 *
 * MUST be called on the client/render thread.
 */
public final class ScreenshotUtil {

    private ScreenshotUtil() {}

    private static final ExecutorService ENCODER =
            Executors.newSingleThreadExecutor(r -> {
                Thread t = new Thread(r, "SkyblockLite-ScreenshotEncoder");
                t.setDaemon(true);
                return t;
            });

    public static void captureAsync(Consumer<String> onDone) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc == null) { onDone.accept(null); return; }
        Framebuffer fb = mc.getFramebuffer();
        if (fb == null) { onDone.accept(null); return; }
        try {
            ScreenshotRecorder.takeScreenshot(fb, img -> {
                Path tmp = null;
                try {
                    tmp = Files.createTempFile("sbl_shot_", ".png");
                    img.writeTo(tmp);
                } catch (Throwable t) {
                    try { img.close(); } catch (Throwable ignored) {}
                    onDone.accept(null);
                    return;
                }
                try { img.close(); } catch (Throwable ignored) {}
                final Path file = tmp;
                ENCODER.submit(() -> {
                    try {
                        byte[] png = Files.readAllBytes(file);
                        Files.deleteIfExists(file);
                        onDone.accept(Base64.getEncoder().encodeToString(png));
                    } catch (Throwable t) {
                        onDone.accept(null);
                    }
                });
            });
        } catch (Throwable t) {
            onDone.accept(null);
        }
    }
}
