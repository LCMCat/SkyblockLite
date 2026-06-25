package com.skyblocklite.mixin;

import com.skyblocklite.module.implement.render.FullBrightModule;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.option.SimpleOption;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(SimpleOption.class)
public class FullBrightMixin {

    @Inject(
        method = "getValue",
        at = @At("HEAD"),
        cancellable = true
    )
    private <T> void skyblocklite$overrideGamma(CallbackInfoReturnable<T> cir) {
        if (!FullBrightModule.isActive()) return;
        SimpleOption<?> self = (SimpleOption<?>) (Object) this;
        SimpleOption<Double> gamma = MinecraftClient.getInstance().options.getGamma();
        if (self == gamma) {
            cir.setReturnValue((T) Double.valueOf(FullBrightModule.getTargetGamma()));
        }
    }
}
