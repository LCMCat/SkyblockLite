package com.skyblocklite.mixin;

import com.skyblocklite.SkyblockLiteClient;
import com.skyblocklite.hud.HudManager;
import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.screen.ChatScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ChatScreen.class)
public class ChatScreenMixin {

    @Inject(method = "mouseClicked", at = @At("HEAD"), cancellable = true)
    private void skyblocklite$onMouseClicked(Click click, boolean doubled, CallbackInfoReturnable<Boolean> cir) {
        SkyblockLiteClient inst = SkyblockLiteClient.getInstance();
        if (inst == null) return;
        HudManager hud = inst.getHudManager();
        if (hud == null || !hud.isEditMode()) return;

        if (click.button() == 0) {
            if (hud.onMouseClicked(click.x(), click.y(), click.button())) {
                cir.setReturnValue(true);
            }
        }
    }
}
