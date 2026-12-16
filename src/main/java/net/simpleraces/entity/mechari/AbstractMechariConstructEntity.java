package net.simpleraces.entity.mechari;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.simpleraces.mechari.item.MechariInnateItemService;

import javax.annotation.Nullable;
import java.util.Optional;
import java.util.UUID;

/** Common ownership, lifetime, persistence, and recall state. */
public abstract class AbstractMechariConstructEntity extends PathfinderMob implements MechariConstructEntity {
    private static final EntityDataAccessor<Optional<UUID>> DATA_OWNER =
            SynchedEntityData.defineId(AbstractMechariConstructEntity.class, EntityDataSerializers.OPTIONAL_UUID);
    private static final EntityDataAccessor<Boolean> DATA_RECALLING =
            SynchedEntityData.defineId(AbstractMechariConstructEntity.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Integer> DATA_TIER =
            SynchedEntityData.defineId(AbstractMechariConstructEntity.class, EntityDataSerializers.INT);

    private int constructLifeTicks;

    protected AbstractMechariConstructEntity(EntityType<? extends PathfinderMob> type, Level level) {
        super(type, level);
        xpReward = 0;
        setPersistenceRequired();
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(DATA_OWNER, Optional.empty());
        builder.define(DATA_RECALLING, false);
        builder.define(DATA_TIER, 0);
    }

    @Override
    public void tick() {
        super.tick();
        if (level().isClientSide || isRemoved()) {
            return;
        }

        constructLifeTicks++;
        Player owner = getOwningPlayer();
        if (owner == null || !owner.isAlive()) {
            discard();
            return;
        }

        if (constructLifeTicks >= getAutomaticRecallTick()) {
            recall();
        }
        if (constructLifeTicks >= getMaximumLifeTicks()) {
            discard();
        }
    }

    protected int getAutomaticRecallTick() {
        return 180;
    }

    protected int getMaximumLifeTicks() {
        return 200;
    }

    @Override
    @Nullable
    public UUID getOwnerUUID() {
        return entityData.get(DATA_OWNER).orElse(null);
    }

    public void setOwnerUUID(@Nullable UUID ownerUuid) {
        entityData.set(DATA_OWNER, Optional.ofNullable(ownerUuid));
    }

    @Nullable
    public Player getOwningPlayer() {
        LivingEntity owner = getOwner();
        return owner instanceof Player player ? player : null;
    }

    public boolean isRecalling() {
        return entityData.get(DATA_RECALLING);
    }

    @Override
    public void recall() {
        if (!level().isClientSide && !isRecalling()) {
            entityData.set(DATA_RECALLING, true);
            setTarget(null);
            MechariInnateItemService.markConstructRecalled(this);
        }
    }

    public int getConstructTier() {
        return entityData.get(DATA_TIER);
    }

    protected void setConstructTier(int tier) {
        entityData.set(DATA_TIER, Mth.clamp(tier, 0, 4));
    }

    @Override
    public boolean removeWhenFarAway(double distanceToClosestPlayer) {
        return false;
    }

    @Override
    protected boolean shouldDropLoot() {
        return false;
    }

    @Override
    public boolean shouldDropExperience() {
        return false;
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        UUID owner = getOwnerUUID();
        if (owner != null) {
            tag.putUUID("MechariOwner", owner);
        }
        tag.putBoolean("MechariRecalling", isRecalling());
        tag.putInt("MechariTier", getConstructTier());
        tag.putInt("MechariLife", constructLifeTicks);
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        setOwnerUUID(tag.hasUUID("MechariOwner") ? tag.getUUID("MechariOwner") : null);
        entityData.set(DATA_RECALLING, tag.getBoolean("MechariRecalling"));
        setConstructTier(tag.getInt("MechariTier"));
        constructLifeTicks = Math.max(0, tag.getInt("MechariLife"));
    }
}
