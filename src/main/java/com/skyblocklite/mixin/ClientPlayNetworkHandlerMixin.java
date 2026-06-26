package com.skyblocklite.mixin;

import com.skyblocklite.SkyblockLiteClient;
import com.skyblocklite.failsafe.FailsafeManager;
import com.skyblocklite.module.implement.macro.HarpBotModule;
import net.minecraft.client.network.ClientPlayNetworkHandler;
import net.minecraft.network.packet.s2c.play.GameJoinS2CPacket;
import net.minecraft.network.packet.s2c.play.PlayerRespawnS2CPacket;
import net.minecraft.network.packet.s2c.play.ScreenHandlerSlotUpdateS2CPacket;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ClientPlayNetworkHandler.class)
public class ClientPlayNetworkHandlerMixin {

    @Inject(
        method = "onScreenHandlerSlotUpdate",
        at = @At("TAIL")
    )
    private void skyblocklite$onSlotUpdate(ScreenHandlerSlotUpdateS2CPacket packet, CallbackInfo ci) {
        SkyblockLiteClient inst = SkyblockLiteClient.getInstance();
        if (inst == null) return;
        inst.getModuleManager()
                .getModule("HarpBot")
                .filter(m -> m instanceof HarpBotModule)
                .map(m -> (HarpBotModule) m)
                .ifPresent(bot -> bot.onSlotUpdate(packet));
    }

    @Inject(
        method = "onGameJoin",
        at = @At("TAIL")
    )
    private void skyblocklite$onGameJoin(GameJoinS2CPacket packet, CallbackInfo ci) {
        FailsafeManager.getInstance().onWorldJoin();
    }

    @Inject(
        method = "onPlayerRespawn",
        at = @At("TAIL")
    )
    private void skyblocklite$onPlayerRespawn(PlayerRespawnS2CPacket packet, CallbackInfo ci) {
        FailsafeManager.getInstance().onWorldJoin();
    }
}
