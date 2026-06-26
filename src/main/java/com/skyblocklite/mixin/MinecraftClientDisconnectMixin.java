package com.skyblocklite.mixin;

import com.skyblocklite.failsafe.FailsafeManager;
import net.minecraft.client.MinecraftClient;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Hooks MinecraftClient.onDisconnected() to notify the FailsafeManager when the
 * client loses its connection to the server. This fires for both server-initiated
 * and client-initiated disconnects, after the DisconnectedScreen reason is set.
 */
@Mixin(MinecraftClient.class)
public class MinecraftClientDisconnectMixin {

    @Inject(
        method = "onDisconnected",
        at = @At("HEAD")
    )
    private void skyblocklite$onDisconnected(CallbackInfo ci) {
        FailsafeManager.getInstance().onDisconnect(null);
    }
}
