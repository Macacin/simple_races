package net.simpleraces.procedures.race;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.player.Player;
import net.minecraft.core.registries.BuiltInRegistries;

import java.util.ArrayList;

public final class SerpentinRaceMechanics {
    private SerpentinRaceMechanics() {
    }

    public static void applyTick(Player player) {
        CompoundTag persistentData = player.getPersistentData();
        for (MobEffectInstance inst : new ArrayList<>(player.getActiveEffects())) {
            String effectKey = "serpentin_shortened_" + BuiltInRegistries.MOB_EFFECT.getKey(inst.getEffect().value());
            if (!inst.getEffect().value().isBeneficial()
                    && !inst.is(MobEffects.POISON)
                    && !inst.is(MobEffects.WITHER)) {
                if (!persistentData.getBoolean(effectKey)) {
                    // This is a migration path for effects which were already
                    // active when the player became a Serpentin or loaded an
                    // older save. Re-add the original duration: PlayerMixin is
                    // the single place which halves it and writes the marker.
                    if (inst.isInfiniteDuration()) {
                        persistentData.putBoolean(effectKey, true);
                    } else if (inst.getDuration() > 0) {
                        persistentData.putBoolean("simpleraces_serpentin_migrating_effect", true);
                        try {
                            player.removeEffect(inst.getEffect());
                            player.addEffect(new MobEffectInstance(inst));
                        } finally {
                            persistentData.remove("simpleraces_serpentin_migrating_effect");
                        }
                    }
                }
            } else {
                persistentData.remove(effectKey);
            }
        }
    }
}





