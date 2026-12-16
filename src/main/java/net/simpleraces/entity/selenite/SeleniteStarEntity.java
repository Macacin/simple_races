package net.simpleraces.entity.selenite;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

import java.util.Optional;
import java.util.UUID;

/**
 * Floating Selina-styled golden star beacon left behind by a Selenite every 15 seconds.
 * Standing within 2 blocks empowers offensive spells with smart homing and Star Sickness;
 * taking damage near the star shatters it.
 */
public final class SeleniteStarEntity extends Entity {
    private static final EntityDataAccessor<Optional<UUID>> OWNER_UUID =
            SynchedEntityData.defineId(SeleniteStarEntity.class, EntityDataSerializers.OPTIONAL_UUID);
    private static final EntityDataAccessor<Float> RADIUS =
            SynchedEntityData.defineId(SeleniteStarEntity.class, EntityDataSerializers.FLOAT);

    private static final int MAX_LIFETIME_TICKS = 20 * 180; // 3 minutes safety ceiling
    private int ageTicks;

    public SeleniteStarEntity(EntityType<? extends SeleniteStarEntity> type, Level level) {
        super(type, level);
        this.noPhysics = true;
    }

    public void initializeOwner(Player owner, float radius) {
        this.entityData.set(OWNER_UUID, Optional.of(owner.getUUID()));
        this.entityData.set(RADIUS, radius);
    }

    @Nullable
    public UUID getOwnerUuid() {
        return this.entityData.get(OWNER_UUID).orElse(null);
    }

    public float getEmpowerRadius() {
        return Math.max(1.0F, this.entityData.get(RADIUS));
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(OWNER_UUID, Optional.empty());
        builder.define(RADIUS, 2.0F);
    }

    @Override
    public void tick() {
        super.tick();
        this.setDeltaMovement(0.0D, 0.0D, 0.0D);
        this.ageTicks++;

        if (level().isClientSide()) {
            if (this.tickCount % 6 == 0) {
                double ang = this.random.nextDouble() * Math.PI * 2.0D;
                double r = getEmpowerRadius() * (0.85D + this.random.nextDouble() * 0.15D);
                level().addParticle(ParticleTypes.END_ROD,
                        getX() + Math.cos(ang) * r,
                        getY() - 0.85D,
                        getZ() + Math.sin(ang) * r,
                        0.0D, 0.015D, 0.0D);
            }
            return;
        }

        if (this.ageTicks > MAX_LIFETIME_TICKS) {
            dissipate();
            return;
        }

        UUID ownerId = getOwnerUuid();
        if (ownerId == null) {
            discard();
            return;
        }
        Player owner = level().getPlayerByUUID(ownerId);
        if (owner == null || !owner.isAlive() || owner.isRemoved() || owner.distanceToSqr(this) > 48.0D * 48.0D) {
            dissipate();
        }
    }

    /** Gently fades out when replaced by a newer star or owner leaves. */
    public void dissipate() {
        if (!level().isClientSide() && level() instanceof ServerLevel sl) {
            sl.sendParticles(ParticleTypes.END_ROD, getX(), getY(), getZ(), 10, 0.25, 0.25, 0.25, 0.03);
        }
        discard();
    }

    /** Violently shatters with a crystal chime when Selenite takes damage near it. */
    public void shatter() {
        if (!level().isClientSide() && level() instanceof ServerLevel sl) {
            sl.playSound(null, blockPosition(), SoundEvents.AMETHYST_CLUSTER_BREAK, SoundSource.PLAYERS, 1.0F, 1.35F);
            sl.playSound(null, blockPosition(), SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 0.9F, 1.6F);
            sl.sendParticles(ParticleTypes.END_ROD, getX(), getY(), getZ(), 24, 0.4, 0.4, 0.4, 0.12);
            sl.sendParticles(ParticleTypes.ENCHANT, getX(), getY(), getZ(), 18, 0.5, 0.4, 0.5, 0.35);
        }
        discard();
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
        if (tag.hasUUID("Owner")) {
            this.entityData.set(OWNER_UUID, Optional.of(tag.getUUID("Owner")));
        }
        if (tag.contains("Radius")) {
            this.entityData.set(RADIUS, tag.getFloat("Radius"));
        }
        this.ageTicks = tag.getInt("Age");
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
        UUID owner = getOwnerUuid();
        if (owner != null) {
            tag.putUUID("Owner", owner);
        }
        tag.putFloat("Radius", getEmpowerRadius());
        tag.putInt("Age", this.ageTicks);
    }

    @Override
    public boolean isPickable() {
        return false;
    }

    @Override
    public boolean isPushable() {
        return false;
    }

    @Override
    public boolean shouldRenderAtSqrDistance(double distance) {
        return distance < 48.0D * 48.0D;
    }
}
