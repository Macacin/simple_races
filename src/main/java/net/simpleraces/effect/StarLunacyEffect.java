package net.simpleraces.effect;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.NeutralMob;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;

/**
 * Star Lunacy (triggered at 8 stacks of Star Sickness).
 * Amplifier 0 (normal mobs): 3-second skyward trance where the mob forgets its target,
 * stops moving, cranes up toward the stars, and visibly warps/twists until woken up by
 * a bonus-damage hit.
 * Amplifier 1 (bosses): brief visual distortion only so boss AI is never soft-locked.
 */
public final class StarLunacyEffect extends MobEffect {
    public StarLunacyEffect() {
        super(MobEffectCategory.HARMFUL, 0xF5D06B);
    }

    @Override
    public boolean shouldApplyEffectTickThisTick(int duration, int amplifier) {
        return true;
    }

    @Override
    public boolean applyEffectTick(LivingEntity entity, int amplifier) {
        if (entity.level().isClientSide()) return true;

        // Ambient golden stardust around the warped victim's head
        if (entity.tickCount % 3 == 0 && entity.level() instanceof ServerLevel sl) {
            sl.sendParticles(ParticleTypes.END_ROD,
                    entity.getX(), entity.getEyeY() + 0.25D, entity.getZ(),
                    2, 0.35D, 0.2D, 0.35D, 0.015D);
        }

        // Amplifier 0: full sky-gaze trance for normal mobs
        if (amplifier == 0 && entity instanceof Mob mob) {
            if (mob.getTarget() != null) mob.setTarget(null);
            if (mob instanceof NeutralMob neutral && neutral.getPersistentAngerTarget() != null) {
                neutral.stopBeingAngry();
            }
            mob.getBrain().eraseMemory(MemoryModuleType.ATTACK_TARGET);
            mob.getBrain().eraseMemory(MemoryModuleType.ANGRY_AT);
            mob.getNavigation().stop();
            // Force head pitch skyward so even vanilla head-tracking tilts toward the stars
            mob.setXRot(-78.0F);
            mob.xRotO = -78.0F;
        }
        return true;
    }
}
