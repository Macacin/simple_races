package net.simpleraces.procedures.race;

import dev.ryanhcode.sable.companion.SableCompanion;
import dev.ryanhcode.sable.companion.SubLevelAccess;
import dev.ryanhcode.sable.companion.math.BoundingBox3d;
import dev.ryanhcode.sable.companion.math.Pose3dc;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Position;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.BonemealableBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.entity.living.LivingChangeTargetEvent;
import net.neoforged.neoforge.event.entity.living.LivingFallEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.simpleraces.SimpleracesMod;
import net.simpleraces.configuration.SimpleRPGRacesConfiguration;
import net.simpleraces.network.ModMessages;
import net.simpleraces.network.SimpleracesModVariables;
import net.simpleraces.network.SyncFairyFlightPacket;

import org.joml.Vector3d;

import java.util.Locale;

public final class FairyRaceMechanics {
    private static final String FAIRY_TARGET_RESETTING_TAG = "simpleraces_fairy_target_resetting";
    private static final String FAIRY_ATTACKER_TAG = "simpleraces_fairy_attacker";
    private static final String FAIRY_ATTACKER_EXPIRES_TAG = "simpleraces_fairy_attacker_expires";
    private static final String FAIRY_EXHAUSTED_TAG = "simpleraces_fairy_exhausted";
    private static final String FAIRY_LANDED_AFTER_EXHAUSTION_TAG = "simpleraces_fairy_landed_after_exhaustion";
    private static final String FAIRY_GRANTED_FLIGHT_TAG = "simpleraces_fairy_granted_flight";
    private static final int FAIRY_ATTACKER_MEMORY_TICKS = 20 * 15;
    private static final int FAIRY_GROWTH_RADIUS_XZ = 12;
    private static final int FAIRY_GROWTH_Y_DOWN = 4;
    private static final int FAIRY_GROWTH_Y_UP = 4;
    private static final int FAIRY_GROWTH_PERIOD = 24;
    private static final int FAIRY_EXTRA_RANDOM_TICKS = 1;
    private static final double FAIRY_GROWTH_POSITION_EPSILON = 1.0E-6D;

    private FairyRaceMechanics() {
    }

