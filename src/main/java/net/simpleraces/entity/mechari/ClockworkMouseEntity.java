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
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.RandomStrollGoal;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.entity.boss.wither.WitherBoss;
import net.minecraft.world.entity.monster.ElderGuardian;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.monster.warden.Warden;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.simpleraces.SimpleracesMod;
import net.simpleraces.mechari.MechariModule;
import net.simpleraces.network.SimpleracesModVariables;

import java.util.Locale;

/** A short-lived ground decoy that can finish by deploying a spring net. */
public class ClockworkMouseEntity extends AbstractMechariConstructEntity {
    private static final EntityDataAccessor<Boolean> DATA_SPRING_NETWORK =
            SynchedEntityData.defineId(ClockworkMouseEntity.class, EntityDataSerializers.BOOLEAN);

    private int springWindupTicks;

    public ClockworkMouseEntity(EntityType<? extends ClockworkMouseEntity> type, Level level) {
        super(type, level);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(DATA_SPRING_NETWORK, false);
    }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(0, new FloatGoal(this));
        goalSelector.addGoal(2, new RandomStrollGoal(this, 1.15D, 8));
        goalSelector.addGoal(3, new LookAtPlayerGoal(this, Player.class, 6.0F));
        goalSelector.addGoal(4, new RandomLookAroundGoal(this));
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Mob.createMobAttributes()
                .add(Attributes.MAX_HEALTH, 8.0D)
                .add(Attributes.MOVEMENT_SPEED, 0.38D)
                .add(Attributes.FOLLOW_RANGE, 12.0D)
                .add(Attributes.ARMOR, 1.0D);
    }

    @Override
    public void tick() {
        super.tick();
        if (level().isClientSide || isRemoved()) {
            return;
        }

        Player owner = getOwningPlayer();
        if (owner == null) {
            return;
        }

        if (isRecalling()) {
            getNavigation().moveTo(owner, 1.45D);
            if (distanceToSqr(owner) <= 2.25D) {
                discard();
            }
            return;
        }

        if (distanceToSqr(owner) > 32.0D * 32.0D) {
            recall();
            return;
        }

        if (isSpringNetworkMode()) {
            getNavigation().stop();
            setDeltaMovement(getDeltaMovement().multiply(0.25D, 1.0D, 0.25D));
            if (++springWindupTicks >= 12) {
                deploySpringNetwork();
            }
            return;
        }

        if (tickCount % 36 == 0) {
            playSound(SimpleracesMod.MECHARI_MOUSE.get(), 0.28F,
                    0.92F + random.nextFloat() * 0.12F);
        }

        if (tickCount % 10 == 0) {
            attractNearbyHostiles();
        }
    }

    public boolean isSpringNetworkMode() {
        return entityData.get(DATA_SPRING_NETWORK);
    }

    public void setSpringNetworkMode(boolean enabled) {
        if (!level().isClientSide) {
            springWindupTicks = 0;
            entityData.set(DATA_SPRING_NETWORK, enabled);
        }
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
            maxHealth.setBaseValue(tier >= 4 ? 12.0D : 8.0D);
            if (firstCalibration) {
                setHealth((float) maxHealth.getValue());
            }
        }
        String normalized = module == null ? "" : module.toLowerCase(Locale.ROOT);
        switch (normalized) {
            case "spring", "spring_net", "net", "trickster" -> setSpringNetworkMode(true);
            case "recall", "return" -> recall();
            default -> setSpringNetworkMode(false); // decoy/patrol mode
        }
    }

    private void attractNearbyHostiles() {
        double radius = hasModule(MechariModule.RESONANT_LURE) ? 12.0D : 8.0D;
        level().getEntitiesOfClass(Mob.class, getBoundingBox().inflate(radius), this::isAttractable)
                .forEach(hostile -> hostile.setTarget(this));
    }

    private boolean isAttractable(Mob mob) {
        return mob instanceof Enemy
                && mob.isAlive()
                && !(mob instanceof MechariConstructEntity)
                && !(mob instanceof EnderDragon)
                && !(mob instanceof WitherBoss)
                && !(mob instanceof Warden)
                && !(mob instanceof ElderGuardian);
    }

    private void deploySpringNetwork() {
        boolean arcNet = hasModule(MechariModule.ARC_NET);
        double radius = 3.0D + 0.5D * getConstructTier() + (arcNet ? 1.5D : 0.0D);
        int duration = 50 + 10 * getConstructTier() + (arcNet ? 40 : 0);
        level().getEntitiesOfClass(Mob.class, getBoundingBox().inflate(radius), this::isAttractable)
                .forEach(mob -> {
                    mob.getNavigation().stop();
                    mob.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, duration, 2), this);
                    if (arcNet) {
                        mob.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, duration, 0), this);
                    }
                });

        if (level() instanceof ServerLevel serverLevel) {
            serverLevel.sendParticles(ParticleTypes.ELECTRIC_SPARK, getX(), getY() + 0.2D, getZ(),
                    24, radius * 0.35D, 0.12D, radius * 0.35D, 0.04D);
            serverLevel.playSound(null, blockPosition(), SoundEvents.TRIPWIRE_CLICK_ON,
                    SoundSource.NEUTRAL, 0.8F, 1.35F);
        }
        setSpringNetworkMode(false);
        recall();
    }

    private boolean hasModule(MechariModule module) {
        Player owner = getOwningPlayer();
        return owner != null && MechariModule.has(
                SimpleracesModVariables.getPlayerVariables(owner), module);
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putBoolean("SpringNetwork", isSpringNetworkMode());
        tag.putInt("SpringWindup", springWindupTicks);
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        entityData.set(DATA_SPRING_NETWORK, tag.getBoolean("SpringNetwork"));
        springWindupTicks = Math.max(0, tag.getInt("SpringWindup"));
    }
}
