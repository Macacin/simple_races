package net.simpleraces.mixin;

import io.redspace.ironsspellbooks.api.magic.MagicData;
import io.redspace.ironsspellbooks.api.spells.AbstractSpell;
import io.redspace.ironsspellbooks.api.spells.CastSource;
import io.redspace.ironsspellbooks.capabilities.magic.PlayerCooldowns;
import net.minecraft.world.entity.player.Player;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.simpleraces.procedures.race.SeleniteRaceMechanics;
import net.simpleraces.procedures.race.WarlockRaceMechanics;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = AbstractSpell.class, remap = false)
public abstract class IronsSpellHarvestMixin {
    private static final String ON_CAST_TARGET =
            "Lio/redspace/ironsspellbooks/api/spells/AbstractSpell;onCast(" +
                    "Lnet/minecraft/world/level/Level;ILnet/minecraft/world/entity/LivingEntity;" +
                    "Lio/redspace/ironsspellbooks/api/spells/CastSource;" +
                    "Lio/redspace/ironsspellbooks/api/magic/MagicData;)V";

    @Redirect(method = "canBeCastedBy", at = @At(value = "INVOKE",
            target = "Lio/redspace/ironsspellbooks/api/magic/MagicData;getMana()F"))
    private float simpleraces$ignoreHarvestMana(MagicData instance, int spellLevel, CastSource source,
                                                MagicData magicData, Player player) {
        return WarlockRaceMechanics.isHarvestReady(player) ? Float.MAX_VALUE : instance.getMana();
    }

    @Redirect(method = "canBeCastedBy", at = @At(value = "INVOKE",
            target = "Lio/redspace/ironsspellbooks/capabilities/magic/PlayerCooldowns;isOnCooldown(Lio/redspace/ironsspellbooks/api/spells/AbstractSpell;)Z"))
    private boolean simpleraces$ignoreHarvestCooldown(PlayerCooldowns instance, AbstractSpell spell,
                                                       int spellLevel, CastSource source, MagicData magicData,
                                                       Player player) {
        return !WarlockRaceMechanics.isHarvestReady(player) && instance.isOnCooldown(spell);
    }

    @Inject(method = "castSpell", at = @At(value = "INVOKE", target = ON_CAST_TARGET,
            shift = At.Shift.BEFORE))
    private void simpleraces$beginHarvestCapture(Level level, int spellLevel, ServerPlayer player,
                                                  CastSource source, boolean triggerCooldown,
                                                  CallbackInfo ci) {
        WarlockRaceMechanics.beginCastCapture(player);
        SeleniteRaceMechanics.beginCastCapture(player);
    }

    @Inject(method = "castSpell", at = @At(value = "INVOKE", target = ON_CAST_TARGET,
            shift = At.Shift.AFTER))
    private void simpleraces$endHarvestCapture(Level level, int spellLevel, ServerPlayer player,
                                                CastSource source, boolean triggerCooldown,
                                                CallbackInfo ci) {
        WarlockRaceMechanics.endCastCapture();
        SeleniteRaceMechanics.endCastCapture();
    }
}