    public static void applyTick(Player player) {
        var data = player.getPersistentData();
        int flightTime = data.getInt("fairy_flight_ticks");
        int fallingTime = data.getInt("fairy_falling_ticks");
        int baseMax = Math.max(1, SimpleRPGRacesConfiguration.FAIRY_MAX_FLYING_TIME.get()) * 20;
        boolean hasCreativeFlight = hasCreativeFlightPrivileges(player);

        final String tagWindWings = "pst_fairy_wind_wings";
        final String tagExtraSpent = "pst_fairy_extra_spent_ticks";
        final int totalMaxTicks = 30 * 20;

        boolean windWingsEnabled = data.getBoolean(tagWindWings);
        int extraCap = Math.max(0, totalMaxTicks - baseMax);
        int effectiveMax = windWingsEnabled ? baseMax + extraCap : baseMax;

        int extraSpent = Math.max(0, Math.min(data.getInt(tagExtraSpent), extraCap));

        if (player.getAbilities().flying && !hasCreativeFlight) {
            if (flightTime < baseMax) {
                flightTime++;
            } else if (windWingsEnabled && extraSpent < extraCap) {
                extraSpent++;
                data.putInt(tagExtraSpent, extraSpent);
            }
        }

        int spent = Math.min(flightTime, baseMax) + extraSpent;
        boolean isRecovering = data.getBoolean(FAIRY_EXHAUSTED_TAG) || spent >= effectiveMax;
        if (spent >= effectiveMax) {
            data.putBoolean(FAIRY_EXHAUSTED_TAG, true);
        }
        int hudBar = isRecovering ? fallingTime : spent;
        int hudMax = isRecovering ? baseMax : effectiveMax;

        if (hasCreativeFlight) {
            player.getAbilities().mayfly = true;
            data.putBoolean(FAIRY_LANDED_AFTER_EXHAUSTION_TAG, false);
            data.putBoolean(FAIRY_EXHAUSTED_TAG, false);
        } else if (isRecovering) {
            if (data.getBoolean(FAIRY_GRANTED_FLIGHT_TAG)) {
                player.getAbilities().mayfly = false;
                player.getAbilities().flying = false;
                data.remove(FAIRY_GRANTED_FLIGHT_TAG);
                player.onUpdateAbilities();
            }

            boolean landedAfterExhaustion = data.getBoolean(FAIRY_LANDED_AFTER_EXHAUSTION_TAG);
            if (!landedAfterExhaustion) {
                if (player.onGround()) {
                    landedAfterExhaustion = true;
                    data.putBoolean(FAIRY_LANDED_AFTER_EXHAUSTION_TAG, true);
                } else {
                    // Keep the landing protected across tick boundaries. A two-tick
                    // effect could expire immediately before the ground collision was
                    // processed, turning the exhausted fairy's gentle descent into a
                    // full fall-damage hit.
                    RaceEffects.refresh(player, MobEffects.SLOW_FALLING, 5, 0);
                    player.fallDistance = 0.0F;
                }
            }

            if (landedAfterExhaustion) {
                fallingTime++;
            }

            if (fallingTime >= baseMax) {
                flightTime = 0;
                fallingTime = 0;
                data.putInt(tagExtraSpent, 0);
                data.putBoolean(FAIRY_EXHAUSTED_TAG, false);
                data.putBoolean(FAIRY_LANDED_AFTER_EXHAUSTION_TAG, false);
                player.playSound(SimpleracesMod.FAIRY_RECOVER.get(), 1.0F, 1.0F);
            }
        } else {
            if (!player.getAbilities().mayfly) {
                data.putBoolean(FAIRY_GRANTED_FLIGHT_TAG, true);
            }
            player.getAbilities().mayfly = true;
            data.putBoolean(FAIRY_LANDED_AFTER_EXHAUSTION_TAG, false);
            data.putBoolean(FAIRY_EXHAUSTED_TAG, false);
            player.getAbilities().setFlyingSpeed(0.025f * SimpleRPGRacesConfiguration.FAIRY_FLY_SPEED_MULTIPLY.get().floatValue());
            player.onUpdateAbilities();
        }

        data.putInt("fairy_flight_ticks", flightTime);
        data.putInt("fairy_falling_ticks", fallingTime);

        ModMessages.sendToPlayer((ServerPlayer) player,
                new SyncFairyFlightPacket(player.getUUID(), hudBar, hudMax, isRecovering));
    }

    private static boolean hasCreativeFlightPrivileges(Player player) {
        return player.getAbilities().instabuild || player.isSpectator();
    }

    public static void onFall(LivingFallEvent event) {
        CompoundTag data = event.getEntity().getPersistentData();
        if (data.getBoolean(FAIRY_EXHAUSTED_TAG)
                && !data.getBoolean(FAIRY_LANDED_AFTER_EXHAUSTION_TAG)) {
            event.setCanceled(true);
            return;
        }
        event.setDamageMultiplier(SimpleRPGRacesConfiguration.FAIRY_FALL_MULTIPLY.get().floatValue());
    }

    public static void onTargetSet(LivingChangeTargetEvent event) {
        if (!(event.getEntity() instanceof Animal mob)) {
            return;
        }
        if (shouldIgnoreFairyPacification(mob)) {
            return;
        }
        if (mob.getPersistentData().getBoolean(FAIRY_TARGET_RESETTING_TAG)) {
            return;
        }
        if (!(event.getNewAboutToBeSetTarget() instanceof Player player)) {
            return;
        }

        boolean isFairy = SimpleracesModVariables.getPlayerVariables(player).fairy;
        if (!isFairy) {
            return;
        }
        if (wasRecentlyAttackedByFairy(mob, player)) {
            return;
        }

        event.setCanceled(true);
        mob.getPersistentData().putBoolean(FAIRY_TARGET_RESETTING_TAG, true);
        try {
            mob.setTarget(null);
        } finally {
            mob.getPersistentData().remove(FAIRY_TARGET_RESETTING_TAG);
        }
	}

	private static boolean shouldIgnoreFairyPacification(Animal mob) {
		ResourceLocation entityId = BuiltInRegistries.ENTITY_TYPE.getKey(mob.getType());
		if (entityId != null
				&& "iceandfire".equals(entityId.getNamespace())
				&& entityId.getPath().contains("dragon")) {
            return true;
        }

        String className = mob.getClass().getName().toLowerCase(Locale.ROOT);
        return className.contains("iceandfire") && className.contains("dragon");
    }

