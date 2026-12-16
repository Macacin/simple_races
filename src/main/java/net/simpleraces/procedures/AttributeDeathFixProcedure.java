package net.simpleraces.procedures;

import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.simpleraces.configuration.SimpleRPGRacesConfiguration;
import net.simpleraces.effect.ModEffects;
import net.simpleraces.entity.WerewolfState;
import net.simpleraces.network.SimpleracesModVariables;
import net.simpleraces.procedures.race.CyclopsRaceMechanics;
import net.simpleraces.procedures.race.MerfolkRaceMechanics;
import net.simpleraces.procedures.race.GargoyleRaceMechanics;
import net.simpleraces.procedures.race.RaceStateCleanup;
import net.simpleraces.procedures.race.SeleniteRaceMechanics;
import net.simpleraces.procedures.race.WarlockRaceMechanics;
import net.simpleraces.procedures.race.WerewolfRaceMechanics;

/** Rebuilds non-persistent race attributes after a player clone/reconnect. */
@EventBusSubscriber
public final class AttributeDeathFixProcedure {
    private static final String FAIRY_GRANTED_FLIGHT_TAG = "simpleraces_fairy_granted_flight";
    private static final String SAVED_HEALTH_RATIO_TAG = "simpleraces.savedHealthRatio";

    private AttributeDeathFixProcedure() {
    }

    @SubscribeEvent
    public static void onPlayerRespawned(PlayerEvent.PlayerRespawnEvent event) {
        Player player = event.getEntity();
        if (!player.level().isClientSide()) {
            restoreRaceState(player, !event.isEndConquered(), event.isEndConquered());
        }
    }

    @SubscribeEvent
    public static void restoreRaceStateOnLogin(PlayerEvent.PlayerLoggedInEvent event) {
        Player player = event.getEntity();
        if (!player.level().isClientSide()) restoreRaceState(player, false, true);
    }

