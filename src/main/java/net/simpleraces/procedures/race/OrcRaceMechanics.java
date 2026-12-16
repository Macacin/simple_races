package net.simpleraces.procedures.race;

import net.minecraft.core.Holder;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.core.registries.BuiltInRegistries;
import net.simpleraces.SimpleracesMod;
import net.simpleraces.configuration.SimpleRPGRacesConfiguration;
import net.simpleraces.effect.ModEffects;
import net.simpleraces.network.SimpleracesModVariables;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

public final class OrcRaceMechanics {
    private static final UUID ORC_DAMAGE_PENALTY_UUID = UUID.fromString("b4b4c6d8-7e9f-4a12-b3c4-556677889900");
    private static final UUID ORC_MAGIC_PENALTY_UUID = UUID.fromString("c5d4e6f8-2d3e-4f5a-b6c7-d8e9f0a1b2c3");
    private static final UUID ORC_LOW_HEALTH_BOOST_UUID = UUID.fromString("d6e7f8a9-b0c1-d2e3-f4e5-d6a728b9a0b1");
    private static final String[] SPELL_POWER_ATTRIBUTES = {
            "spell_power", "fire_spell_power", "ice_spell_power", "lightning_spell_power", "holy_spell_power",
            "ender_spell_power", "blood_spell_power", "evocation_spell_power", "nature_spell_power", "eldritch_spell_power"
    };
    // Resolved once: the attribute registry is frozen after startup.
    private static List<Holder<Attribute>> spellPowerAttributes;

    private OrcRaceMechanics() {
    }

    private static List<Holder<Attribute>> spellPowerAttributes() {
        if (spellPowerAttributes == null) {
            List<Holder<Attribute>> resolved = new ArrayList<>();
            for (String name : SPELL_POWER_ATTRIBUTES) {
                BuiltInRegistries.ATTRIBUTE
                        .getHolder(ResourceLocation.fromNamespaceAndPath("irons_spellbooks", name))
                        .ifPresent(resolved::add);
            }
            spellPowerAttributes = List.copyOf(resolved);
        }
        return spellPowerAttributes;
    }

