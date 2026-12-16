package net.simpleraces.compat;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.simpleraces.configuration.SimpleRPGRacesConfiguration;
import net.simpleraces.effect.ModEffects;
import net.simpleraces.network.SimpleracesModVariables;

import java.util.Collections;
import java.util.Map;
import java.util.WeakHashMap;

/** Native 1.21.1 {@link Attributes#SCALE} bridge replacing external Pehkui dependency. */
public final class PehkuiCompat {
    public static final ResourceLocation RACE_SCALE_ID =
            ResourceLocation.fromNamespaceAndPath("simpleraces", "race_scale");
    private static final String LEGACY_LAST_HEIGHT = "simpleraces.pehkuiHeight";
    private static final String LEGACY_LAST_WIDTH = "simpleraces.pehkuiWidth";
    private static final float MIN_SCALE = 0.25F;
    private static final float MAX_SCALE = 4.0F;
    private static final double EPSILON = 1.0E-4D;

    private static final Map<Entity, Long> LAST_SERVER_PAIR =
            Collections.synchronizedMap(new WeakHashMap<>());
    private static final Map<Entity, Float> CLIENT_ASPECT_RATIOS =
            Collections.synchronizedMap(new WeakHashMap<>());

    private PehkuiCompat() {
    }

    public static void setScales(Entity entity, float height, float width) {
        if (!(entity instanceof LivingEntity living)) {
            return;
        }
        float safeHeight = clampScale(height);
        float safeWidth = clampScale(width);

        if (entity.level().isClientSide()) {
            float ratio = horizontalAspectRatio(safeHeight, safeWidth);
            if (Math.abs(ratio - 1.0F) <= 1.0E-3F) {
                CLIENT_ASPECT_RATIOS.remove(entity);
            } else {
                CLIENT_ASPECT_RATIOS.put(entity, ratio);
            }
            return;
        }

        // Clean legacy Pehkui cache tags once without touching NBT on subsequent ticks.
        if (entity.getPersistentData().contains(LEGACY_LAST_HEIGHT)) {
            entity.getPersistentData().remove(LEGACY_LAST_HEIGHT);
        }
        if (entity.getPersistentData().contains(LEGACY_LAST_WIDTH)) {
            entity.getPersistentData().remove(LEGACY_LAST_WIDTH);
        }

        long packed = packScales(safeHeight, safeWidth);
        Long prev = LAST_SERVER_PAIR.get(entity);
        if (prev != null && prev == packed) {
            // Also verify modifier still exists when height != 1.0 (e.g. death/respawn sync edge cases).
            AttributeInstance scaleAttr = living.getAttribute(Attributes.SCALE);
            if (scaleAttr != null) {
                double expected = computeScaleDelta(safeHeight);
                AttributeModifier mod = scaleAttr.getModifier(RACE_SCALE_ID);
                if (Math.abs(expected) < EPSILON ? mod == null : (mod != null && Math.abs(mod.amount() - expected) < EPSILON)) {
                    return;
                }
            }
        }

        AttributeInstance scaleAttr = living.getAttribute(Attributes.SCALE);
        if (scaleAttr != null) {
            double delta = computeScaleDelta(safeHeight);
            AttributeModifier current = scaleAttr.getModifier(RACE_SCALE_ID);
            if (Math.abs(delta) < EPSILON) {
                if (current != null) {
                    scaleAttr.removeModifier(RACE_SCALE_ID);
                }
            } else if (current == null || Math.abs(current.amount() - delta) >= EPSILON) {
                if (current != null) {
                    scaleAttr.removeModifier(RACE_SCALE_ID);
                }
                scaleAttr.addTransientModifier(new AttributeModifier(
                        RACE_SCALE_ID, delta, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
            }
        }
        LAST_SERVER_PAIR.put(entity, packed);
    }

    public static float clientAspectRatio(Entity entity) {
        if (entity == null) {
            return 1.0F;
        }
        Float cached = CLIENT_ASPECT_RATIOS.get(entity);
        if (cached != null) {
            return cached;
        }
        if (entity instanceof LivingEntity living) {
            SimpleracesModVariables.PlayerVariables vars = SimpleracesModVariables.getPlayerVariables(entity);
            if (vars.orc && SimpleRPGRacesConfiguration.ORC_RESIZE.get()) {
                return horizontalAspectRatio(1.2F, 1.1F);
            }
            if (vars.elf && SimpleRPGRacesConfiguration.ELF_RESIZE.get()) {
                return horizontalAspectRatio(1.0F, 0.9F);
            }
            if (vars.cyclops && SimpleRPGRacesConfiguration.CYCLOPS_RESIZE.get()) {
                return horizontalAspectRatio(1.10F, 1.12F);
            }
            if (vars.werewolf && living.hasEffect(ModEffects.BEAST_FORM)) {
                return horizontalAspectRatio(1.25F, 1.2F);
            }
        }
        return 1.0F;
    }

    public static void clearClientCache() {
        CLIENT_ASPECT_RATIOS.clear();
    }

    public static float clampScale(float value) {
        if (!Float.isFinite(value) || value <= 0.0F) {
            return 1.0F;
        }
        return Math.max(MIN_SCALE, Math.min(MAX_SCALE, value));
    }

    public static double computeScaleDelta(float height) {
        float safe = clampScale(height);
        return (double) safe - 1.0D;
    }

    public static float horizontalAspectRatio(float height, float width) {
        float h = clampScale(height);
        float w = clampScale(width);
        if (Math.abs(w - h) <= 1.0E-3F) {
            return 1.0F;
        }
        return w / h;
    }

    private static long packScales(float height, float width) {
        return ((long) Float.floatToRawIntBits(height) << 32) | (Float.floatToRawIntBits(width) & 0xFFFFFFFFL);
    }
}
