package net.simpleraces.util;

import net.minecraft.world.effect.MobEffectInstance;

import javax.annotation.Nullable;
import java.lang.reflect.Field;
import java.util.logging.Logger;

/** Utilities for editing an effect and its hidden-effect chain consistently. */
public final class MobEffectDurationHelper {
    private static final Logger LOGGER = Logger.getLogger("simpleraces");
    private static final Field DURATION_FIELD = findField(
            int.class, "duration", "f_19503_");
    private static final Field HIDDEN_EFFECT_FIELD = findField(
            MobEffectInstance.class, "hiddenEffect", "f_19510_");
    private static boolean warnedUnavailable;

    private MobEffectDurationHelper() {
    }

    public static void halveDurations(MobEffectInstance instance) {
        scaleDurations(instance, 0.5D);
    }

    public static void scaleDurations(MobEffectInstance instance, double multiplier) {
        if (instance == null || multiplier <= 0.0D) {
            return;
        }

        if (!instance.isInfiniteDuration() && instance.getDuration() > 0) {
            setDuration(instance, Math.max(1, (int) Math.round(instance.getDuration() * multiplier)));
        }

        MobEffectInstance hidden = getHiddenEffect(instance);
        if (hidden != null) scaleDurations(hidden, multiplier);
    }

    private static void setDuration(MobEffectInstance instance, int duration) {
        if (DURATION_FIELD == null) {
            warnUnavailable();
            return;
        }
        try {
            DURATION_FIELD.setInt(instance, duration);
        } catch (IllegalAccessException | RuntimeException exception) {
            warnUnavailable(exception);
        }
    }

    @Nullable
    private static MobEffectInstance getHiddenEffect(MobEffectInstance instance) {
        if (HIDDEN_EFFECT_FIELD == null) {
            warnUnavailable();
            return null;
        }
        try {
            Object value = HIDDEN_EFFECT_FIELD.get(instance);
            return value instanceof MobEffectInstance hidden ? hidden : null;
        } catch (IllegalAccessException | RuntimeException exception) {
            warnUnavailable(exception);
            return null;
        }
    }

    @Nullable
    private static Field findField(Class<?> expectedType, String... names) {
        for (String name : names) {
            try {
                Field field = MobEffectInstance.class.getDeclaredField(name);
                if (expectedType.isAssignableFrom(field.getType())
                        || (expectedType == int.class && field.getType() == int.class)) {
                    if (field.trySetAccessible()) {
                        return field;
                    }
                }
            } catch (NoSuchFieldException | SecurityException ignored) {
                // Try the next mapping alias.
            }
        }
        return null;
    }

    private static void warnUnavailable() {
        warnUnavailable(null);
    }

    private static void warnUnavailable(@Nullable Throwable cause) {
        if (warnedUnavailable) {
            return;
        }
        warnedUnavailable = true;
        if (cause == null) {
            LOGGER.warning("Unable to shorten hidden MobEffectInstance durations; using original duration");
        } else {
            LOGGER.warning("Unable to shorten hidden MobEffectInstance durations: " + cause.getMessage());
        }
    }
}
