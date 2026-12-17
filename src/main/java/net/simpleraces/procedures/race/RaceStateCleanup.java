package net.simpleraces.procedures.race;

import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.common.NeoForgeMod;
import net.simpleraces.configuration.SimpleRPGRacesConfiguration;
import net.simpleraces.compat.PehkuiCompat;
import net.simpleraces.effect.ModEffects;
import net.simpleraces.entity.WerewolfState;
import net.simpleraces.entity.mechari.MechariFamiliarService;
import net.simpleraces.mechari.item.MechariInnateItemService;
import net.simpleraces.network.ModMessages;
import net.simpleraces.network.SimpleracesModVariables;
import net.simpleraces.network.SyncAmbientEffectsPacket;
import net.simpleraces.network.SyncFairyFlightPacket;
import net.simpleraces.network.SyncGargoyleStancePacket;
import net.simpleraces.network.SyncHeatPacket;
import net.simpleraces.util.AttributeCompat;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.UUID;

/** Centralized cleanup for state that race tick handlers normally own. */
public final class RaceStateCleanup {
    public static final double VANILLA_MAX_HEALTH = 20.0D;

    private static final UUID ELF_SPEED = uuid("f2b4c6d8-7e9f-4a12-b3c4-556677889901");
    private static final UUID ARACHA_ATTACK_SPEED = uuid("76557286-c292-421d-8c2e-f7b7bc77abd9");
    private static final UUID FERVOR_ATTACK_SPEED = uuid("1f6c1b94-2d7d-42f8-bbdc-a4a58cebede3");
    private static final UUID ORC_DAMAGE = uuid("b4b4c6d8-7e9f-4a12-b3c4-556677889900");
    private static final UUID ORC_MAGIC = uuid("c5d4e6f8-2d3e-4f5a-b6c7-d8e9f0a1b2c3");
    private static final UUID ORC_RAGE = uuid("d6e7f8a9-b0c1-d2e3-f4e5-d6a728b9a0b1");
    private static final UUID MERFOLK_LAND_DAMAGE = uuid("e7e3c8a0-1d2b-4c9f-a1be-123456789abc");
    private static final UUID MERFOLK_WATER_DAMAGE = uuid("d9f6b0c2-3e97-4a84-8f45-abcdef012345");
    private static final UUID MERFOLK_SWIM_SPEED = uuid("a1a3b1e3-b0c9-d4e2-f3e2-d3a7abb3a0b1");
    private static final UUID MERFOLK_WATER_HEALTH = uuid("a4a4b1e3-b0c4-d4e2-f3e2-d3a7a4b3a0b1");
    private static final UUID MERFOLK_LAND_SPEED = uuid("a1a1b1e9-b0c9-d4e2-f5e2-d3a7abb9a0b1");
    private static final UUID WEREWOLF_BEAST_DAMAGE = uuid("90e188f6-6f25-4b3f-b2bc-4f020d4e4bf7");
    private static final UUID WEREWOLF_HUMAN_DAMAGE = uuid("776ac817-8d9e-4ce3-8727-1ab84e7373fe");
    private static final UUID WEREWOLF_BEAST_SPEED = uuid("ca8e2dbb-0054-431b-96b5-d37a59397f75");
    private static final UUID WEREWOLF_HUMAN_SPEED = uuid("99044fb5-f130-41ea-9124-dc3d9a773586");
    private static final UUID WEREWOLF_BEAST_HEALTH = uuid("9809562a-faa3-45f9-83a7-4eb9228b9c5b");
    private static final UUID WEREWOLF_HUMAN_HEALTH = uuid("c561d21a-47fd-40ed-ab8b-8d457f4c6557");
    private static final UUID GARGOYLE_BASE_SPEED = uuid("1a97eb7c-b611-41ab-a391-63f7c4a8b801");
    private static final UUID GARGOYLE_BASE_DAMAGE = uuid("81b92255-8572-4304-8e3d-03289960c3b1");
    private static final UUID GARGOYLE_STANCE_SPEED = uuid("fe96b706-850d-498c-8396-79338ec9b41a");
    private static final UUID GARGOYLE_STANCE_DAMAGE = uuid("740470f3-5ce8-4cba-83fe-24afb99698c0");
    private static final UUID GARGOYLE_STANCE_HEALTH = uuid("0bd0ce01-9c14-4ec3-894d-f55476d40ef6");
    private static final UUID GARGOYLE_STANCE_ATTACK_SPEED = uuid("687530ec-670e-4ec0-bcb0-8b2adfa1a6f8");
    private static final UUID MECHARI_SNEAK_SPEED = uuid("18ec34ea-78e7-4d30-b93b-8ec4d1ae5cc5");