    @SubscribeEvent
    public static void rememberHealthOnLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (!event.getEntity().level().isClientSide()) rememberHealthRatio(event.getEntity());
    }

    @SubscribeEvent
    public static void rememberHealthPeriodically(PlayerTickEvent.Post event) {
        Player player = event.getEntity();
        if (!player.level().isClientSide() && player.tickCount % 20 == 0) {
            rememberHealthRatio(player);
        }
    }

    public static void execute(net.minecraft.world.entity.Entity entity) {
        if (entity instanceof Player player && !player.level().isClientSide()) {
            restoreRaceState(player, true, false);
        }
    }

    private static void restoreRaceState(Player player, boolean healAfterDeath, boolean useSavedRatio) {
        var vars = SimpleracesModVariables.getPlayerVariables(player);
        vars.normalizeRaceSelection();
        float healthRatio = readHealthRatio(player, useSavedRatio);
        restoreAndSyncWerewolfForm(player);
        MobEffectInstance fervor = player.getEffect(ModEffects.FERVOR);
        RaceStateCleanup.removeAttributeModifiers(player);

        AttributeInstance maxHealth = player.getAttribute(Attributes.MAX_HEALTH);
        if (maxHealth != null) maxHealth.setBaseValue(configuredBaseHealth(vars));

        if (vars.merfolk) {
            MerfolkRaceMechanics.apply(player);
        } else if (vars.werewolf) {
            WerewolfRaceMechanics.applyTick(player);
        } else if (vars.gargoyle) {
            GargoyleRaceMechanics.restoreAttributes(player);
        } else if (vars.warlock) {
            WarlockRaceMechanics.refreshAttributes(player, true);
        } else if (vars.selenite) {
            SeleniteRaceMechanics.refreshAttributes(player, true);
        } else if (vars.cyclops) {
            CyclopsRaceMechanics.refreshAttributes(player, true);
        }

        if (vars.fairy) restoreFairyFlight(player);
        if (vars.orc && fervor != null) {
            ModEffects.FERVOR.get().addAttributeModifiers(player.getAttributes(), fervor.getAmplifier());
        } else if (fervor != null) {
            player.removeEffect(ModEffects.FERVOR);
        }

        if (healAfterDeath) {
            player.setHealth(player.getMaxHealth());
        } else {
            player.setHealth(Math.max(1.0F, Math.min(player.getMaxHealth(), healthRatio * player.getMaxHealth())));
        }

        if (healAfterDeath && vars.elf) {
            player.addEffect(new MobEffectInstance(MobEffects.REGENERATION, 20, 10, false, false));
        }
        rememberHealthRatio(player);
        vars.syncPlayerVariables(player);
    }

    private static float readHealthRatio(Player player, boolean useSavedRatio) {
        if (useSavedRatio && player.getPersistentData().contains(SAVED_HEALTH_RATIO_TAG)) {
            return Math.max(0.0F, Math.min(1.0F,
                    player.getPersistentData().getFloat(SAVED_HEALTH_RATIO_TAG)));
        }
        float max = player.getMaxHealth();
        return max <= 0.0F ? 1.0F : Math.max(0.0F, Math.min(1.0F, player.getHealth() / max));
    }

    public static void rememberHealthRatio(Player player) {
        float max = player.getMaxHealth();
        if (max > 0.0F && player.isAlive()) {
            player.getPersistentData().putFloat(SAVED_HEALTH_RATIO_TAG,
                    Math.max(0.0F, Math.min(1.0F, player.getHealth() / max)));
        }
    }

    private static void restoreAndSyncWerewolfForm(Player player) {
        var vars = SimpleracesModVariables.getPlayerVariables(player);
        if (!vars.werewolf) {
            WerewolfState.clearForm(player);
        } else if (player.hasEffect(ModEffects.WEREWOLF_TRANSFORMATION) && WerewolfState.isHuman(player)) {
            WerewolfState.transformToBeast(player);
        } else {
            WerewolfState.sync(player);
        }
    }

    private static double configuredBaseHealth(SimpleracesModVariables.PlayerVariables vars) {
        if (!vars.selected) return RaceStateCleanup.VANILLA_MAX_HEALTH;
        if (vars.dwarf) return SimpleRPGRacesConfiguration.DWARF_MAX_HEALTH.get();
        if (vars.elf) return SimpleRPGRacesConfiguration.ELF_MAX_HEALTH.get();
        if (vars.merfolk) return SimpleRPGRacesConfiguration.MERFOLK_SURFACE_HEALTH.get();
        if (vars.serpentin) return SimpleRPGRacesConfiguration.SERPENTIN_MAX_HEALTH.get();
        if (vars.aracha) return SimpleRPGRacesConfiguration.ARACHA_MAX_HEALTH.get();
        if (vars.halfdead) return SimpleRPGRacesConfiguration.HALFDEAD_MAX_HEALTH.get();
        if (vars.fairy) return SimpleRPGRacesConfiguration.FAIRY_MAX_HEALTH.get();
        if (vars.selenite) return SimpleRPGRacesConfiguration.SELENITE_MAX_HEALTH.get();
        if (vars.cyclops) return SimpleRPGRacesConfiguration.CYCLOPS_MAX_HEALTH.get();
        if (vars.gargoyle || vars.warlock || vars.mechari) return 16.0D;
        return RaceStateCleanup.VANILLA_MAX_HEALTH;
    }

    private static void restoreFairyFlight(Player player) {
        boolean hasVanillaPrivileges = player.getAbilities().instabuild || player.isSpectator();
        boolean exhausted = player.getPersistentData().getBoolean("simpleraces_fairy_exhausted");
        if (!hasVanillaPrivileges && !exhausted && !player.getAbilities().mayfly) {
            player.getPersistentData().putBoolean(FAIRY_GRANTED_FLIGHT_TAG, true);
            player.getAbilities().mayfly = true;
        }
        if (!exhausted) {
            player.getAbilities().setFlyingSpeed(0.025F
                    * SimpleRPGRacesConfiguration.FAIRY_FLY_SPEED_MULTIPLY.get().floatValue());
        }
        player.onUpdateAbilities();
    }
}
