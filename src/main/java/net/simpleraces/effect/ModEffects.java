package net.simpleraces.effect;

import net.minecraft.core.registries.Registries;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.simpleraces.SimpleracesMod;
import net.simpleraces.util.AttributeCompat;

import java.util.UUID;

public class ModEffects {
    public static final DeferredRegister<MobEffect> MOB_EFFECTS = DeferredRegister.create(Registries.MOB_EFFECT, SimpleracesMod.MODID);

    public static final DeferredHolder<MobEffect, MobEffect> BLEEDING = MOB_EFFECTS.register("bleeding", BleedingMobEffect::new);
    public static final DeferredHolder<MobEffect, MobEffect> WEREWOLF_TRANSFORMATION = MOB_EFFECTS.register("werwolf_transformation", WerewolfTransformationEffect::new);
    public static final DeferredHolder<MobEffect, MobEffect> DEATH_MARK = MOB_EFFECTS.register("death_mark", DeathMarkEffect::new);
    public static final DeferredHolder<MobEffect, MobEffect> QUARRY_MARK = MOB_EFFECTS.register("quarry_mark", QuarryMarkEffect::new);
    public static final DeferredHolder<MobEffect, MobEffect> STAR_SICKNESS = MOB_EFFECTS.register("star_sickness", StarSicknessEffect::new);
    public static final DeferredHolder<MobEffect, MobEffect> STAR_LUNACY = MOB_EFFECTS.register("star_lunacy", StarLunacyEffect::new);

    // Visible race-state effects. The actual bonuses remain in the race mechanics;
    // these effects provide one consolidated inventory entry for each state.
    public static final DeferredHolder<MobEffect, MobEffect> BEAST_FORM = marker("beast_form", 0xD8E2C0);
    public static final DeferredHolder<MobEffect, MobEffect> FOREST_BLESSING = marker("forest_blessing", 0x4F8F2F);
    public static final DeferredHolder<MobEffect, MobEffect> UNDERWATER_GRACE = marker("underwater_grace", 0x45CFE8);
    public static final DeferredHolder<MobEffect, MobEffect> UNDERGROUND = marker("underground", 0x77706A);
    public static final DeferredHolder<MobEffect, MobEffect> OVERHEAT = marker("overheat", 0xFF5A16);
    public static final DeferredHolder<MobEffect, MobEffect> FAIRY_FLIGHT = marker("fairy_flight", 0x55D8EA);
    public static final DeferredHolder<MobEffect, MobEffect> DEEP_SLEEP = marker("deep_sleep", 0xAA8BE8);
    public static final DeferredHolder<MobEffect, MobEffect> SOUL_POWER = marker("soul_power", 0xFFB000);
    public static final DeferredHolder<MobEffect, MobEffect> STAR_RESONANCE = marker("star_resonance", 0xF5D06B);
    public static final DeferredHolder<MobEffect, MobEffect> CYCLOPS_FOCUS = marker("cyclops_focus", 0xF0A030);
    public static final DeferredHolder<MobEffect, MobEffect> MISSING_SOULS = MOB_EFFECTS.register("missing_souls",
            () -> new MobEffect(MobEffectCategory.HARMFUL, 0x8B1010) {
                @Override
                public boolean shouldApplyEffectTickThisTick(int duration, int amplifier) {
                    return false;
                }
            });

    public static final DeferredHolder<MobEffect, MobEffect> FERVOR = MOB_EFFECTS.register("fervor", () ->
            new MobEffect(MobEffectCategory.BENEFICIAL, 0xFF0000) {
        @Override
        public boolean shouldApplyEffectTickThisTick(int duration, int amplifier) {
            return false;
        }
    }.addAttributeModifier(Attributes.ATTACK_SPEED,
            AttributeCompat.id(UUID.fromString("1f6c1b94-2d7d-42f8-bbdc-a4a58cebede3")),
            0.1D, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));

    public static void register(IEventBus bus) {
        MOB_EFFECTS.register(bus);
    }

    private static DeferredHolder<MobEffect, MobEffect> marker(String name, int color) {
        return MOB_EFFECTS.register(name, () -> new MobEffect(MobEffectCategory.BENEFICIAL, color) {
            @Override
            public boolean shouldApplyEffectTickThisTick(int duration, int amplifier) {
                return false;
            }
        });
    }
}