    public static void onAttackEntity(Player player, LivingEntity target) {
        boolean isFairy = SimpleracesModVariables.getPlayerVariables(player).fairy;
        if (!isFairy) {
            return;
        }

        CompoundTag data = target.getPersistentData();
        data.putUUID(FAIRY_ATTACKER_TAG, player.getUUID());
        data.putLong(FAIRY_ATTACKER_EXPIRES_TAG, target.level().getGameTime() + FAIRY_ATTACKER_MEMORY_TICKS);

        if (target instanceof Mob mob) {
            mob.setTarget(player);
        }
    }

    private static boolean wasRecentlyAttackedByFairy(LivingEntity mob, Player player) {
        CompoundTag data = mob.getPersistentData();
		return data.hasUUID(FAIRY_ATTACKER_TAG)
				&& data.getUUID(FAIRY_ATTACKER_TAG).equals(player.getUUID())
				&& data.getLong(FAIRY_ATTACKER_EXPIRES_TAG) >= mob.level().getGameTime();
	}

	public static void onServerTick(ServerTickEvent.Post event) {
		MinecraftServer server = event.getServer();

        for (ServerLevel level : server.getAllLevels()) {
            RandomSource rand = level.random;

            for (Player player : level.players()) {
                boolean isFairy = SimpleracesModVariables.getPlayerVariables(player).fairy;
                if (!isFairy || (level.getGameTime() + player.getId()) % FAIRY_GROWTH_PERIOD != 0) {
                    continue;
                }

                Vec3 worldPlayerPosition = SableCompanion.INSTANCE.projectOutOfSubLevel(
                        level, (Position) player.position());
                BlockPos center = BlockPos.containing(worldPlayerPosition).below(2);

                boostWorldPlants(level, center, rand);
                boostSubLevelPlants(level, Vec3.atCenterOf(center), rand);
            }
        }
    }

    private static void boostWorldPlants(ServerLevel level, BlockPos center, RandomSource rand) {
        int cx = center.getX();
        int cy = center.getY();
        int cz = center.getZ();
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();

        for (int dx = -FAIRY_GROWTH_RADIUS_XZ; dx <= FAIRY_GROWTH_RADIUS_XZ; dx++) {
            for (int dz = -FAIRY_GROWTH_RADIUS_XZ; dz <= FAIRY_GROWTH_RADIUS_XZ; dz++) {
                if ((dx * dx + dz * dz) > FAIRY_GROWTH_RADIUS_XZ * FAIRY_GROWTH_RADIUS_XZ) {
                    continue;
                }

                int x = cx + dx;
                int z = cz + dz;
                pos.set(x, cy, z);
                if (!level.hasChunkAt(pos)) {
                    continue;
                }

                for (int dy = -FAIRY_GROWTH_Y_DOWN; dy <= FAIRY_GROWTH_Y_UP; dy++) {
                    pos.set(x, cy + dy, z);
                    BlockState state = level.getBlockState(pos);

                    if (isFairyFoodPlant(state)) {
                        applyFairyGrowthTick(level, pos, state, rand);
                    }
                }
            }
        }
    }

    private static void boostSubLevelPlants(ServerLevel level, Vec3 auraCenter, RandomSource rand) {
        BoundingBox3d auraBounds = new BoundingBox3d(
                auraCenter.x - FAIRY_GROWTH_RADIUS_XZ,
                auraCenter.y - FAIRY_GROWTH_Y_DOWN,
                auraCenter.z - FAIRY_GROWTH_RADIUS_XZ,
                auraCenter.x + FAIRY_GROWTH_RADIUS_XZ,
                auraCenter.y + FAIRY_GROWTH_Y_UP,
                auraCenter.z + FAIRY_GROWTH_RADIUS_XZ
        );

        for (SubLevelAccess subLevel : SableCompanion.INSTANCE.getAllIntersecting(level, auraBounds)) {
            Pose3dc pose = subLevel.logicalPose();
            BoundingBox3d localBounds = auraBounds.transformInverse(
                    pose, new BoundingBox3d());
            boostPlantsInSubLevel(level, auraCenter, subLevel, pose, localBounds, rand);
        }
    }

