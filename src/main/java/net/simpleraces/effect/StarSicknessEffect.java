package net.simpleraces.effect;

import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.simpleraces.util.AttributeCompat;

import java.util.UUID;

/**
 * Star Sickness (1–8 stacks): inflicted by Selenite's star-empowered spells.
 * Each stack clouds the victim's focus (-3% speed & damage, 3% chance per stack
 * to forget an attack mid-swing); at 8 stacks it erupts into Star Lunacy.
 */
public final class StarSicknessEffect extends MobEffect {
    private static final UUID SPEED_MODIFIER_UUID = UUID.fromString("92f7b1a4-3c66-4e11-94c8-20a94c008001");

    public StarSicknessEffect() {
        super(MobEffectCategory.HARMFUL, 0x8BB8FF);
        addAttributeModifier(
                Attributes.MOVEMENT_SPEED,
                AttributeCompat.id(SPEED_MODIFIER_UUID),
                -0.03D,
                AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL
        );
    }

    @Override
    public boolean shouldApplyEffectTickThisTick(int duration, int amplifier) {
        return false;
    }
}
