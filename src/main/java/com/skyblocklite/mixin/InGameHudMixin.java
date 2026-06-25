package com.skyblocklite.mixin;

import com.skyblocklite.SkyblockLiteClient;
import com.skyblocklite.failsafe.EmergencyType;
import com.skyblocklite.failsafe.FailsafeManager;
import com.skyblocklite.reaction.ReactionPlayer;
import com.skyblocklite.reaction.ReactionRecorder;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.hud.InGameHud;
import net.minecraft.client.render.RenderTickCounter;
import net.minecraft.util.Colors;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Injects SkyblockLite's HUD layer on top of the vanilla HUD.
 */
@Mixin(InGameHud.class)
public class InGameHudMixin {

    @Inject(
        method = { "render" },
        at = @At("TAIL")
    )
    private void skyblocklite$renderHud(DrawContext context, RenderTickCounter tickCounter, CallbackInfo ci) {
        if (SkyblockLiteClient.getInstance() == null) return;
        SkyblockLiteClient inst = SkyblockLiteClient.getInstance();
        if (inst.getHudManager() == null) return;

        float partial;
        try {
            partial = tickCounter.getTickProgress(false);
        } catch (Throwable t) {
            partial = 1.0f;
        }
        inst.getHudManager().render(context, partial);

        // Drive high-frequency rotation recording + interpolation playback.
        ReactionRecorder.getInstance().onFrame();
        ReactionPlayer.getInstance().onFrame();

        drawFailsafeOverlay(context);
        drawRecordingOverlay(context);
    }

    private void drawFailsafeOverlay(DrawContext context) {
        FailsafeManager fm = FailsafeManager.getInstance();
        if (!fm.hasTriggeredFailsafe()) return;
        EmergencyType type = fm.getTriggeredType();
        if (type == EmergencyType.NONE) return;

        MinecraftClient mc = MinecraftClient.getInstance();
        int sw = mc.getWindow().getScaledWidth();
        int sh = mc.getWindow().getScaledHeight();
        int cx = sw / 2;
        int cy = sh / 2;

        // Red flashing tint background
        long t = System.currentTimeMillis();
        float pulse = 0.35f + 0.20f * (float) Math.sin(t / 120.0);
        int alpha = (int) (pulse * 90);
        int bg = (alpha << 24) | 0xFF0000;
        context.fill(0, 0, sw, sh, bg);

        // Banner lines (centered)
        String line1 = "\u00a7c\u00a7lFAILSAFE TRIGGERED";
        String line2 = "\u00a7e" + type.label;
        String line3;
        if (ReactionPlayer.getInstance().isRunning()) {
            line3 = "\u00a7fReacting...";
        } else {
            line3 = "\u00a77Preparing reaction";
        }

        int w1 = mc.textRenderer.getWidth(line1);
        int w2 = mc.textRenderer.getWidth(line2);
        int w3 = mc.textRenderer.getWidth(line3);

        int baseY = cy - 30;
        context.drawText(mc.textRenderer, line1, cx - w1 / 2, baseY, 0xFF5555, true);
        context.drawText(mc.textRenderer, line2, cx - w2 / 2, baseY + 18, 0xFFFF55, true);
        context.drawText(mc.textRenderer, line3, cx - w3 / 2, baseY + 36, 0xFFFFFF, true);
    }

    private void drawRecordingOverlay(DrawContext context) {
        if (!ReactionRecorder.getInstance().isRecording()) return;
        MinecraftClient mc = MinecraftClient.getInstance();
        String msg = "\u00a7a\u00a7lRECORDING: " + ReactionRecorder.getInstance().getCurrentName()
                + "  (type .record stop to finish)";
        int w = mc.textRenderer.getWidth(msg);
        int x = mc.getWindow().getScaledWidth() / 2 - w / 2;
        context.fill(x - 4, 2, x + w + 4, 14, 0x80000000);
        context.drawText(mc.textRenderer, msg, x, 4, 0x55FF55, true);
    }
}