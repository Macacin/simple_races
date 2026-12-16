package net.simpleraces.mixin;

import net.minecraft.world.entity.player.Player;
import net.minecraft.world.food.FoodData;
import net.simpleraces.configuration.SimpleRPGRacesConfiguration;
import net.simpleraces.network.SimpleracesModVariables;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Applies the Orc exhaustion multiplier at the exact vanilla input points. */
@Mixin(FoodData.class)
public abstract class FoodDataMixin {
    @Unique
    private Player simpleraces$currentPlayer;

    @Inject(method = "tick(Lnet/minecraft/world/entity/player/Player;)V", at = @At("HEAD"), remap = false)
    private void simpleraces$rememberPlayer(Player player, CallbackInfo ci) {
        simpleraces$currentPlayer = player;
    }

    @Redirect(method = "tick(Lnet/minecraft/world/entity/player/Player;)V",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/food/FoodData;addExhaustion(F)V",
                    remap = false), remap = false)
    private void simpleraces$scaleExhaustion(FoodData foodData, float amount) {
        Player player = simpleraces$currentPlayer;
        if (player != null && SimpleracesModVariables.getPlayerVariables(player).orc) {
            amount *= SimpleRPGRacesConfiguration.ORC_EXHAUSTION_MULTIPLIER.get().floatValue();
        }
        foodData.addExhaustion(amount);
    }

    @Inject(method = "tick(Lnet/minecraft/world/entity/player/Player;)V", at = @At("RETURN"), remap = false)
    private void simpleraces$forgetPlayer(Player player, CallbackInfo ci) {
        simpleraces$currentPlayer = null;
    }
}
