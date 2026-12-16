package net.simpleraces.procedures.race;

import net.minecraft.core.Holder;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;

/**
 * Passive race effects are topped up shortly before they run out instead of every tick:
 * each addEffect fires MobEffectEvent.Applicable for every listener and syncs the effect
 * to the client.
 */
public final class RaceEffects {
    // Night vision flickers once 200 ticks or less are left, so it is kept above that window
    // and removed explicitly when the race condition no longer holds.
    private static final int NIGHT_VISION_DURATION = 260;
    private static final int NIGHT_VISION_REFRESH_BELOW = 220;

    private RaceEffects() {
    }

    /** Keeps a hidden effect of at least {@code amplifier} active, re-applying it in its last quarter. */
    public static void refresh(LivingEntity living, Holder<MobEffect> effect, int duration, int amplifier) {
        refresh(living, effect, duration, amplifier, Math.max(2, duration / 4));
    }

    /**
     * Like {@link #refresh}, but remembers under {@code ownerTag} that the race applied the effect,
     * so {@link #clearOwned} can end it as soon as its condition does. Used where the duration had
     * to be raised above the original one to avoid re-applying it every tick.
     */
    public static void refreshOwned(
            LivingEntity living,
            Holder<MobEffect> effect,
            int duration,
            int amplifier,
            String ownerTag) {
        refresh(living, effect, duration, amplifier);
        markOwned(living, ownerTag);
    }

    /** Removes the hidden, icon-less instance applied under {@code ownerTag}; potions and beacons stay. */
    public static void clearOwned(LivingEntity living, Holder<MobEffect> effect, String ownerTag, int maxDuration) {
        CompoundTag data = living.getPersistentData();
        if (!data.getBoolean(ownerTag)) {
            return;
        }
        data.remove(ownerTag);

        MobEffectInstance current = living.getEffect(effect);
        if (current != null
                && !current.isAmbient()
                && !current.isVisible()
                && !current.showIcon()
                && current.endsWithin(maxDuration)) {
            living.removeEffect(effect);
        }
    }

    public static void refreshNightVision(LivingEntity living, String ownerTag) {
        refresh(living, MobEffects.NIGHT_VISION, NIGHT_VISION_DURATION, 0, NIGHT_VISION_REFRESH_BELOW);
        markOwned(living, ownerTag);
    }

    public static void clearNightVision(LivingEntity living, String ownerTag) {
        clearOwned(living, MobEffects.NIGHT_VISION, ownerTag, NIGHT_VISION_DURATION);
    }

    private static void refresh(
            LivingEntity living,
            Holder<MobEffect> effect,
            int duration,
            int amplifier,
            int refreshBelow) {
        MobEffectInstance current = living.getEffect(effect);
        if (current != null && current.getAmplifier() >= amplifier && !current.endsWithin(refreshBelow)) {
            return;
        }
        living.addEffect(new MobEffectInstance(effect, duration, amplifier, false, false, false));
    }

    private static void markOwned(LivingEntity living, String ownerTag) {
        CompoundTag data = living.getPersistentData();
        if (!data.getBoolean(ownerTag)) {
            data.putBoolean(ownerTag, true);
        }
    }
}
