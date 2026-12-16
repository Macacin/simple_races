package net.simpleraces.client;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.GatherEffectScreenTooltipsEvent;
import net.simpleraces.SimpleracesMod;
import net.simpleraces.configuration.SimpleRPGRacesConfiguration;
import net.simpleraces.effect.ModEffects;

@EventBusSubscriber(modid = SimpleracesMod.MODID, value = Dist.CLIENT)
public final class RaceEffectTooltipHandler {
    private RaceEffectTooltipHandler() {
    }

    @SubscribeEvent
    public static void onEffectTooltip(GatherEffectScreenTooltipsEvent event) {
        MobEffectInstance instance = event.getEffectInstance();
        MobEffect effect = instance.getEffect().value();
        String key = effectKey(effect);
        if (key == null) {
            return;
        }

        if (effect == ModEffects.SOUL_POWER.get()) {
            int souls = instance.getAmplifier() + 1;
            event.getTooltip().add(Component.empty());
            event.getTooltip().add(Component.translatable("effect.simpleraces.soul_power.summary",
                    percent(souls * 6.66), percent(souls * 6.66), percent(souls * 3.66), percent(souls * 3.666))
                    .withStyle(ChatFormatting.GOLD));
            return;
        }
        if (effect == ModEffects.MISSING_SOULS.get()) {
            int missing = instance.getAmplifier() + 1;
            event.getTooltip().add(Component.empty());
            event.getTooltip().add(Component.translatable("effect.simpleraces.missing_souls.summary",
                    percent(missing * 3.33)).withStyle(ChatFormatting.RED));
            return;
        }

        if (effect == ModEffects.STAR_SICKNESS.get()) {
            int stacks = Math.min(8, instance.getAmplifier() + 1);
            event.getTooltip().add(Component.empty());
            event.getTooltip().add(Component.translatable("effect.simpleraces.star_sickness.summary",
                    stacks, stacks * 3, stacks * 3, stacks * 3).withStyle(ChatFormatting.AQUA));
            return;
        }

        event.getTooltip().add(Component.empty());
        int lineCount = switch (key) {
            case "deep_sleep", "underground", "star_lunacy", "star_resonance", "cyclops_focus" -> 2;
            default -> 3;
        };
        for (int line = 1; line <= lineCount; line++) {
            addLine(event, key, line);
        }
        if (effect == ModEffects.UNDERGROUND.get() && instance.getAmplifier() > 0) {
            addLine(event, key, 4);
            if (SimpleRPGRacesConfiguration.DWARF_SUBZERO_EFFECTS.get()) {
                addLine(event, key, 5);
            }
        }
    }

    private static String effectKey(MobEffect effect) {
        if (effect == ModEffects.BEAST_FORM.get()) return "beast_form";
        if (effect == ModEffects.FOREST_BLESSING.get()) return "forest_blessing";
        if (effect == ModEffects.UNDERWATER_GRACE.get()) return "underwater_grace";
        if (effect == ModEffects.UNDERGROUND.get()) return "underground";
        if (effect == ModEffects.OVERHEAT.get()) return "overheat";
        if (effect == ModEffects.FAIRY_FLIGHT.get()) return "fairy_flight";
        if (effect == ModEffects.DEEP_SLEEP.get()) return "deep_sleep";
        if (effect == ModEffects.SOUL_POWER.get()) return "soul_power";
        if (effect == ModEffects.MISSING_SOULS.get()) return "missing_souls";
        if (effect == ModEffects.STAR_SICKNESS.get()) return "star_sickness";
        if (effect == ModEffects.STAR_LUNACY.get()) return "star_lunacy";
        if (effect == ModEffects.STAR_RESONANCE.get()) return "star_resonance";
        if (effect == ModEffects.CYCLOPS_FOCUS.get()) return "cyclops_focus";
        return null;
    }

    private static String percent(double value) {
        return String.format(java.util.Locale.ROOT, "%.3f", value)
                .replaceAll("0+$", "").replaceAll("\\.$", "") + "%";
    }

    private static void addLine(GatherEffectScreenTooltipsEvent event, String effect, int line) {
        event.getTooltip().add(Component.translatable("effect.simpleraces." + effect + ".description." + line)
                .withStyle(ChatFormatting.GRAY));
    }
}
