package net.simpleraces.procedures.race;

import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.event.entity.living.LivingFallEvent;
import net.simpleraces.util.AttributeCompat;
import net.simpleraces.mechari.item.MechariInnateItemService;

import java.util.UUID;

/** Base racial traits which do not depend on the innate Mechari item. */
public final class MechariRaceMechanics {
    public static final double BASE_MAX_HEALTH = 16.0D;
    /**
     * Vanilla crouch input is reduced to roughly 30% before movement speed is
     * applied. A +200% total modifier therefore brings a grounded Catfolk to
     * about 90% of its normal walking pace without exceeding that pace.
     */
    public static final double GROUNDED_CROUCH_SPEED_BONUS = 2.0D;
    private static final float FALL_DAMAGE_MULTIPLIER = 0.80F;
    private static final UUID SNEAK_SPEED_MODIFIER_UUID =
            UUID.fromString("18ec34ea-78e7-4d30-b93b-8ec4d1ae5cc5");

    private MechariRaceMechanics() {
    }

    public static void applyTick(Player player) {
        if (player instanceof ServerPlayer serverPlayer && player.tickCount % 10 == 0) {
            MechariInnateItemService.reconcile(serverPlayer);
        }

        AttributeInstance maxHealth = player.getAttribute(Attributes.MAX_HEALTH);
        if (maxHealth != null && Math.abs(maxHealth.getBaseValue() - BASE_MAX_HEALTH) > 0.001D) {
            maxHealth.setBaseValue(BASE_MAX_HEALTH);
            player.setHealth(Math.min(player.getHealth(), (float) maxHealth.getValue()));
        }

        AttributeInstance movementSpeed = player.getAttribute(Attributes.MOVEMENT_SPEED);
        if (canUseCrouchAcceleration(player)) {
            AttributeCompat.addTransientModifier(movementSpeed, SNEAK_SPEED_MODIFIER_UUID,
                    GROUNDED_CROUCH_SPEED_BONUS, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
        } else {
            AttributeCompat.removeModifier(movementSpeed, SNEAK_SPEED_MODIFIER_UUID);
        }
    }

    private static boolean canUseCrouchAcceleration(Player player) {
        return player.isCrouching()
                && player.onGround()
                && !player.isSpectator()
                && !player.getAbilities().flying
                && !player.isFallFlying()
                && !player.isInWaterOrBubble()
                && !player.isPassenger();
    }

    public static void onFall(LivingFallEvent event) {
        event.setDamageMultiplier(event.getDamageMultiplier() * FALL_DAMAGE_MULTIPLIER);
    }
}