    public static void applyTick(Player player, SimpleracesModVariables.PlayerVariables vars) {
        AttributeInstance dmgAttr = player.getAttribute(Attributes.ATTACK_DAMAGE);
        net.simpleraces.util.AttributeCompat.setTransientModifier(dmgAttr, ORC_DAMAGE_PENALTY_UUID, SimpleRPGRacesConfiguration.ORC_DAMAGE_PENALTY.get(), AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);

        CompoundTag data = player.getPersistentData();
        long gameTime = player.level().getGameTime();
        boolean shamanRage = data.getLong("pst_orc_shaman_rage_until") >= gameTime;

        for (Holder<Attribute> attribute : spellPowerAttributes()) {
            AttributeInstance instance = player.getAttributes().getInstance(attribute);
            if (instance == null) {
                continue;
            }

            if (shamanRage) {
                net.simpleraces.util.AttributeCompat.removeModifier(instance, ORC_MAGIC_PENALTY_UUID);
            } else {
                net.simpleraces.util.AttributeCompat.setTransientModifier(instance, ORC_MAGIC_PENALTY_UUID, SimpleRPGRacesConfiguration.ORC_MAGIC_DAMAGE_PENALTY.get(), AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
            }
        }

        if (player.getHealth() < 8.0f) {
            net.simpleraces.util.AttributeCompat.setTransientModifier(dmgAttr, ORC_LOW_HEALTH_BOOST_UUID, SimpleRPGRacesConfiguration.ORC_RAGE.get(), AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
        } else {
            net.simpleraces.util.AttributeCompat.removeModifier(dmgAttr, ORC_LOW_HEALTH_BOOST_UUID);
        }

        int currentHunger = player.getFoodData().getFoodLevel();
        if (currentHunger == 20 && vars.previousFoodLevel < 20) {
            triggerRage(player);
        }

        if (vars.previousFoodLevel != currentHunger) {
            vars.previousFoodLevel = currentHunger;
            vars.syncPlayerVariables(player);
        }

        boolean hasFervorNow = player.hasEffect(ModEffects.FERVOR);
        if (!hasFervorNow && vars.fervorStacks > 0) {
            boolean skipStupor = data.getBoolean("pst_orc_skip_stupor");
            if (!skipStupor) {
                int duration = SimpleRPGRacesConfiguration.ORC_FERVOR_DEBUFF_DURATION.get();
                int displayedLevel = SimpleRPGRacesConfiguration.ORC_FERVOR_SLOWDOWN_LEVEL.get();
                if (duration > 0 && displayedLevel > 0) {
                    player.addEffect(new MobEffectInstance(
                            MobEffects.MOVEMENT_SLOWDOWN,
                            duration,
                            displayedLevel - 1,
                            false,
                            true
                    ));
                }
                data.putInt("orc_fervor_debuff_ticks", duration);
            }

            vars.fervorStacks = 0;
            vars.syncPlayerVariables(player);

            if (!skipStupor) {
                player.playSound(SimpleracesMod.ORC_EXHAUSTION.get(), 1.0F, 1.0F);
            }
            data.remove("pst_orc_skip_stupor");
        }

        int debuffTicks = data.getInt("orc_fervor_debuff_ticks");
        if (debuffTicks > 0) {
            if (hasFervorNow) {
                removeOwnedStupor(player, debuffTicks);
                data.putInt("orc_fervor_debuff_ticks", 0);
            } else {
                data.putInt("orc_fervor_debuff_ticks", debuffTicks - 1);
            }
        }
    }

    private static void triggerRage(Player player) {
        player.level().playSound(null, player.blockPosition(), SimpleracesMod.ORC_ROAR.get(), SoundSource.PLAYERS, 1.0F, 1.0F);
        player.level().playSound(null, player.blockPosition(), SimpleracesMod.ORC_RAGE.get(), SoundSource.PLAYERS, 1.0F, 1.0F);

        List<LivingEntity> enemies = player.level().getEntitiesOfClass(
                LivingEntity.class,
                player.getBoundingBox().inflate(10),
                e -> e != player && e.isAlive() && RaceTargetingHelper.canApplyNegativeRaceEffect(player, e)
        );

        CompoundTag data = player.getPersistentData();
        boolean dumbPlan = data.getLong("pst_orc_dumb_plan_until") >= player.level().getGameTime();
        int stunDuration = 60 + (dumbPlan ? 40 : 0);

        for (LivingEntity entity : enemies) {
            entity.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, stunDuration, 255, false, false));
        }

        if (dumbPlan && player.getRandom().nextFloat() < 0.20f) {
            List<Player> allies = player.level().getEntitiesOfClass(
                    Player.class,
                    player.getBoundingBox().inflate(10),
                    ally -> ally != player
                            && ally.isAlive()
                            && !RaceTargetingHelper.canApplyNegativeRaceEffect(player, ally)
            );
            for (Player ally : allies) {
                ally.getActiveEffects().stream()
                        .filter(effect -> !effect.getEffect().value().isBeneficial())
                        .map(MobEffectInstance::getEffect)
                        .toList()
                        .forEach(ally::removeEffect);
            }
        }

        player.getActiveEffects().stream()
                .filter(effect -> !effect.getEffect().value().isBeneficial())
                .map(MobEffectInstance::getEffect)
                .toList()
                .forEach(player::removeEffect);
        // Rage explicitly cleanses the visible stupor; clear its hidden
        // incoming-damage timer at the same time.
        player.getPersistentData().putInt("orc_fervor_debuff_ticks", 0);
        player.getPersistentData().putBoolean("orc_rage_strike", true);
    }

    private static void removeOwnedStupor(Player player, int remainingTicks) {
        MobEffectInstance instance = player.getEffect(MobEffects.MOVEMENT_SLOWDOWN);
        int displayedLevel = SimpleRPGRacesConfiguration.ORC_FERVOR_SLOWDOWN_LEVEL.get();
        if (instance != null
                && displayedLevel > 0
                && instance.getAmplifier() == displayedLevel - 1
                && !instance.isInfiniteDuration()
                && instance.getDuration() <= remainingTicks + 2) {
            player.removeEffect(MobEffects.MOVEMENT_SLOWDOWN);
        }
    }

}






