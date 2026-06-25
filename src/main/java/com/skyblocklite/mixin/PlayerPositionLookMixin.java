package com.skyblocklite.mixin;

import com.skyblocklite.SkyblockLiteClient;
import com.skyblocklite.failsafe.FailsafeManager;
import net.minecraft.client.network.ClientPlayNetworkHandler;
import net.minecraft.entity.EntityPosition;
import net.minecraft.network.packet.s2c.play.PlayerPositionLookS2CPacket;
import net.minecraft.network.packet.s2c.play.PositionFlag;
import net.minecraft.util.math.Vec3d;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.Set;

/**
 * Forwards PlayerPositionLookS2CPacket (S08 equivalent) to FailsafeManager
 * so the PositionRotationFailsafe can detect forced movement/rotation.
 *
 * In 1.21.10 the packet wraps an EntityPosition (position + deltaMovement + yaw + pitch)
 * and a Set<PositionFlag> of relative axes.
 */
@Mixin(ClientPlayNetworkHandler.class)
public class PlayerPositionLookMixin {

    @Inject(
            method = "onPlayerPositionLook",
            at = @At("HEAD")
    )
    private void skyblocklite$onPlayerPositionLook(PlayerPositionLookS2CPacket packet, CallbackInfo ci) {
        SkyblockLiteClient inst = SkyblockLiteClient.getInstance();
        if (inst == null) return;
        try {
            EntityPosition change = packet.change();
            Set<PositionFlag> relatives = packet.relatives();
            Vec3d pos = change.position();
            double x = pos.x;
            double y = pos.y;
            double z = pos.z;
            float yaw = change.yaw();
            float pitch = change.pitch();

            // Resolve relative flags: when a flag is set, the value is a delta
            // applied to the player's current value. Convert to absolute.
            net.minecraft.client.MinecraftClient mc = net.minecraft.client.MinecraftClient.getInstance();
            if (mc.player != null && relatives != null && !relatives.isEmpty()) {
                if (relatives.contains(PositionFlag.X)) x += mc.player.getX();
                if (relatives.contains(PositionFlag.Y)) y += mc.player.getY();
                if (relatives.contains(PositionFlag.Z)) z += mc.player.getZ();
                if (relatives.contains(PositionFlag.Y_ROT)) yaw += mc.player.getYaw();
                if (relatives.contains(PositionFlag.X_ROT)) pitch += mc.player.getPitch();
            }

            FailsafeManager.getInstance().onPositionLookPacket(x, y, z, yaw, pitch);
        } catch (Throwable ignored) {
        }
    }
}
