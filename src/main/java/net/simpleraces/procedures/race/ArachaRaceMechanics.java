package net.simpleraces.procedures.race;

import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.simpleraces.configuration.SimpleRPGRacesConfiguration;
import net.simpleraces.network.SimpleracesModVariables;

import java.util.UUID;

public final class ArachaRaceMechanics {
    private static final UUID ARACHA_ATTACK_SPEED_BOOST_UUID = UUID.fromString("76557286-c292-421d-8c2e-f7b7bc77abd9");
    private static final String OWN_WATER_SLOWDOWN = "simpleraces_aracha_water_slowdown";
    // The configured slowdown defaults to 2 ticks, which would still mean re-applying it every
    // tick; shorter values are raised to this and the effect is removed when the swim ends.
    private static final int MIN_WATER_SLOWDOWN_DURATION = 10;

    private ArachaRaceMechanics() {
    }

    public static void applyTick(Player player) {
        int configuredDuration = SimpleRPGRacesConfiguration.ARACHA_WATER_SLOWDOWN_DURATION.get();
        int slowdownDuration = Math.max(configuredDuration, MIN_WATER_SLOWDOWN_DURATION);
        if (player.isInWater()) {
            RaceEffects.refreshOwned(
                    player,
                    MobEffects.MOVEMENT_SLOWDOWN,
                    slowdownDuration,
                    SimpleRPGRacesConfiguration.ARACHA_WATER_SLOWDOWN_AMPLIFIER.get(),
                    OWN_WATER_SLOWDOWN);
        } else if (slowdownDuration > configuredDuration) {
            RaceEffects.clearOwned(player, MobEffects.MOVEMENT_SLOWDOWN, OWN_WATER_SLOWDOWN, slowdownDuration);
        }

        AttributeInstance attackSpeedAttr = player.getAttribute(Attributes.ATTACK_SPEED);
        net.simpleraces.util.AttributeCompat.setTransientModifier(attackSpeedAttr, ARACHA_ATTACK_SPEED_BOOST_UUID, SimpleRPGRacesConfiguration.ARACHA_ATTACK_SPEED_BONUS.get(), AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
    }

    public static void onArmorWeightCalculation(Object event) {
        try {
            Class<?> eventClass = event.getClass();
            Object playerObj = eventClass.getMethod("getPlayer").invoke(event);
            if (!(playerObj instanceof Player player) || !SimpleracesModVariables.getPlayerVariables(player).aracha) {
                return;
            }

            int currentWeight = (int) eventClass.getMethod("getWeight").invoke(event);
            int modifiedWeight = Math.max(0, (int) Math.round(currentWeight * SimpleRPGRacesConfiguration.ARACHA_WEIGHT_MULTIPLIER.get()));
            eventClass.getMethod("setWeight", int.class).invoke(event, modifiedWeight);
        } catch (ReflectiveOperationException ignored) {
        }
    }
}





