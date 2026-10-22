package net.simpleraces.procedures.race;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.item.BowItem;
import net.minecraft.world.item.CrossbowItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.player.ArrowLooseEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.simpleraces.configuration.SimpleRPGRacesConfiguration;
import net.simpleraces.network.SimpleracesModVariables;

public final class DwarfRaceMechanics {
    private static final int UNDERGROUND_SAMPLE_RADIUS = 2;
    private static final int MIN_COVER_DEPTH = 4;
    private static final int MIN_AVERAGE_DEPTH = 6;
    private static final int MIN_COVERED_COLUMNS = 15;
    private static final String AIM_DEBUFF_UNTIL = "simpleraces_dwarf_aim_debuff_until";
    private static final String OWN_NIGHT_VISION = "simpleraces_dwarf_night_vision";
    // Passive effects are refreshed shortly before they run out instead of every tick: each
    // addEffect fires MobEffectEvent.Applicable for every listener and syncs the effect to the client.
    private static final int EFFECT_DURATION = 40;
    private static final int EFFECT_REFRESH_BELOW = 10;
    // Night vision flickers once 200 ticks or less are left, so it is kept above that window
    // and removed explicitly when the dwarf leaves the deep caves.
    private static final int NIGHT_VISION_DURATION = 260;
    private static final int NIGHT_VISION_REFRESH_BELOW = 220;

    private DwarfRaceMechanics() {
    }

    public static void execute(LevelAccessor world, double x, double y, double z, Entity entity) {
        if (!(entity instanceof LivingEntity living) || living.level().isClientSide()) {
            return;
        }

        boolean underground = isUnderground(world, living);
        boolean subzero = underground
                && y < 0
                && SimpleRPGRacesConfiguration.DWARF_SUBZERO_EFFECTS.get();
        int hasteAmplifier = -1;

        if (underground && SimpleRPGRacesConfiguration.DWARF_HASTE.get()) {
            hasteAmplifier = 0;
            refreshEffect(living, MobEffects.MOVEMENT_SPEED, 0, EFFECT_DURATION, EFFECT_REFRESH_BELOW);
        }

        double resistanceLevel = SimpleRPGRacesConfiguration.DWARF_RES_LEVEL.get();
        if (resistanceLevel > 0.0D) {
            // Config values describe the displayed potion level: 1 means
            // Resistance I (20%), while Minecraft amplifiers are zero-based.
            int amplifier = Math.max(0, (int) Math.round(resistanceLevel) - 1);
            refreshEffect(living, MobEffects.DAMAGE_RESISTANCE, amplifier, EFFECT_DURATION, EFFECT_REFRESH_BELOW);
        }

        if (subzero) {
            hasteAmplifier = 1;
            refreshEffect(living, MobEffects.NIGHT_VISION, 0, NIGHT_VISION_DURATION, NIGHT_VISION_REFRESH_BELOW);
            living.getPersistentData().putBoolean(OWN_NIGHT_VISION, true);
        } else {
            clearOwnNightVision(living);
        }

        if (hasteAmplifier >= 0) {
            refreshEffect(living, MobEffects.DIG_SPEED, hasteAmplifier, EFFECT_DURATION, EFFECT_REFRESH_BELOW);
        }
    }

    private static void refreshEffect(
            LivingEntity living,
            Holder<MobEffect> effect,
            int amplifier,
            int duration,
            int refreshBelow) {
        MobEffectInstance current = living.getEffect(effect);
        if (current != null && current.getAmplifier() >= amplifier && !current.endsWithin(refreshBelow)) {
            return;
        }
        living.addEffect(new MobEffectInstance(effect, duration, amplifier, false, false, false));
    }

    private static void clearOwnNightVision(LivingEntity living) {
        CompoundTag data = living.getPersistentData();
        if (!data.getBoolean(OWN_NIGHT_VISION)) {
            return;
        }
        data.remove(OWN_NIGHT_VISION);

        MobEffectInstance current = living.getEffect(MobEffects.NIGHT_VISION);
        // Only the hidden, icon-less instance applied above is removed; potions and beacons stay.
        if (current != null
                && !current.isAmbient()
                && !current.isVisible()
                && !current.showIcon()
                && current.endsWithin(NIGHT_VISION_DURATION)) {
            living.removeEffect(MobEffects.NIGHT_VISION);
        }
    }

    public static boolean isUnderground(LevelAccessor world, Entity entity) {
        if (world == null || entity == null) {
            return false;
        }

        BlockPos eyePos = BlockPos.containing(entity.getX(), entity.getEyeY(), entity.getZ());
        if (world.canSeeSky(eyePos)) {
            return false;
        }

        int coveredColumns = 0;
        int totalDepth = 0;
        int sampledColumns = 0;

        for (int dx = -UNDERGROUND_SAMPLE_RADIUS; dx <= UNDERGROUND_SAMPLE_RADIUS; dx++) {
            for (int dz = -UNDERGROUND_SAMPLE_RADIUS; dz <= UNDERGROUND_SAMPLE_RADIUS; dz++) {
                int sampleX = eyePos.getX() + dx;
                int sampleZ = eyePos.getZ() + dz;
                int surfaceY = world.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, sampleX, sampleZ);
                int depth = Math.max(0, surfaceY - eyePos.getY());

                totalDepth += depth;
                sampledColumns++;

                if (depth >= MIN_COVER_DEPTH) {
                    coveredColumns++;
                }
            }
        }