    private static final String[] OWNED_TAGS = {
            "fairy_flight_ticks", "fairy_falling_ticks", "simpleraces_fairy_exhausted",
            "simpleraces_fairy_landed_after_exhaustion", "simpleraces_fairy_granted_flight",
            "simpleraces.elfForestGraceTicks", "simpleraces.elfForestScanTicks",
            "simpleraces.elfForestScanResult", "simpleraces.elfCooldownFraction",
            "simpleraces.ambientSyncInitialized", "simpleraces.lastElfAmbient", "simpleraces.lastOrcAmbient",
            "dwarf_shot_arrow", "dwarf_arrow_tick",
            "simpleraces_dwarf_aim_debuff_until", "simpleraces_werewolf_transition_debuff_until",
            "simpleraces_human_last_exhaustion", "simpleraces.orcLastExhaustion",
            "simpleraces.orcHasExhaustionBaseline", "simpleraces.orcLastExhaustionTick",
            "simpleraces.raceCarryCapacity", "simpleraces.raceCarryCapacitySession",
            "simpleraces.raceCarryCapacityRetry",
            "orc_fervor_debuff_ticks", "orc_rage_strike",
            "pst_orc_shaman_rage_until", "pst_orc_skip_stupor", "pst_orc_dumb_plan_until",
            "pst_orc_berserk_power_until", "pst_fairy_extra_spent_ticks",
            "simpleraces_dragon_water_damage_until", "simpleraces_dragon_water_damage_active",
            "simpleraces_gargoyle_stance", "simpleraces_gargoyle_stance_ticks",
            "simpleraces_gargoyle_still_ticks", "simpleraces_gargoyle_crack_until",
            "simpleraces_gargoyle_transition_target", "simpleraces_gargoyle_transition_until",
            "simpleraces_gargoyle_last_attack_tick", "simpleraces_gargoyle_no_fall_until",
            "simpleraces_gargoyle_glide_active", "simpleraces_gargoyle_provoked_target",
            "simpleraces_gargoyle_provoked_until", "simpleraces_gargoyle_riposte_until",
            "simpleraces_gargoyle_talon_primary_target", "simpleraces_gargoyle_last_petrification_sound_stage",
            "simpleraces_gargoyle_stoneguard_reentry_until", "simpleraces_gargoyle_last_x",
            "simpleraces_gargoyle_last_z", "simpleraces_gargoyle_stoneguard_enter_tick",
            "simpleraces_gargoyle_cracked_weakness_until", "simpleraces_gargoyle_cracked_fatigue_until",
            "simpleraces_gargoyle_cracked_slowness_until",
            "simpleraces_aracha_bite_internal_damage", "simpleraces_serpentin_splash_tick",
            "simpleraces_serpentin_migrating_effect", "simpleraces_serpentin_splash_boosting",
            "simpleraces_selenite_near_star", "simpleraces_selenite_star_timer",
            "simpleraces_selenite_empowered_until", "simpleraces_selenite_last_near",
            "simpleraces_selenite_last_count", "simpleraces_selenite_internal_burst",
            "simpleraces_cyclops_focus_active", "simpleraces_cyclops_focus_ticks",
            "simpleraces_cyclops_focus_grace_until", "simpleraces_cyclops_locked_target",
            "simpleraces_cyclops_crossbow_aim", "simpleraces_cyclops_crossbow_aim_until",
            "simpleraces_cyclops_burst_tick", "simpleraces_cyclops_burst_target",
            "simpleraces_cyclops_last_sync_ticks", "simpleraces_cyclops_last_sync_focused",
            "simpleraces_cyclops_last_sync_target", "simpleraces_selenite_ward_cd",
            "simpleraces_cyclops_flank_cd", "simpleraces_cyclops_chain_until",
            "pst_selenite_starlight_step", "pst_selenite_astral_ward", "pst_selenite_fourth_star",
            "pst_selenite_shattered_mind", "pst_selenite_star_gravity",
            "pst_cyclops_siege_stride", "pst_cyclops_iron_flank", "pst_cyclops_unblinking_eye",
            "pst_cyclops_sunder_shot", "pst_cyclops_magebreaker_bolt", "pst_cyclops_chain_lock"
    };

