package net.simpleraces.mixin.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.simpleraces.compat.PehkuiCompat;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Preserves non-uniform X/Z width ratios for races atop vanilla {@code Attributes.SCALE}. */
@Mixin(value = PlayerRenderer.class, remap = false)
public abstract class PlayerRendererScaleMixin {
    @Inject(method = "scale(Lnet/minecraft/client/player/AbstractClientPlayer;Lcom/mojang/blaze3d/vertex/PoseStack;F)V", at = @At("TAIL"), remap = false)
    private void simpleraces$applyAspectRatio(AbstractClientPlayer player, PoseStack poseStack, float partialTick, CallbackInfo ci) {
        float ratio = PehkuiCompat.clientAspectRatio(player);
        if (Math.abs(ratio - 1.0F) > 1.0E-3F) {
            poseStack.scale(ratio, 1.0F, ratio);
        }
    }
}
