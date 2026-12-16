package net.simpleraces.mixin;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.simpleraces.network.SimpleracesModVariables;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyConstant;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import net.simpleraces.configuration.SimpleRPGRacesConfiguration;
import net.simpleraces.util.MobEffectDurationHelper;

import java.util.OptionalInt;

@Mixin(Player.class)
public abstract class PlayerMixin extends LivingEntity {

    public PlayerMixin(EntityType<? extends LivingEntity> entityType, Level level) {
        super(entityType, level);
    }

    @Override
    public boolean onClimbable() {
        var vars = SimpleracesModVariables.getPlayerVariables((Player) (Object) this);
        if (this.horizontalCollision && this.isAlive() && vars.aracha) {
            return true;
        }
        return super.onClimbable();
    }

    @Override
    public boolean addEffect(MobEffectInstance oldInstance, @Nullable Entity entity) {
        Player target = (Player) (Object) this;
        if (target.getPersistentData().getBoolean("simpleraces_serpentin_splash_boosting")) {
            return super.addEffect(oldInstance, entity);
        }
        if (SimpleracesModVariables.getPlayerVariables(target).serpentin && !oldInstance.getEffect().value().isBeneficial()) {
            MobEffectInstance instance = new MobEffectInstance(oldInstance);
            MobEffectDurationHelper.halveDurations(instance);
            boolean applied = super.addEffect(instance, entity);
            if (applied) {
                var effectKey = BuiltInRegistries.MOB_EFFECT.getKey(oldInstance.getEffect().value());
                if (effectKey != null) {
                    target.getPersistentData().putBoolean("serpentin_shortened_" + effectKey, true);
                }
            }
            return applied;
        }
        if (SimpleracesModVariables.getPlayerVariables(target).cyclops
                && (oldInstance.is(MobEffects.BLINDNESS) || oldInstance.is(MobEffects.DARKNESS))) {
            double mult = SimpleRPGRacesConfiguration.CYCLOPS_BLINDNESS_MULTIPLIER.get();
            if (target.getPersistentData().getBoolean("pst_cyclops_unblinking_eye")) {
                mult *= (2.0D / 3.0D);
            }
            if (Math.abs(mult - 1.0D) > 0.01D) {
                MobEffectInstance instance = new MobEffectInstance(oldInstance);
                MobEffectDurationHelper.scaleDurations(instance, mult);
                return super.addEffect(instance, entity);
            }
            return super.addEffect(oldInstance, entity);
        }
        return super.addEffect(oldInstance, entity);
    }

    @ModifyVariable(
            method = {"causeFoodExhaustion(F)V", "m_36399_(F)V"},
            at = @org.spongepowered.asm.mixin.injection.At("HEAD"),
            argsOnly = true,
            ordinal = 0,
            remap = false
    )
    private float simpleraces$scaleOrcExhaustion(float amount) {
        Player player = (Player) (Object) this;
        return SimpleracesModVariables.getPlayerVariables(player).orc
                ? amount * SimpleRPGRacesConfiguration.ORC_EXHAUSTION_MULTIPLIER.get().floatValue()
                : amount;
    }

    @ModifyConstant(
            method = {"jumpFromGround()V", "m_6135_()V"},
            constant = @Constant(floatValue = 0.2F),
            require = 1,
            remap = false
    )
    private float simpleraces$skipHumanSprintJumpExhaustion(float exhaustion) {
        Player player = (Player) (Object) this;
        boolean humanSprint = SimpleracesModVariables.getPlayerVariables(player).human && player.isSprinting();
        return humanSprint ? 0.0F : exhaustion;
    }
}




