package com.skyblocklite.mixin;

import com.skyblocklite.module.implement.render.NameProtectModule;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.text.OrderedText;
import net.minecraft.text.Style;
import net.minecraft.text.Text;
import org.joml.Matrix4f;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.font.TextRenderer.TextLayerType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Mixin(TextRenderer.class)
public class TextRendererMixin {

    @ModifyVariable(
        method = "draw(Ljava/lang/String;FFIZLorg/joml/Matrix4f;Lnet/minecraft/client/render/VertexConsumerProvider;Lnet/minecraft/client/font/TextRenderer$TextLayerType;II)V",
        at = @At("HEAD"),
        ordinal = 0
    )
    private String skyblocklite$protectNameString(String text) {
        return NameProtectModule.protect(text);
    }

    @ModifyVariable(
        method = "draw(Lnet/minecraft/text/Text;FFIZLorg/joml/Matrix4f;Lnet/minecraft/client/render/VertexConsumerProvider;Lnet/minecraft/client/font/TextRenderer$TextLayerType;II)V",
        at = @At("HEAD"),
        ordinal = 0
    )
    private Text skyblocklite$protectNameText(Text text) {
        if (text == null) return null;
        String raw = text.getString();
        String processed = NameProtectModule.protect(raw);
        if (processed.equals(raw)) return text;
        return Text.literal(processed);
    }

    @ModifyVariable(
        method = "draw(Lnet/minecraft/text/OrderedText;FFIZLorg/joml/Matrix4f;Lnet/minecraft/client/render/VertexConsumerProvider;Lnet/minecraft/client/font/TextRenderer$TextLayerType;II)V",
        at = @At("HEAD"),
        ordinal = 0
    )
    private OrderedText skyblocklite$protectNameOrdered(OrderedText text) {
        if (text == null) return null;
        StringBuilder sb = new StringBuilder();
        text.accept((index, style, codePoint) -> {
            sb.appendCodePoint(codePoint);
            return true;
        });
        String raw = sb.toString();
        String processed = NameProtectModule.protect(raw);
        if (processed.equals(raw)) return text;
        return OrderedText.styledForwardsVisitedString(processed, Style.EMPTY);
    }
}
