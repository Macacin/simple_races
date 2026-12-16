package net.simpleraces.mixin.client;

import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.resources.ResourceLocation;
import net.simpleraces.client.RaceSkins;
import net.simpleraces.effect.ModEffects;
import net.simpleraces.network.SimpleracesModVariables;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Replaces the player's skin texture with their chosen race's skin when the
 * player enabled "Keep race skin in game". Works seamlessly for 3rd person,
 * 1st-person hands, and armor layers without requiring external render hooks.
 */
@Mixin(value = AbstractClientPlayer.class, remap = false)
public abstract class AbstractClientPlayerSkinMixin {
    @Inject(method = "getSkin", at = @At("RETURN"), cancellable = true, remap = false)
    private void simpleraces$applyRaceSkin(CallbackInfoReturnable<PlayerSkin> cir) {
        AbstractClientPlayer self = (AbstractClientPlayer) (Object) this;
        SimpleracesModVariables.PlayerVariables vars = SimpleracesModVariables.getPlayerVariables(self);
        if (!vars.selected || !vars.keepRaceSkin) {
            return;
        }
        // Let Werewolf beast form and Merfolk water form keep their dynamic transformation skins.
        if (vars.werewolf && self.hasEffect(ModEffects.BEAST_FORM)) {
            return;
        }
        if (vars.merfolk && self.isInWater()) {
            return;
        }
        ResourceLocation raceTexture = RaceSkins.textureFor(vars.getRaceName());
        if (raceTexture == null) {
            return;
        }
        PlayerSkin base = cir.getReturnValue();
        if (base == null) {
            return;
        }
        cir.setReturnValue(new PlayerSkin(
                raceTexture,
                base.textureUrl(),
                base.capeTexture(),
                base.elytraTexture(),
                PlayerSkin.Model.WIDE,
                base.secure()
        ));
    }
}
