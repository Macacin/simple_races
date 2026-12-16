package net.simpleraces.procedures.race;

import net.minecraft.core.Holder;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.simpleraces.configuration.SimpleRPGRacesConfiguration;
import net.simpleraces.effect.ModEffects;
import net.simpleraces.entity.WerewolfState;
import net.simpleraces.network.SimpleracesModVariables;

/** Keeps the single, visible inventory effect for each temporary race state. */
public final class RaceStatusEffectHandler {
    private RaceStatusEffectHandler() {
    }

    public static void update(Player player, Level level, SimpleracesModVariables.PlayerVariables vars) {
        if (level.isClientSide()) {
            return;
        }

        boolean underground = vars.dwarf && DwarfRaceMechanics.isUnderground(level, player);
        int undergroundLevel = underground && player.getY() < 0.0D
                && SimpleRPGRacesConfiguration.DWARF_SUBZERO_EFFECTS.get() ? 1 : 0;

        sync(player, ModEffects.BEAST_FORM, vars.werewolf && WerewolfState.isBeast(player), 0);
        sync(player, ModEffects.FOREST_BLESSING,
                vars.elf && player.getPersistentData().getInt("simpleraces.elfForestGraceTicks") > 0, 0);
        sync(player, ModEffects.UNDERWATER_GRACE, vars.merfolk && player.isInWater(), 0);
        sync(player, ModEffects.UNDERGROUND, underground, undergroundLevel);
        sync(player, ModEffects.OVERHEAT,
                vars.dragon && SimpleracesModVariables.getHeat(player).isOverheated(), 0);
        sync(player, ModEffects.FAIRY_FLIGHT,
                vars.fairy && !player.getPersistentData().getBoolean("simpleraces_fairy_exhausted"), 0);
        sync(player, ModEffects.DEEP_SLEEP, vars.orc && player.isSleeping(), 0);
        sync(player, ModEffects.SOUL_POWER, vars.warlock && vars.warlockSouls > 0,
                Math.max(0, vars.warlockSouls - 1));
        int missingSouls = WarlockRaceMechanics.MAX_SOULS - vars.warlockSouls;
        sync(player, ModEffects.MISSING_SOULS, vars.warlock && missingSouls > 0,
                Math.max(0, missingSouls - 1));
        sync(player, ModEffects.STAR_RESONANCE,
                vars.selenite && player.getPersistentData().getBoolean(SeleniteRaceMechanics.NEAR_STAR_TAG), 0);
        sync(player, ModEffects.CYCLOPS_FOCUS,
                vars.cyclops && player.getPersistentData().getBoolean(CyclopsRaceMechanics.FOCUS_ACTIVE_TAG), 0);
    }

    private static void sync(Player player, Holder<MobEffect> effect, boolean active, int amplifier) {
        MobEffectInstance current = player.getEffect(effect);
        if (!active) {
            if (current != null) {
                player.removeEffect(effect);
            }
            return;
        }

        if (current == null || current.getAmplifier() != amplifier || !current.isInfiniteDuration()) {
            player.removeEffect(effect);
            player.addEffect(new MobEffectInstance(effect, MobEffectInstance.INFINITE_DURATION,
                    amplifier, false, false, true));
        }
    }
}