    private RaceStateCleanup() {
    }

    /** Copies this mod's direct entity state when Minecraft replaces a player without a death. */
    public static void copyNonDeathCloneState(Player original, Player clone) {
        CompoundTag source = original.getPersistentData();
        CompoundTag target = clone.getPersistentData();
        for (String key : source.getAllKeys()) {
            if (isRaceOwnedCloneKey(key)) {
                Tag value = source.get(key);
                if (value != null) target.put(key, value.copy());
            }
        }

        // These two caches describe transient capabilities of the old Player
        // object and must be recalculated for the replacement object.
        target.remove("simpleraces.raceCarryCapacitySession");
        target.remove("simpleraces.pehkuiHeight");
        target.remove("simpleraces.pehkuiWidth");
    }

    private static boolean isRaceOwnedCloneKey(String key) {
        return key.startsWith("simpleraces")
                || key.startsWith("serpentin_shortened_")
                || key.startsWith("pst_")
                || key.startsWith("orc_")
                || key.startsWith("fairy_")
                || key.startsWith("dwarf_")
                || key.equals("WerewolfForm");
    }

    /** Clears the old race completely and leaves the player in vanilla no-race state. */
    public static void reset(Player player) {
        boolean fairyOwnedFlight = player.getPersistentData().getBoolean("simpleraces_fairy_granted_flight");
        boolean gargoyleGliding = player.getPersistentData().getBoolean("simpleraces_gargoyle_glide_active");
        if (player instanceof ServerPlayer serverPlayer) {
            MechariFamiliarService.recallOwned(serverPlayer, 64.0D);
        }
        MechariInnateItemService.revoke(player);
        removeOwnedVanillaDebuffs(player);
        WarlockRaceMechanics.clear(player, false);
        SeleniteRaceMechanics.clear(player);
        CyclopsRaceMechanics.clear(player);
        removeAttributeModifiers(player);
        removeOwnedEffects(player);
        clearPersistentState(player);
        resetHeat(player);
        WerewolfState.clearForm(player);

        var vars = SimpleracesModVariables.getPlayerVariables(player);
        vars.clearRaceSelection();
        vars.keepRaceSkin = false;
        vars.fervorStacks = 0;
        vars.lastTarget = null;
        vars.previousFoodLevel = player.getFoodData().getFoodLevel();
        vars.forestSpirits = Math.max(0, SimpleRPGRacesConfiguration.ELF_MAX_FOREST_SPIRITS.get());
        Arrays.fill(vars.spiritCooldowns, 0);
        vars.mechariUpgradeTier = 0;
        vars.mechariInstalledModules = 0;
        vars.mechariUpgradeCooldownUntil = 0L;
        vars.raceCapacityInitialized = false;
        RaceCarryCapacityHandler.apply(player, vars);

        AttributeInstance maxHealth = player.getAttribute(Attributes.MAX_HEALTH);
        if (maxHealth != null) {
            maxHealth.setBaseValue(VANILLA_MAX_HEALTH);
            player.setHealth(Math.min(player.getHealth(), (float) maxHealth.getValue()));
        }

        if (fairyOwnedFlight) {
            boolean keepVanillaFlight = player.getAbilities().instabuild || player.isSpectator();
            player.getAbilities().flying = keepVanillaFlight && player.getAbilities().flying;
            player.getAbilities().mayfly = keepVanillaFlight;
            player.getAbilities().setFlyingSpeed(0.05F);
            player.onUpdateAbilities();
        }
        if (gargoyleGliding) player.stopFallFlying();
        PehkuiCompat.setScales(player, 1.0F, 1.0F);
        vars.syncPlayerVariables(player);
        syncClearedClientState(player);
    }

