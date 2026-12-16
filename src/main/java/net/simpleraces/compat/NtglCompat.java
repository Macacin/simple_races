package net.simpleraces.compat;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.Map;

/**
 * Optional reflection bridge into NTGL (Create Gunsmithing's firearm engine).
 * Safely degrades to no-op if NTGL is absent.
 */
public final class NtglCompat {
    private static volatile boolean resolved;
    @Nullable private static Class<?> weaponInterface;
    @Nullable private static Class<?> projectileClass;
    @Nullable private static Object aimingDataKey;
    @Nullable private static Method dataKeyGetValue;
    @Nullable private static Map<?, ?> reloadTrackerMap;
    @Nullable private static Field reloadTickField;
    @Nullable private static Field projectileDamageMultiplierField;
    @Nullable private static Method projectileGetShooter;

    private NtglCompat() {}

    public static boolean isNtglWeapon(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return false;
        ensureResolved();
        return weaponInterface != null && weaponInterface.isInstance(stack.getItem());
    }

    public static boolean isNtglProjectile(Entity entity) {
        if (entity == null) return false;
        ensureResolved();
        return projectileClass != null && projectileClass.isInstance(entity);
    }

    @Nullable
    public static Entity getProjectileShooter(Entity entity) {
        if (!isNtglProjectile(entity) || projectileGetShooter == null) return null;
        try {
            Object owner = projectileGetShooter.invoke(entity);
            return owner instanceof Entity e ? e : null;
        } catch (ReflectiveOperationException | RuntimeException ignored) {
            return null;
        }
    }

    public static boolean isAiming(LivingEntity entity) {
        if (entity == null) return false;
        ensureResolved();
        if (aimingDataKey == null || dataKeyGetValue == null) return false;
        try {
            return Boolean.TRUE.equals(dataKeyGetValue.invoke(aimingDataKey, entity));
        } catch (ReflectiveOperationException | RuntimeException ignored) {
            return false;
        }
    }

    /**
     * Accelerates an active NTGL gun reload by ticking down {@code reloadTick} safely
     * without ever skipping past 1 (so NTGL's own tick cleanly hits 0 and finishes).
     */
    public static void accelerateReload(Player player) {
        if (player == null || player.level().isClientSide()) return;
        ensureResolved();
        if (reloadTrackerMap == null || reloadTickField == null) return;
        try {
            Object tracker = reloadTrackerMap.get(player);
            if (tracker == null) return;
            int current = reloadTickField.getInt(tracker);
            if (current > 2) {
                reloadTickField.setInt(tracker, current - 1);
            }
        } catch (ReflectiveOperationException | RuntimeException ignored) {
        }
    }

    public static boolean scaleProjectileDamage(Entity projectile, float multiplier) {
        if (!isNtglProjectile(projectile) || projectileDamageMultiplierField == null) return false;
        try {
            float current = projectileDamageMultiplierField.getFloat(projectile);
            projectileDamageMultiplierField.setFloat(projectile, (current <= 0.0F ? 1.0F : current) * multiplier);
            return true;
        } catch (ReflectiveOperationException | RuntimeException ignored) {
            return false;
        }
    }

    private static void ensureResolved() {
        if (resolved) return;
        synchronized (NtglCompat.class) {
            if (resolved) return;
            ClassLoader loader = NtglCompat.class.getClassLoader();
            try {
                weaponInterface = Class.forName("com.nukateam.ntgl.common.foundation.item.interfaces.IWeapon", false, loader);
            } catch (ReflectiveOperationException | LinkageError ignored) {
                weaponInterface = null;
            }
            try {
                projectileClass = Class.forName("com.nukateam.ntgl.common.foundation.entity.ProjectileEntity", false, loader);
                projectileGetShooter = projectileClass.getMethod("getShooter");
                Field dmField = projectileClass.getDeclaredField("damageMultiplier");
                dmField.setAccessible(true);
                projectileDamageMultiplierField = dmField;
            } catch (ReflectiveOperationException | LinkageError ignored) {
                projectileClass = null;
                projectileGetShooter = null;
                projectileDamageMultiplierField = null;
            }
            try {
                Class<?> keysClass = Class.forName("com.nukateam.ntgl.common.foundation.init.ModSyncedDataKeys", false, loader);
                aimingDataKey = keysClass.getField("AIMING").get(null);
                if (aimingDataKey != null) {
                    dataKeyGetValue = aimingDataKey.getClass().getMethod("getValue", LivingEntity.class);
                }
            } catch (ReflectiveOperationException | LinkageError ignored) {
                aimingDataKey = null;
                dataKeyGetValue = null;
            }
            try {
                Class<?> trackerClass = Class.forName("com.nukateam.ntgl.common.util.trackers.ReloadTracker", false, loader);
                Field mapField = trackerClass.getDeclaredField("RELOAD_TRACKER_MAP");
                mapField.setAccessible(true);
                Object mapObj = mapField.get(null);
                if (mapObj instanceof Map<?, ?> map) {
                    reloadTrackerMap = map;
                }
                Field tickField = trackerClass.getField("reloadTick");
                tickField.setAccessible(true);
                reloadTickField = tickField;
            } catch (ReflectiveOperationException | LinkageError ignored) {
                reloadTrackerMap = null;
                reloadTickField = null;
            }
            resolved = true;
        }
    }
}
