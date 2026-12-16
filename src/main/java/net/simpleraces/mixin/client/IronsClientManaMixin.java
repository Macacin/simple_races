package net.simpleraces.mixin.client;

import io.redspace.ironsspellbooks.player.ClientMagicData;
import net.minecraft.client.Minecraft;
import net.simpleraces.procedures.race.WarlockRaceMechanics;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = ClientMagicData.class, remap = false)
public abstract class IronsClientManaMixin {
    @Inject(method = "getPlayerMana", at = @At("HEAD"), cancellable = true)
    private static void simpleraces$harvestMana(CallbackInfoReturnable<Integer> cir) {
        if (Minecraft.getInstance().player != null
                && WarlockRaceMechanics.isHarvestReady(Minecraft.getInstance().player)) {
            cir.setReturnValue(Integer.MAX_VALUE);
        }
    }
}
