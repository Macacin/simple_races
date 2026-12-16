package net.simpleraces.mixin.client;

import io.redspace.ironsspellbooks.api.spells.AbstractSpell;
import io.redspace.ironsspellbooks.capabilities.magic.PlayerCooldowns;
import net.minecraft.client.Minecraft;
import net.simpleraces.procedures.race.WarlockRaceMechanics;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = PlayerCooldowns.class, remap = false)
public abstract class IronsClientCooldownMixin {
    @Inject(method = "isOnCooldown", at = @At("HEAD"), cancellable = true)
    private void simpleraces$harvestCooldown(AbstractSpell spell, CallbackInfoReturnable<Boolean> cir) {
        if (Minecraft.getInstance().player != null
                && WarlockRaceMechanics.isHarvestReady(Minecraft.getInstance().player)) {
            cir.setReturnValue(false);
        }
    }
}