        return coveredColumns >= MIN_COVERED_COLUMNS
                && totalDepth >= sampledColumns * MIN_AVERAGE_DEPTH;
    }

    public static void onShoot(ArrowLooseEvent event) {
        Player player = event.getEntity();
        if (player == null
                || player.level().isClientSide()
                || !isDwarf(player)
                || !SimpleRPGRacesConfiguration.DWARF_BOW_RESTRICT.get()
                || !(event.getBow().getItem() instanceof BowItem)) {
            return;
        }

        event.setCharge((int) (event.getCharge() * 0.3f));
        player.getPersistentData().putBoolean("dwarf_shot_arrow", true);
        player.getPersistentData().putInt("dwarf_arrow_tick", player.tickCount);
    }

    public static void onArrowSpawn(EntityJoinLevelEvent event) {
        if (!(event.getEntity() instanceof AbstractArrow arrow)) {
            return;
        }
        if (!(arrow.getOwner() instanceof Player player)
                || player.level().isClientSide()
                || !isDwarf(player)
                || !SimpleRPGRacesConfiguration.DWARF_BOW_RESTRICT.get()) {
            return;
        }

        CompoundTag playerData = player.getPersistentData();
        if (!playerData.getBoolean("dwarf_shot_arrow")) {
            return;
        }

        int shotTick = playerData.getInt("dwarf_arrow_tick");
        if (player.tickCount - shotTick > 5) {
            playerData.remove("dwarf_shot_arrow");
            playerData.remove("dwarf_arrow_tick");
            return;
        }

        playerData.remove("dwarf_shot_arrow");
        playerData.remove("dwarf_arrow_tick");

        double spread = 0.35D;
        Vec3 motion = arrow.getDeltaMovement();
        arrow.setDeltaMovement(
                motion.x + (player.getRandom().nextDouble() - 0.5) * spread,
                motion.y + (player.getRandom().nextDouble() - 0.5) * spread * 0.7,
                motion.z + (player.getRandom().nextDouble() - 0.5) * spread
        );
    }

    public static void onCrossbowShoot(EntityJoinLevelEvent event) {
        if (!(event.getEntity() instanceof AbstractArrow arrow)) {
            return;
        }
        if (!(arrow.getOwner() instanceof Player player)
                || player.level().isClientSide()
                || !isDwarf(player)
                || !SimpleRPGRacesConfiguration.DWARF_BOW_RESTRICT.get()
                || !arrow.shotFromCrossbow()) {
            return;
        }

        Vec3 velocity = arrow.getDeltaMovement();
        arrow.setDeltaMovement(velocity.scale(0.3));
        Vec3 motion = arrow.getDeltaMovement();
        double spread = 0.45D;
        arrow.setDeltaMovement(
                motion.x + (player.getRandom().nextDouble() - 0.5) * spread,
                motion.y + (player.getRandom().nextDouble() - 0.5) * spread * 0.6,
                motion.z + (player.getRandom().nextDouble() - 0.5) * spread
        );
    }

    public static void onAiming(PlayerTickEvent.Post event) {
        Player player = event.getEntity();
        if (player.level().isClientSide()) {
            return;
        }
        if (!isDwarf(player)
                || !SimpleRPGRacesConfiguration.DWARF_BOW_RESTRICT.get()
                || !player.isUsingItem()) {
            return;
        }

        ItemStack using = player.getUseItem();
        if (!(using.getItem() instanceof BowItem || using.getItem() instanceof CrossbowItem)) {
            return;
        }

        if (player.tickCount % 5 == 0) {
            player.addEffect(new MobEffectInstance(MobEffects.CONFUSION, 80, 0, false, false));
            player.getPersistentData().putLong(AIM_DEBUFF_UNTIL, player.level().getGameTime() + 80L);
        }

        if (player.tickCount % 20 == 0) {
            player.addEffect(new MobEffectInstance(MobEffects.DIG_SLOWDOWN, 60, 1, false, false));
            player.getPersistentData().putLong(AIM_DEBUFF_UNTIL,
                    Math.max(player.getPersistentData().getLong(AIM_DEBUFF_UNTIL),
                            player.level().getGameTime() + 60L));
        }

        if (player.tickCount % 3 == 0) {
            float yawJitter = (player.getRandom().nextFloat() - 0.5f) * 8.0f;
            float pitchJitter = (player.getRandom().nextFloat() - 0.5f) * 5.0f;
            player.setYRot(player.getYRot() + yawJitter);
            player.setXRot(net.minecraft.util.Mth.clamp(player.getXRot() + pitchJitter, -90, 90));
        }
    }

    private static boolean isDwarf(Player player) {
        SimpleracesModVariables.PlayerVariables vars = SimpleracesModVariables.getPlayerVariables(player);
        // Old saves could contain both flags. Never let the Dwarf projectile
        // penalty shorten an Elf's arrows while those saves are normalized.
        return vars.dwarf && !vars.elf;
    }
}





