package net.simpleraces.entity.mechari;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.control.FlyingMoveControl;
import net.minecraft.world.entity.ai.navigation.FlyingPathNavigation;
import net.minecraft.world.entity.ai.navigation.PathNavigation;
import net.minecraft.world.entity.animal.FlyingAnimal;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.entity.projectile.Arrow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.simpleraces.mechari.MechariModule;
import net.simpleraces.network.SimpleracesModVariables;

import javax.annotation.Nullable;
import java.util.Comparator;
import java.util.Locale;
import java.util.UUID;

/** A tiny owner-bound ornithopter that patrols, shoots, and performs one dive. */
public class SwiftOrnithopterEntity extends AbstractMechariConstructEntity implements FlyingAnimal {
    private static final EntityDataAccessor<Boolean> DATA_DIVING =
            SynchedEntityData.defineId(SwiftOrnithopterEntity.class, EntityDataSerializers.BOOLEAN);

    @Nullable
    private LivingEntity patrolTarget;
    @Nullable
    private UUID diveTargetUuid;
    private int shotCooldown = 20;
    private int diveTicks;

    public SwiftOrnithopterEntity(EntityType<? extends SwiftOrnithopterEntity> type, Level level) {
        super(type, level);
        moveControl = new FlyingMoveControl(this, 12, true);
        setNoGravity(true);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(DATA_DIVING, false);
    }

    @Override
    protected PathNavigation createNavigation(Level level) {
        FlyingPathNavigation navigation = new FlyingPathNavigation(this, level);
        navigation.setCanFloat(true);
        return navigation;
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Mob.createMobAttributes()
                .add(Attributes.MAX_HEALTH, 6.0D)
                .add(Attributes.MOVEMENT_SPEED, 0.28D)
                .add(Attributes.FLYING_SPEED, 0.72D)
                .add(Attributes.FOLLOW_RANGE, 24.0D)
                .add(Attributes.ARMOR, 1.0D);
    }

    @Override
    public boolean isFlying() {
        return !onGround();
    }

    @Override
    public boolean causeFallDamage(float fallDistance, float multiplier, net.minecraft.world.damagesource.DamageSource source) {
        return false;
    }

    @Override
    public void tick() {
        super.tick();
        setNoGravity(true);
        if (level().isClientSide || isRemoved()) {
            return;
        }

        Player owner = getOwningPlayer();
        if (owner == null) {
            return;
        }

        if (isRecalling()) {
            flyToward(owner.getX(), owner.getEyeY() + 0.25D, owner.getZ(), 1.55D);
            if (distanceToSqr(owner) <= 3.0D) {
                discard();
            }
            return;
        }

        if (distanceToSqr(owner) > 24.0D * 24.0D) {
            recall();
            return;
        }

        if (tickCount % 10 == 0
                && distanceToSqr(owner) <= 6.0D * 6.0D
                && hasModule(owner, MechariModule.GUARDIAN_GYRO)) {
            owner.addEffect(new MobEffectInstance(
                    MobEffects.DAMAGE_RESISTANCE, 25, 0, false, false, true), this);
        }

        if (isDiveMode()) {
            tickDive(owner);
            return;
        }

        if (tickCount % 10 == 0 || !isValidTarget(owner, patrolTarget)) {
            patrolTarget = selectTarget(owner);
        }

        orbitOwner(owner);
        if (patrolTarget != null) {
            getLookControl().setLookAt(patrolTarget, 35.0F, 35.0F);
            if (--shotCooldown <= 0 && hasLineOfSight(patrolTarget)) {
                shootAt(owner, patrolTarget);
                shotCooldown = hasModule(owner, MechariModule.HUNTER_OPTICS) ? 26 : 40;
            }
        } else {
            shotCooldown = Math.min(shotCooldown, 20);
        }
    }

    public boolean isDiveMode() {
        return entityData.get(DATA_DIVING);
    }

    @Override
    public void command(Player commander, int tier, String module) {
        if (level().isClientSide || !isOwnedBy(commander)) {
            return;
        }
        boolean firstCalibration = tickCount == 0;
        setConstructTier(tier);
        var maxHealth = getAttribute(Attributes.MAX_HEALTH);
        if (maxHealth != null) {
            maxHealth.setBaseValue(tier >= 4 ? 10.0D : 6.0D);
            if (firstCalibration) {
                setHealth((float) maxHealth.getValue());
            }
        }
        String normalized = module == null ? "" : module.toLowerCase(Locale.ROOT);
        switch (normalized) {
            case "dive", "strike", "interceptor" -> beginDive(commander);
            case "recall", "return" -> recall();
            default -> entityData.set(DATA_DIVING, false); // patrol mode
        }
    }

    @Override
    public void recall() {
        super.recall();
        if (!level().isClientSide) {
            entityData.set(DATA_DIVING, false);
            diveTargetUuid = null;
        }
    }

    private void beginDive(Player owner) {
        LivingEntity target = selectTarget(owner);
        patrolTarget = target;
        diveTargetUuid = target == null ? null : target.getUUID();
        diveTicks = 0;
        entityData.set(DATA_DIVING, true);
    }

