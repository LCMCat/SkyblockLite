package com.skyblocklite.mixin;

import com.skyblocklite.module.implement.render.SuperpairsSolverModule;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.ingame.GenericContainerScreen;
import net.minecraft.client.gui.screen.ingame.HandledScreen;
import net.minecraft.screen.GenericContainerScreenHandler;
import net.minecraft.screen.slot.Slot;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Injects SuperpairsSolver overlay rendering into container screens.
 */
@Mixin(HandledScreen.class)
public abstract class HandledScreenMixin {

    @Shadow
    protected int x;

    @Shadow
    protected int y;

    @Inject(
        method = "render",
        at = @At("TAIL")
    )
    private void skyblocklite$renderOverlay(DrawContext context, int mouseX, int mouseY, float delta, CallbackInfo ci) {
        if (!((Object) this instanceof GenericContainerScreen container)) return;

        SuperpairsSolverModule mod = SuperpairsSolverModule.getInstance();
        if (mod == null) return;

        String chestName = container.getTitle().getString();
        if (!chestName.startsWith("Superpairs (")) return;

        if (!(container.getScreenHandler() instanceof GenericContainerScreenHandler handler)) return;

        int rows = handler.getRows();
        int chestSize = rows * 9 + 36;

        // Iterate over matching slot groups and draw coloured overlays
        for (SuperpairsSolverModule.SlotMatch match : mod.getMatches()) {
            int color = match.color();
            for (int slotIndex : match.slotIndices()) {
                if (slotIndex >= handler.slots.size()) continue;
                Slot slot = handler.slots.get(slotIndex);

                int slotX = this.x + slot.x;
                int slotY = this.y + slot.y;

                // Adjust for smaller chests (same logic as original)
                if (chestSize != 90) {
                    slotY += (6 - (chestSize - 36) / 9) * 9;
                }

                context.fill(slotX, slotY, slotX + 16, slotY + 16, color);
            }
        }
    }
}
