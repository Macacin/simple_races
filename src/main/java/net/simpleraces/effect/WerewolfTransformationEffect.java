package net.simpleraces.effect;

import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.simpleraces.entity.WerewolfState;

public class WerewolfTransformationEffect extends MobEffect {
    public WerewolfTransformationEffect() {
        super(MobEffectCategory.HARMFUL, 0x555555);
    }

    @Override
    public void onEffectStarted(LivingEntity entity, int amplifier) {
        if (entity instanceof Player player && !player.level().isClientSide) {
            WerewolfState.transformToBeast(player);
        }
    }

    @Override
    public boolean shouldApplyEffectTickThisTick(int duration, int amplifier) {
        return false;
    }
}



