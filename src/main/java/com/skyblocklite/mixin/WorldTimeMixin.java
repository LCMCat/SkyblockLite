package com.skyblocklite.mixin;

import com.skyblocklite.module.implement.world.TimeChangerModule;
import net.minecraft.client.network.ClientPlayNetworkHandler;
import net.minecraft.network.packet.s2c.play.WorldTimeUpdateS2CPacket;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ClientPlayNetworkHandler.class)
public class WorldTimeMixin {

    @Inject(
        method = "onWorldTimeUpdate",
        at = @At("HEAD"),
        cancellable = true
    )
    private void skyblocklite$cancelTimeUpdate(WorldTimeUpdateS2CPacket packet, CallbackInfo ci) {
        if (TimeChangerModule.isActive()) {
            ci.cancel();
        }
    }
}