    /** Removes transient modifiers before rebuilding the selected race after respawn. */
    public static void removeAttributeModifiers(Player player) {
        remove(player.getAttribute(Attributes.MOVEMENT_SPEED), ELF_SPEED, MERFOLK_LAND_SPEED,
                WEREWOLF_BEAST_SPEED, WEREWOLF_HUMAN_SPEED, GARGOYLE_BASE_SPEED, GARGOYLE_STANCE_SPEED,
                MECHARI_SNEAK_SPEED);
        remove(player.getAttribute(Attributes.ATTACK_DAMAGE), ORC_DAMAGE, ORC_RAGE,
                MERFOLK_LAND_DAMAGE, MERFOLK_WATER_DAMAGE, WEREWOLF_BEAST_DAMAGE,
                WEREWOLF_HUMAN_DAMAGE, GARGOYLE_BASE_DAMAGE, GARGOYLE_STANCE_DAMAGE);
        remove(player.getAttribute(Attributes.MAX_HEALTH), MERFOLK_WATER_HEALTH,
                WEREWOLF_BEAST_HEALTH, WEREWOLF_HUMAN_HEALTH, GARGOYLE_STANCE_HEALTH);
        remove(player.getAttribute(Attributes.ATTACK_SPEED), ARACHA_ATTACK_SPEED,
                FERVOR_ATTACK_SPEED, GARGOYLE_STANCE_ATTACK_SPEED);
        remove(player.getAttribute(NeoForgeMod.SWIM_SPEED), MERFOLK_SWIM_SPEED);

        for (String name : new String[]{"spell_power", "fire_spell_power", "ice_spell_power",
                "lightning_spell_power", "holy_spell_power", "ender_spell_power", "blood_spell_power",
                "evocation_spell_power", "nature_spell_power", "eldritch_spell_power"}) {
            Attribute attribute = BuiltInRegistries.ATTRIBUTE.get(
                    ResourceLocation.fromNamespaceAndPath("irons_spellbooks", name));
            if (attribute != null) {
                remove(player.getAttributes().getInstance(BuiltInRegistries.ATTRIBUTE.wrapAsHolder(attribute)), ORC_MAGIC);
            }
        }
    }

    private static void removeOwnedEffects(Player player) {
        removeEffects(player, ModEffects.BEAST_FORM, ModEffects.FOREST_BLESSING,
                ModEffects.UNDERWATER_GRACE, ModEffects.UNDERGROUND, ModEffects.OVERHEAT,
                ModEffects.FAIRY_FLIGHT, ModEffects.DEEP_SLEEP, ModEffects.SOUL_POWER,
                ModEffects.MISSING_SOULS, ModEffects.FERVOR, ModEffects.WEREWOLF_TRANSFORMATION,
                ModEffects.STAR_RESONANCE, ModEffects.CYCLOPS_FOCUS);

        // Vanilla effects are removed separately only while an ownership marker
        // proves that this mod is still supplying the active instance.
    }