    private static void boostPlantsInSubLevel(ServerLevel level, Vec3 auraCenter,
                                               SubLevelAccess subLevel, Pose3dc pose,
                                               BoundingBox3d localBounds, RandomSource rand) {
        int minX = Mth.floor(localBounds.minX()) - 1;
        int minY = Mth.floor(localBounds.minY()) - 1;
        int minZ = Mth.floor(localBounds.minZ()) - 1;
        int maxX = Mth.floor(localBounds.maxX()) + 1;
        int maxY = Mth.floor(localBounds.maxY()) + 1;
        int maxZ = Mth.floor(localBounds.maxZ()) + 1;
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        Vector3d globalPlantCenter = new Vector3d();

        for (int x = minX; x <= maxX; x++) {
            for (int z = minZ; z <= maxZ; z++) {
                pos.set(x, minY, z);
                if (!level.hasChunkAt(pos)) {
                    continue;
                }

                for (int y = minY; y <= maxY; y++) {
                    pos.set(x, y, z);
                    BlockState state = level.getBlockState(pos);
                    if (!isFairyFoodPlant(state)) {
                        continue;
                    }
                    if (SableCompanion.INSTANCE.getContaining(level, pos) != subLevel) {
                        continue;
                    }

                    globalPlantCenter.set(x + 0.5D, y + 0.5D, z + 0.5D);
                    pose.transformPosition(globalPlantCenter);
                    if (isInsideFairyGrowthAura(auraCenter, globalPlantCenter)) {
                        applyFairyGrowthTick(level, pos, state, rand);
                    }
                }
            }
        }
    }

    private static boolean isInsideFairyGrowthAura(Vec3 auraCenter, Vector3d position) {
        double dx = position.x() - auraCenter.x;
        double dy = position.y() - auraCenter.y;
        double dz = position.z() - auraCenter.z;
        return dy >= -FAIRY_GROWTH_Y_DOWN - FAIRY_GROWTH_POSITION_EPSILON
                && dy <= FAIRY_GROWTH_Y_UP + FAIRY_GROWTH_POSITION_EPSILON
                && dx * dx + dz * dz <= FAIRY_GROWTH_RADIUS_XZ * FAIRY_GROWTH_RADIUS_XZ
                        + FAIRY_GROWTH_POSITION_EPSILON;
    }

    private static void applyFairyGrowthTick(ServerLevel level, BlockPos pos, BlockState state,
                                              RandomSource rand) {
        if (state.isRandomlyTicking()) {
            for (int tick = 0; tick < FAIRY_EXTRA_RANDOM_TICKS; tick++) {
                state.randomTick(level, pos, rand);
            }
            return;
        }

        if (state.getBlock() instanceof BonemealableBlock grow) {
            for (int tick = 0; tick < FAIRY_EXTRA_RANDOM_TICKS; tick++) {
                if (grow.isValidBonemealTarget(level, pos, state)
                        && grow.isBonemealSuccess(level, rand, pos, state)) {
                    grow.performBonemeal(level, rand, pos, state);
                }
            }
        }
    }

	private static boolean isFairyFoodPlant(BlockState state) {
		Block block = state.getBlock();
		ResourceLocation blockId = BuiltInRegistries.BLOCK.getKey(block);
		if (blockId != null && "farmersdelight".equals(blockId.getNamespace())
				&& (block instanceof CropBlock || block instanceof BonemealableBlock || state.isRandomlyTicking())) {
			return true;
        }

        return state.is(Blocks.WHEAT)
                || state.is(Blocks.CARROTS)
                || state.is(Blocks.POTATOES)
                || state.is(Blocks.BEETROOTS)
                || state.is(Blocks.PUMPKIN_STEM)
                || state.is(Blocks.ATTACHED_PUMPKIN_STEM)
                || state.is(Blocks.MELON_STEM)
                || state.is(Blocks.ATTACHED_MELON_STEM)
                || state.is(Blocks.SWEET_BERRY_BUSH)
                || state.is(Blocks.COCOA)
                || state.is(Blocks.NETHER_WART)
                || state.is(Blocks.SUGAR_CANE)
                || state.is(Blocks.CAVE_VINES)
                || state.is(Blocks.CAVE_VINES_PLANT);
    }
}
