package net.simpleraces.compat;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.registries.DeferredHolder;
import org.jetbrains.annotations.Nullable;

import java.lang.reflect.Field;
import java.lang.reflect.Method;

/**
 * Optional reflection bridge into {@code maledictom_combat}.
 * Allows Selenite and Cyclops to deal Poise damage and detect Huge Bows without
 * requiring {@code maledictom_combat} at compile time.
 */
public final class MaledictomCombatCompat {
    private static volatile boolean resolved;
    @Nullable private static Method bowsOn;
    @Nullable private static Method bowsHuge;
    @Nullable private static AttachmentType<?> mobAttachment;
    @Nullable private static Method enemyPoiseDamage;

    private MaledictomCombatCompat() {}

    public static boolean isHugeBow(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return false;
        ensureResolved();
        if (bowsHuge == null) return false;
        try {
            if (bowsOn != null && !Boolean.TRUE.equals(bowsOn.invoke(null))) {
                return false;
            }
            return Boolean.TRUE.equals(bowsHuge.invoke(null, stack));
        } catch (ReflectiveOperationException | RuntimeException ignored) {
            return false;
        }
    }

    /**
     * Deals poise damage to a mob through Maledictom Combat if installed.
     * Returns true when the call succeeded.
     */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static boolean dealPoiseDamage(LivingEntity entity, float amount, @Nullable Player attacker) {
        if (!(entity instanceof Mob mob) || amount <= 0.0F || mob.level().isClientSide()) return false;
        ensureResolved();
        if (mobAttachment == null || enemyPoiseDamage == null) return false;
        try {
            Object mobCombat = mob.getData((AttachmentType) mobAttachment);
            if (mobCombat == null) return false;
            enemyPoiseDamage.invoke(null, mob, mobCombat, amount, attacker);
            return true;
        } catch (ReflectiveOperationException | RuntimeException ignored) {
            return false;
        }
    }

    private static void ensureResolved() {
        if (resolved) return;
        synchronized (MaledictomCombatCompat.class) {
            if (resolved) return;
            try {
                ClassLoader loader = MaledictomCombatCompat.class.getClassLoader();
                Class<?> bowsClass = Class.forName("ru.maledictom.combat.player.Bows", false, loader);
                bowsOn = bowsClass.getMethod("on");
                bowsHuge = bowsClass.getMethod("huge", ItemStack.class);
            } catch (ReflectiveOperationException | LinkageError ignored) {
                bowsOn = null;
                bowsHuge = null;
            }
            try {
                ClassLoader loader = MaledictomCombatCompat.class.getClassLoader();
                Class<?> attachmentsClass = Class.forName("ru.maledictom.combat.core.CombatAttachments", false, loader);
                Field mobField = attachmentsClass.getField("MOB");
                Object holderObj = mobField.get(null);
                if (holderObj instanceof DeferredHolder<?, ?> holder && holder.isBound()) {
                    Object value = holder.get();
                    if (value instanceof AttachmentType<?> type) {
                        mobAttachment = type;
                    }
                }
                Class<?> mobCombatClass = Class.forName("ru.maledictom.combat.enemy.MobCombat", false, loader);
                Class<?> poiseClass = Class.forName("ru.maledictom.combat.enemy.EnemyPoise", false, loader);
                enemyPoiseDamage = poiseClass.getMethod("damage", Mob.class, mobCombatClass, float.class, Player.class);
            } catch (ReflectiveOperationException | LinkageError ignored) {
                mobAttachment = null;
                enemyPoiseDamage = null;
            }
            resolved = true;
        }
    }
}