    private void tickDive(Player owner) {
        diveTicks++;
        LivingEntity target = resolveDiveTarget();
        if (!isValidTarget(owner, target)) {
            target = selectTarget(owner);
            diveTargetUuid = target == null ? null : target.getUUID();
        }
        if (target == null) {
            if (diveTicks >= 20) {
                recall();
            }
            return;
        }

        getLookControl().setLookAt(target, 60.0F, 60.0F);
        flyToward(target.getX(), target.getEyeY(), target.getZ(), 1.9D);
        if (distanceToSqr(target) <= 2.25D) {
            float damage = 3.0F + 0.75F * getConstructTier();
            if (hasModule(owner, MechariModule.RAZOR_WINGS)) {
                damage *= 1.4F;
                target.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 80, 0), this);
            }
            target.hurt(damageSources().playerAttack(owner), damage);
            target.knockback(0.65D + 0.1D * getConstructTier(),
                    getX() - target.getX(), getZ() - target.getZ());
            if (level() instanceof ServerLevel serverLevel) {
                serverLevel.sendParticles(ParticleTypes.CRIT, target.getX(), target.getEyeY(), target.getZ(),
                        12, 0.25D, 0.25D, 0.25D, 0.08D);
                serverLevel.playSound(null, blockPosition(), SoundEvents.PHANTOM_FLAP,
                        SoundSource.NEUTRAL, 0.75F, 1.55F);
            }
            recall();
        } else if (diveTicks >= 50) {
            recall();
        }
    }

    @Nullable
    private LivingEntity resolveDiveTarget() {
        if (diveTargetUuid == null || !(level() instanceof ServerLevel serverLevel)) {
            return null;
        }
        Entity entity = serverLevel.getEntity(diveTargetUuid);
        return entity instanceof LivingEntity living ? living : null;
    }

    @Nullable
    private LivingEntity selectTarget(Player owner) {
        LivingEntity ownerTarget = owner.getLastHurtMob();
        if (isValidTarget(owner, ownerTarget)) {
            return ownerTarget;
        }
        LivingEntity attacker = owner.getLastHurtByMob();
        if (isValidTarget(owner, attacker)) {
            return attacker;
        }
        double searchRadius = hasModule(owner, MechariModule.HUNTER_OPTICS) ? 24.0D : 16.0D;
        return level().getEntitiesOfClass(LivingEntity.class, owner.getBoundingBox().inflate(searchRadius),
                        entity -> entity instanceof Enemy && isValidTarget(owner, entity))
                .stream()
                .min(Comparator.comparingDouble(owner::distanceToSqr))
                .orElse(null);
    }

    private boolean isValidTarget(Player owner, @Nullable LivingEntity target) {
        return target != null
                && target.isAlive()
                && target != owner
                && !(target instanceof MechariConstructEntity)
                && !owner.isAlliedTo(target)
                && owner.distanceToSqr(target) <= targetRange(owner) * targetRange(owner);
    }

    private void orbitOwner(Player owner) {
        double angle = (tickCount + getId() * 13) * 0.105D;
        double radius = patrolTarget == null ? 2.2D : 3.0D;
        double targetX = owner.getX() + Math.cos(angle) * radius;
        double targetY = owner.getEyeY() + 1.0D + Math.sin(angle * 1.7D) * 0.35D;
        double targetZ = owner.getZ() + Math.sin(angle) * radius;
        flyToward(targetX, targetY, targetZ, 1.1D);
    }

    private void flyToward(double x, double y, double z, double speed) {
        getMoveControl().setWantedPosition(x, y, z, speed);
    }

    private void shootAt(Player owner, LivingEntity target) {
        // No firing weapon: AbstractArrow rejects an empty stack ("Invalid weapon firing an arrow") and crashes the server tick.
        Arrow arrow = new Arrow(level(), this, new ItemStack(Items.ARROW), null);
        arrow.setOwner(owner);
        double hunterBonus = hasModule(owner, MechariModule.HUNTER_OPTICS) ? 1.0D : 0.0D;
        arrow.setBaseDamage(1.25D + 0.25D * getConstructTier() + hunterBonus);
        arrow.pickup = AbstractArrow.Pickup.DISALLOWED;
        Vec3 shotDirection = target.getEyePosition().subtract(getX(), getEyeY(), getZ()).normalize();
        arrow.setPos(getX() + shotDirection.x * 0.55D, getEyeY() + shotDirection.y * 0.2D,
                getZ() + shotDirection.z * 0.55D);

        Vec3 delta = target.getEyePosition().subtract(arrow.position());
        double horizontal = Math.sqrt(delta.x * delta.x + delta.z * delta.z);
        arrow.shoot(delta.x, delta.y + horizontal * 0.08D, delta.z, 1.35F, 1.5F);
        level().addFreshEntity(arrow);
        playSound(SoundEvents.DISPENSER_LAUNCH, 0.45F, 1.65F);
    }

    private double targetRange(Player owner) {
        return hasModule(owner, MechariModule.HUNTER_OPTICS) ? 32.0D : 24.0D;
    }

    private boolean hasModule(Player owner, MechariModule module) {
        return MechariModule.has(SimpleracesModVariables.getPlayerVariables(owner), module);
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putBoolean("DiveMode", isDiveMode());
        if (diveTargetUuid != null) {
            tag.putUUID("DiveTarget", diveTargetUuid);
        }
        tag.putInt("ShotCooldown", shotCooldown);
        tag.putInt("DiveTicks", diveTicks);
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        entityData.set(DATA_DIVING, tag.getBoolean("DiveMode"));
        diveTargetUuid = tag.hasUUID("DiveTarget") ? tag.getUUID("DiveTarget") : null;
        shotCooldown = Math.max(0, tag.getInt("ShotCooldown"));
        diveTicks = Math.max(0, tag.getInt("DiveTicks"));
    }
}