    private static void removeOwnedVanillaDebuffs(Player player) {
        CompoundTag data = player.getPersistentData();
        long now = player.level().getGameTime();
        long dwarfRemaining = data.getLong("simpleraces_dwarf_aim_debuff_until") - now;
        removeIfOwned(player, MobEffects.CONFUSION, dwarfRemaining, 0);
        removeIfOwned(player, MobEffects.DIG_SLOWDOWN, dwarfRemaining, 1);

        long werewolfRemaining = data.getLong("simpleraces_werewolf_transition_debuff_until") - now;
        removeIfOwned(player, MobEffects.MOVEMENT_SLOWDOWN, werewolfRemaining, 3, 4);
        removeIfOwned(player, MobEffects.WEAKNESS, werewolfRemaining, 1);
        removeIfOwned(player, MobEffects.JUMP, werewolfRemaining, 128);
        removeIfOwned(player, MobEffects.BLINDNESS, werewolfRemaining, 1);
        removeIfOwned(player, MobEffects.HUNGER, werewolfRemaining, 0);

        long orcRemaining = data.getInt("orc_fervor_debuff_ticks");
        removeIfOwned(player, MobEffects.MOVEMENT_SLOWDOWN, orcRemaining, 0, 1, 2, 3, 4);

        removeIfOwned(player, MobEffects.WEAKNESS,
                data.getLong("simpleraces_gargoyle_cracked_weakness_until") - now, 0);
        removeIfOwned(player, MobEffects.DIG_SLOWDOWN,
                data.getLong("simpleraces_gargoyle_cracked_fatigue_until") - now, 1);
        removeIfOwned(player, MobEffects.MOVEMENT_SLOWDOWN,
                data.getLong("simpleraces_gargoyle_cracked_slowness_until") - now, 1);

        var vars = SimpleracesModVariables.getPlayerVariables(player);
        long warlockRemaining = vars.warlockPenaltyUntil - now;
        removeIfOwned(player, MobEffects.WEAKNESS, warlockRemaining, 0);
        removeIfOwned(player, MobEffects.MOVEMENT_SLOWDOWN, warlockRemaining, 0);
    }

    private static void removeIfOwned(Player player, Holder<MobEffect> effect, long ownedRemaining,
                                      int... allowedAmplifiers) {
        if (ownedRemaining <= 0L) return;
        var instance = player.getEffect(effect);
        if (instance == null || instance.isInfiniteDuration()
                || instance.getDuration() > ownedRemaining + 2L) {
            return;
        }
        for (int amplifier : allowedAmplifiers) {
            if (instance.getAmplifier() == amplifier) {
                player.removeEffect(effect);
                return;
            }
        }
    }

    private static void clearPersistentState(Player player) {
        CompoundTag data = player.getPersistentData();
        for (String key : OWNED_TAGS) data.remove(key);
        for (String key : new ArrayList<>(data.getAllKeys())) {
            if (key.startsWith("serpentin_shortened_")) {
                data.remove(key);
            }
        }
        if (data.contains(Player.PERSISTED_NBT_TAG)) {
            CompoundTag persisted = data.getCompound(Player.PERSISTED_NBT_TAG);
            persisted.remove("bite_count");
            persisted.remove("simpleraces_aracha_bite_cooldown_until");
        }
    }

    private static void resetHeat(Player player) {
        var heat = SimpleracesModVariables.getHeat(player);
        heat.setHeat(0);
        heat.setOverheated(false);
        heat.setOverheatTicks(0);
        heat.setPostOverheatExtinguishTicks(0);
    }

    private static void syncClearedClientState(Player player) {
        if (!(player instanceof ServerPlayer serverPlayer)) return;
        ModMessages.sendToPlayer(serverPlayer, new SyncHeatPacket(player.getUUID(), 0,
                SimpleRPGRacesConfiguration.DRAKONID_MAX_HEAT.get(), false, 0,
                SimpleRPGRacesConfiguration.DRAKONID_OVERHEAT_TIME.get() * 20, 0,
                DragonRaceMechanics.WATER_DAMAGE_GRACE_TICKS));
        ModMessages.sendToPlayer(serverPlayer, new SyncFairyFlightPacket(player.getUUID(), 0,
                Math.max(1, SimpleRPGRacesConfiguration.FAIRY_MAX_FLYING_TIME.get() * 20), false));
        ModMessages.sendToPlayer(serverPlayer, new SyncGargoyleStancePacket(player.getUUID(), 1, 0, 0, 1));
        ModMessages.sendToPlayer(serverPlayer, new SyncAmbientEffectsPacket(player.getUUID(), false, false));
    }

    @SafeVarargs
    private static void removeEffects(Player player, Holder<MobEffect>... effects) {
        for (Holder<MobEffect> effect : effects) player.removeEffect(effect);
    }

    private static void remove(AttributeInstance attribute, UUID... ids) {
        for (UUID id : ids) AttributeCompat.removeModifier(attribute, id);
    }

    private static UUID uuid(String value) {
        return UUID.fromString(value);
    }
}
