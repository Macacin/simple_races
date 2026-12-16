package net.simpleraces.procedures.race;

import io.redspace.ironsspellbooks.api.events.SpellDamageEvent;
import io.redspace.ironsspellbooks.api.events.SpellOnCastEvent;
import io.redspace.ironsspellbooks.api.magic.MagicData;
import io.redspace.ironsspellbooks.api.registry.AttributeRegistry;
import io.redspace.ironsspellbooks.damage.SpellDamageSource;
import io.redspace.ironsspellbooks.network.SyncManaPacket;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.entity.boss.wither.WitherBoss;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.Tags;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.living.LivingChangeTargetEvent;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.EntityTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.simpleraces.compat.MaledictomCombatCompat;
import net.simpleraces.configuration.SimpleRPGRacesConfiguration;
import net.simpleraces.effect.ModEffects;
import net.simpleraces.entity.selenite.SeleniteStarEntity;
import net.simpleraces.init.SimpleracesModEntities;
import net.simpleraces.network.ModMessages;
import net.simpleraces.network.SimpleracesModVariables;
import net.simpleraces.network.SyncSeleniteStatePacket;
import net.simpleraces.util.AttributeCompat;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

@EventBusSubscriber
public final class SeleniteRaceMechanics {
    public static final int MAX_STAR_SICKNESS_STACKS = 8;
    private static final int STAR_SICKNESS_DURATION_TICKS = 20 * 12; // 12 seconds
    private static final int STAR_LUNACY_DURATION_TICKS = 60;        // 3 seconds sky-gaze trance
    private static final int BOSS_LUNACY_TWIST_TICKS = 30;           // 1.5s visual twist on bosses
    private static final int STACK_DEBOUNCE_TICKS = 8;
    private static final int HOMING_MAX_TICKS = 160;
    private static final double LOOK_TARGET_RANGE = 42.0D;

    private static final UUID MANA_BONUS_UUID = UUID.fromString("92f7b1a4-3c66-4e11-94c8-20a94c008010");

    public static final String NEAR_STAR_TAG = "simpleraces_selenite_near_star";
    private static final String STAR_TIMER_TAG = "simpleraces_selenite_star_timer";
    private static final String EMPOWERED_CAST_UNTIL_TAG = "simpleraces_selenite_empowered_until";
    private static final String LAST_SYNC_NEAR_TAG = "simpleraces_selenite_last_near";
    private static final String LAST_SYNC_COUNT_TAG = "simpleraces_selenite_last_count";
    private static final String INTERNAL_LUNACY_BURST_TAG = "simpleraces_selenite_internal_burst";

    private static final String PROJ_STAR_CAST_TAG = "simpleraces_selenite_star_cast";
    private static final String PROJ_HOMING_OWNER_TAG = "simpleraces_selenite_homing_owner";
    private static final String PROJ_HOMING_TARGET_TAG = "simpleraces_selenite_homing_target";
    private static final String PROJ_HOMING_TICKS_TAG = "simpleraces_selenite_homing_ticks";

    private static final String VICTIM_LAST_STACK_TICK_TAG = "simpleraces_star_sickness_last_tick";
    private static final String VICTIM_LUNACY_TICK_TAG = "simpleraces_star_lunacy_applied_tick";
    private static final String VICTIM_GRAVITY_UNTIL_TAG = "simpleraces_star_gravity_until";
    private static final String WARD_COOLDOWN_TAG = "simpleraces_selenite_ward_cd";

    public static final String MUT_STARLIGHT_STEP = "pst_selenite_starlight_step";
    public static final String MUT_ASTRAL_WARD = "pst_selenite_astral_ward";
    public static final String MUT_FOURTH_STAR = "pst_selenite_fourth_star";
    public static final String MUT_SHATTERED_MIND = "pst_selenite_shattered_mind";
    public static final String MUT_STAR_GRAVITY = "pst_selenite_star_gravity";

    private static final Map<UUID, Deque<UUID>> OWNED_STARS = new ConcurrentHashMap<>();
    private static final Map<UUID, StarCastCapture> PENDING_CASTS = new ConcurrentHashMap<>();
    private static final ThreadLocal<ArrayDeque<StarCastCapture>> ACTIVE_CASTS =
            ThreadLocal.withInitial(ArrayDeque::new);

    private SeleniteRaceMechanics() {}

    public static void applyTick(Player player, Level level) {
        if (level.isClientSide() || !(level instanceof ServerLevel serverLevel)) {
            return;
        }
        refreshAttributes(player, false);

        boolean fourthStar = player.getPersistentData().getBoolean(MUT_FOURTH_STAR);
        int baseInterval = Math.max(20, SimpleRPGRacesConfiguration.SELENITE_STAR_INTERVAL_SECONDS.get() * 20);
        int intervalTicks = fourthStar ? Math.max(40, baseInterval - 60) : baseInterval;
        int maxStars = Math.max(1, SimpleRPGRacesConfiguration.SELENITE_MAX_STARS.get()) + (fourthStar ? 1 : 0);
        double radius = Math.max(1.0D, SimpleRPGRacesConfiguration.SELENITE_STAR_RADIUS.get()) + (fourthStar ? 1.0D : 0.0D);

        List<SeleniteStarEntity> stars = getLiveOwnedStars(player, serverLevel);
        SeleniteStarEntity nearest = findNearestStar(player, stars, radius);
        boolean nearStar = nearest != null;

        CompoundTag data = player.getPersistentData();
        int timer = data.getInt(STAR_TIMER_TAG);
        if (timer < intervalTicks) {
            timer++;
        }

        // Anti-stacking: hold at ready until Selenite steps out of an existing star's radius
        if (timer >= intervalTicks && !nearStar && player.isAlive() && !player.isSpectator()) {
            spawnStarBeacon(player, serverLevel, stars, maxStars, (float) radius);
            timer = 0;
            stars = getLiveOwnedStars(player, serverLevel);
            nearStar = findNearestStar(player, stars, radius) != null;
        }

        data.putInt(STAR_TIMER_TAG, timer);
        data.putBoolean(NEAR_STAR_TAG, nearStar);

        // Clean expired pending captures
        long now = level.getGameTime();
        PENDING_CASTS.computeIfPresent(player.getUUID(), (id, cap) -> cap.expiresAt() < now ? null : cap);

        if (player instanceof ServerPlayer serverPlayer) {
            int remaining = Math.max(0, intervalTicks - timer);
            boolean changed = data.getBoolean(LAST_SYNC_NEAR_TAG) != nearStar
                    || data.getInt(LAST_SYNC_COUNT_TAG) != stars.size();
            if (changed || player.tickCount % 10 == 0) {
                data.putBoolean(LAST_SYNC_NEAR_TAG, nearStar);
                data.putInt(LAST_SYNC_COUNT_TAG, stars.size());
                ModMessages.sendToPlayer(serverPlayer,
                        new SyncSeleniteStatePacket(player.getUUID(), nearStar, stars.size(), remaining, intervalTicks));
            }
        }
    }

    public static boolean isNearOwnedStar(Player player) {
        return isSelenite(player) && player.getPersistentData().getBoolean(NEAR_STAR_TAG);
    }

    public static void refreshAttributes(Player player, boolean force) {
        boolean selenite = isSelenite(player);
        AttributeInstance maxMana = player.getAttribute(AttributeRegistry.MAX_MANA);
        if (maxMana == null) return;
        double expected = selenite ? SimpleRPGRacesConfiguration.SELENITE_MANA_BONUS.get() : 0.0D;
        AttributeModifier current = maxMana.getModifier(AttributeCompat.id(MANA_BONUS_UUID));
        if (!force && ((expected <= 0.0D && current == null)
                || (expected > 0.0D && current != null && Math.abs(current.amount() - expected) < 0.001D))) {
            return;
        }
        maxMana.removeModifier(AttributeCompat.id(MANA_BONUS_UUID));
        if (expected > 0.0D) {
            maxMana.addTransientModifier(new AttributeModifier(
                    AttributeCompat.id(MANA_BONUS_UUID),
                    expected,
                    AttributeModifier.Operation.ADD_VALUE));
        }
        clampMana(player);
    }

    public static void clear(Player player) {
        discardOwnedStars(player);
        PENDING_CASTS.remove(player.getUUID());
        CompoundTag data = player.getPersistentData();
        data.remove(NEAR_STAR_TAG);
        data.remove(STAR_TIMER_TAG);
        data.remove(EMPOWERED_CAST_UNTIL_TAG);
        data.remove(LAST_SYNC_NEAR_TAG);
        data.remove(LAST_SYNC_COUNT_TAG);
        data.remove(INTERNAL_LUNACY_BURST_TAG);
        AttributeInstance maxMana = player.getAttribute(AttributeRegistry.MAX_MANA);
        if (maxMana != null) {
            maxMana.removeModifier(AttributeCompat.id(MANA_BONUS_UUID));
        }
        clampMana(player);
        if (player instanceof ServerPlayer serverPlayer) {
            int intervalTicks = Math.max(20, SimpleRPGRacesConfiguration.SELENITE_STAR_INTERVAL_SECONDS.get() * 20);
            ModMessages.sendToPlayer(serverPlayer,
                    new SyncSeleniteStatePacket(player.getUUID(), false, 0, intervalTicks, intervalTicks));
        }
    }

    public static void discardOwnedStars(Player player) {
        Deque<UUID> queue = OWNED_STARS.remove(player.getUUID());
        if (queue != null && player.level() instanceof ServerLevel sl) {
            for (UUID starId : queue) {
                Entity e = sl.getEntity(starId);
                if (e instanceof SeleniteStarEntity star && star.isAlive()) {
                    star.dissipate();
                }
            }
        }
    }

    // ---- Spell Cast Capture (Iron's Spellbooks) ----

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onSpellCast(SpellOnCastEvent event) {
        Player player = event.getEntity();
        if (player.level().isClientSide() || !isNearOwnedStar(player)) {
            return;
        }
        LivingEntity target = findLookTarget(player, LOOK_TARGET_RANGE);
        long now = player.level().getGameTime();
        player.getPersistentData().putLong(EMPOWERED_CAST_UNTIL_TAG, now + 15L);
        PENDING_CASTS.put(player.getUUID(), new StarCastCapture(
                player.getUUID(),
                target != null ? target.getUUID() : null,
                now + 30L
        ));
    }

    /** Called by IronsSpellHarvestMixin immediately before AbstractSpell#onCast. */
    public static void beginCastCapture(ServerPlayer player) {
        StarCastCapture capture = PENDING_CASTS.remove(player.getUUID());
        if (capture == null || capture.expiresAt() < player.level().getGameTime()) {
            if (isNearOwnedStar(player)) {
                LivingEntity target = findLookTarget(player, LOOK_TARGET_RANGE);
                long now = player.level().getGameTime();
                player.getPersistentData().putLong(EMPOWERED_CAST_UNTIL_TAG, now + 15L);
                capture = new StarCastCapture(player.getUUID(),
                        target != null ? target.getUUID() : null, now + 30L);
            } else {
                capture = StarCastCapture.NONE;
            }
        }
        ACTIVE_CASTS.get().push(capture);
    }

    /** Balances {@link #beginCastCapture(ServerPlayer)}. */
    public static void endCastCapture() {
        ArrayDeque<StarCastCapture> stack = ACTIVE_CASTS.get();
        if (!stack.isEmpty()) {
            stack.pop();
        }
        if (stack.isEmpty()) {
            ACTIVE_CASTS.remove();
        }
    }

    @SubscribeEvent
    public static void onEntityJoinLevel(EntityJoinLevelEvent event) {
        if (event.getLevel().isClientSide()) return;
        Entity entity = event.getEntity();

        // 1. Tag spell entities created during a Selenite star-empowered cast
        StarCastCapture active = ACTIVE_CASTS.get().peek();
        if (active != null && active.active() && !entity.getUUID().equals(active.casterId())
                && !(entity instanceof SeleniteStarEntity)) {
            tagStarEmpoweredEntity(entity, active.casterId(), active.targetId());
        } else if (entity instanceof Projectile projectile && projectile.getOwner() != null) {
            // Inherit star-cast tagging for secondary sub-projectiles
            CompoundTag ownerData = projectile.getOwner().getPersistentData();
            if (ownerData.getBoolean(PROJ_STAR_CAST_TAG) && ownerData.hasUUID(PROJ_HOMING_OWNER_TAG)) {
                UUID targetId = ownerData.hasUUID(PROJ_HOMING_TARGET_TAG)
                        ? ownerData.getUUID(PROJ_HOMING_TARGET_TAG) : null;
                tagStarEmpoweredEntity(entity, ownerData.getUUID(PROJ_HOMING_OWNER_TAG), targetId);
            }
        }

        // 2. Star Sickness projectile drift: afflicted enemies lose aiming stability
        if (entity instanceof Projectile projectile && projectile.getOwner() instanceof LivingEntity shooter) {
            MobEffectInstance sickness = shooter.getEffect(ModEffects.STAR_SICKNESS);
            if (sickness != null) {
                int stacks = Math.min(MAX_STAR_SICKNESS_STACKS, sickness.getAmplifier() + 1);
                Vec3 vel = projectile.getDeltaMovement();
                double speed = vel.length();
                if (speed > 0.05D) {
                    double maxRadians = Math.toRadians(2.4D * stacks);
                    var rng = shooter.getRandom();
                    double yawOff = (rng.nextDouble() * 2.0D - 1.0D) * maxRadians;
                    double pitchOff = (rng.nextDouble() * 2.0D - 1.0D) * maxRadians * 0.7D;
                    Vec3 dir = vel.normalize().yRot((float) yawOff).add(0.0D, Math.sin(pitchOff), 0.0D).normalize();
                    projectile.setDeltaMovement(dir.scale(speed));
                    projectile.hurtMarked = true;
                }
            }
        }
    }

    private static void tagStarEmpoweredEntity(Entity entity, UUID casterId, @Nullable UUID targetId) {
        CompoundTag data = entity.getPersistentData();
        data.putBoolean(PROJ_STAR_CAST_TAG, true);
        if (entity instanceof Projectile) {
            data.putUUID(PROJ_HOMING_OWNER_TAG, casterId);
            if (targetId != null) {
                data.putUUID(PROJ_HOMING_TARGET_TAG, targetId);
            }
            data.putInt(PROJ_HOMING_TICKS_TAG, HOMING_MAX_TICKS);
        }
    }

    // ---- Smart Homing Projectile Steering ----

    @SubscribeEvent
    public static void onProjectileTick(EntityTickEvent.Post event) {
        Entity entity = event.getEntity();
        if (entity.level().isClientSide() || !(entity instanceof Projectile projectile)) {
            return;
        }
        CompoundTag data = projectile.getPersistentData();
        if (!data.hasUUID(PROJ_HOMING_OWNER_TAG)) {
            return;
        }
        int remaining = data.getInt(PROJ_HOMING_TICKS_TAG);
        if (remaining <= 0 || projectile.onGround() || !projectile.isAlive()) {
            data.remove(PROJ_HOMING_OWNER_TAG);
            return;
        }
        data.putInt(PROJ_HOMING_TICKS_TAG, remaining - 1);

        if (!(projectile.level() instanceof ServerLevel serverLevel)) {
            return;
        }

        UUID ownerId = data.getUUID(PROJ_HOMING_OWNER_TAG);
        Player caster = serverLevel.getPlayerByUUID(ownerId);
        if (caster == null) {
            data.remove(PROJ_HOMING_OWNER_TAG);
            return;
        }

        Vec3 vel = projectile.getDeltaMovement();
        double speed = vel.length();
        if (speed < 0.08D) {
            return;
        }

        LivingEntity target = resolveHomingTarget(projectile, caster, serverLevel, data);
        if (target == null) {
            return;
        }

        Vec3 projPos = projectile.position();
        Vec3 targetCenter = target.getBoundingBox().getCenter();
        double dist = projPos.distanceTo(targetCenter);
        if (dist < 0.35D) {
            return;
        }

        // Predictive target lead proportional to time-to-intercept (clamped so it doesn't overshoot)
        double tti = Math.min(8.0D, dist / Math.max(0.45D, speed));
        Vec3 predicted = targetCenter.add(target.getDeltaMovement().scale(tti * 0.45D));
        Vec3 desiredDir = predicted.subtract(projPos).normalize();

        // Mild smart obstacle avoidance: arc upward if a solid block sits directly in the next 1.5 blocks
        Vec3 lookAhead = projPos.add(desiredDir.scale(Math.min(1.6D, dist * 0.7D)));
        HitResult blockHit = serverLevel.clip(new ClipContext(
                projPos, lookAhead, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, projectile));
        if (blockHit.getType() == HitResult.Type.BLOCK && dist > 1.8D) {
            Vec3 above = projPos.add(0.0D, 1.1D, 0.0D);
            HitResult clearAbove = serverLevel.clip(new ClipContext(
                    projPos, above, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, projectile));
            if (clearAbove.getType() == HitResult.Type.MISS) {
                desiredDir = desiredDir.add(0.0D, 0.55D, 0.0D).normalize();
            }
        }

        Vec3 currentDir = vel.normalize();
        double turnRate = dist < 5.0D ? 0.40D : (dist < 12.0D ? 0.28D : 0.22D);
        Vec3 steered = currentDir.lerp(desiredDir, turnRate).normalize();
        double targetSpeed = Mth.clamp(speed, 0.35D, 2.8D);
        Vec3 newVel = steered.scale(targetSpeed);
        projectile.setDeltaMovement(newVel);

        double horiz = Math.sqrt(newVel.x * newVel.x + newVel.z * newVel.z);
        projectile.setYRot((float) (Mth.atan2(newVel.x, newVel.z) * (180.0D / Math.PI)));
        projectile.setXRot((float) (Mth.atan2(newVel.y, horiz) * (180.0D / Math.PI)));
        projectile.hurtMarked = true;

        if (projectile.tickCount % 2 == 0) {
            serverLevel.sendParticles(ParticleTypes.END_ROD,
                    projPos.x, projPos.y, projPos.z, 1, 0.03D, 0.03D, 0.03D, 0.005D);
        }
    }

    @Nullable
    private static LivingEntity resolveHomingTarget(Projectile projectile, Player caster,
                                                    ServerLevel level, CompoundTag data) {
        if (data.hasUUID(PROJ_HOMING_TARGET_TAG)) {
            Entity existing = level.getEntity(data.getUUID(PROJ_HOMING_TARGET_TAG));
            if (existing instanceof LivingEntity living && isValidHomingTarget(caster, living)
                    && living.distanceToSqr(projectile) <= 48.0D * 48.0D) {
                return living;
            }
        }

        // Smart mid-flight retarget: pick nearest valid enemy within 9 blocks in front of the spell
        Vec3 pos = projectile.position();
        Vec3 dir = projectile.getDeltaMovement().normalize();
        AABB box = projectile.getBoundingBox().inflate(9.5D);
        LivingEntity best = null;
        double bestScore = Double.MAX_VALUE;
        for (LivingEntity candidate : level.getEntitiesOfClass(LivingEntity.class, box,
                e -> isValidHomingTarget(caster, e))) {
            Vec3 to = candidate.getBoundingBox().getCenter().subtract(pos);
            double d = to.length();
            if (d < 0.2D || d > 10.0D) continue;
            double dot = dir.dot(to.normalize());
            if (dot < 0.25D) continue;
            double score = d * (1.4D - dot);
            if (score < bestScore) {
                bestScore = score;
                best = candidate;
            }
        }
        if (best != null) {
            data.putUUID(PROJ_HOMING_TARGET_TAG, best.getUUID());
        }
        return best;
    }

    // ---- Star Sickness & Star Lunacy Combat Hooks ----

    @SubscribeEvent
    public static void onSpellDamage(SpellDamageEvent event) {
        LivingEntity victim = event.getEntity();
        if (victim.level().isClientSide()) return;
        Player caster = RaceTargetingHelper.findResponsiblePlayer(event.getSpellDamageSource().getEntity());
        if (caster == null || !isSelenite(caster)) return;
        if (caster.getPersistentData().getBoolean(INTERNAL_LUNACY_BURST_TAG)) return;

        Entity direct = event.getSpellDamageSource().getDirectEntity();
        boolean fromStar = isNearOwnedStar(caster)
                || (direct != null && direct.getPersistentData().getBoolean(PROJ_STAR_CAST_TAG))
                || caster.getPersistentData().getLong(EMPOWERED_CAST_UNTIL_TAG) >= caster.level().getGameTime();
        if (!fromStar) return;

        if (caster.getPersistentData().getBoolean(MUT_STAR_GRAVITY)) {
            event.setAmount(event.getAmount() * 1.15F);
        }
        applyStarSicknessStack(caster, victim);
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onIncomingDamage(LivingIncomingDamageEvent event) {
        if (event.getEntity().level().isClientSide()) return;
        Entity rawAttacker = event.getSource().getEntity();
        if (!(rawAttacker instanceof LivingEntity attacker)) return;

        // Star Sickness "forget attack" fizzle chance: 3% per stack (+20% relative with Star Gravity mutation)
        MobEffectInstance sickness = attacker.getEffect(ModEffects.STAR_SICKNESS);
        if (sickness != null) {
            int stacks = Math.min(MAX_STAR_SICKNESS_STACKS, sickness.getAmplifier() + 1);
            boolean gravityBoost = attacker.getPersistentData().getLong(VICTIM_GRAVITY_UNTIL_TAG) >= attacker.level().getGameTime();
            float forgetChance = (gravityBoost ? 0.036F : 0.03F) * stacks;
            if (attacker.getRandom().nextFloat() < forgetChance) {
                event.setCanceled(true);
                if (attacker.level() instanceof ServerLevel sl) {
                    sl.sendParticles(ParticleTypes.END_ROD,
                            attacker.getX(), attacker.getEyeY() + 0.15D, attacker.getZ(),
                            6, 0.25D, 0.15D, 0.25D, 0.03D);
                    sl.playSound(null, attacker.blockPosition(),
                            SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.HOSTILE, 0.55F, 1.85F);
                }
            }
        }
    }

    @SubscribeEvent
    public static void onLivingDamagePre(LivingDamageEvent.Pre event) {
        LivingEntity victim = event.getEntity();
        if (victim.level().isClientSide()) return;

        // 1. Star Sickness reduces attacker's dealt damage by 3% per stack
        if (event.getSource().getEntity() instanceof LivingEntity attacker) {
            MobEffectInstance sickness = attacker.getEffect(ModEffects.STAR_SICKNESS);
            if (sickness != null) {
                int stacks = Math.min(MAX_STAR_SICKNESS_STACKS, sickness.getAmplifier() + 1);
                float mult = Math.max(0.55F, 1.0F - 0.03F * stacks);
                event.setNewDamage(event.getNewDamage() * mult);
            }
        }

        // 2. Non-Iron's-Spellbooks magic attacks cast by Selenite near a star also apply Star Sickness
        if (!(event.getSource() instanceof SpellDamageSource)
                && event.getSource().is(Tags.DamageTypes.IS_MAGIC)
                && event.getSource().getEntity() instanceof Player caster
                && isNearOwnedStar(caster)
                && !caster.getPersistentData().getBoolean(INTERNAL_LUNACY_BURST_TAG)) {
            applyStarSicknessStack(caster, victim);
        }

        // 3. Waking up a normal mob in Star Lunacy (amp 0) deals bonus burst damage
        MobEffectInstance lunacy = victim.getEffect(ModEffects.STAR_LUNACY);
        if (lunacy != null && lunacy.getAmplifier() == 0 && event.getNewDamage() > 0.0F) {
            long appliedAt = victim.getPersistentData().getLong(VICTIM_LUNACY_TICK_TAG);
            long now = victim.level().getGameTime();
            if (now - appliedAt >= 3L) {
                victim.removeEffect(ModEffects.STAR_LUNACY);
                float wakeDamage = event.getNewDamage() * 1.25F + 5.0F;
                if (event.getSource().getEntity() instanceof Player wakeAttacker
                        && wakeAttacker.getPersistentData().getBoolean(MUT_SHATTERED_MIND)) {
                    wakeDamage *= 1.30F;
                }
                event.setNewDamage(wakeDamage);
                if (victim.level() instanceof ServerLevel sl) {
                    sl.playSound(null, victim.blockPosition(),
                            SoundEvents.AMETHYST_CLUSTER_BREAK, SoundSource.PLAYERS, 0.9F, 1.4F);
                    sl.sendParticles(ParticleTypes.END_ROD,
                            victim.getX(), victim.getY() + victim.getBbHeight() * 0.6D, victim.getZ(),
                            18, 0.35D, 0.35D, 0.35D, 0.09D);
                }
            }
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onSeleniteDamagedNearStar(LivingDamageEvent.Pre event) {
        if (event.getNewDamage() <= 0.0F) return;
        if (!(event.getEntity() instanceof Player player) || player.level().isClientSide()) return;
        if (!isSelenite(player) || !(player.level() instanceof ServerLevel serverLevel)) return;

        boolean fourthStar = player.getPersistentData().getBoolean(MUT_FOURTH_STAR);
        double radius = Math.max(1.0D, SimpleRPGRacesConfiguration.SELENITE_STAR_RADIUS.get()) + (fourthStar ? 1.0D : 0.0D);
        List<SeleniteStarEntity> stars = getLiveOwnedStars(player, serverLevel);
        SeleniteStarEntity nearest = findNearestStar(player, stars, radius);
        if (nearest == null) return;

        CompoundTag pData = player.getPersistentData();
        long now = serverLevel.getGameTime();

        // Mutation: Astral Ward — shattering star absorbs 35% of the hit & grants Absorption I (18s CD)
        if (pData.getBoolean(MUT_ASTRAL_WARD) && now >= pData.getLong(WARD_COOLDOWN_TAG)) {
            event.setNewDamage(event.getNewDamage() * 0.65F);
            pData.putLong(WARD_COOLDOWN_TAG, now + 18L * 20L);
            player.addEffect(new MobEffectInstance(MobEffects.ABSORPTION, 80, 0, false, true, true));
        }

        // Mutation: Starlight Step — shattering star triggers burst speed + slow fall & trims 5s off next star
        if (pData.getBoolean(MUT_STARLIGHT_STEP)) {
            player.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 70, 1, false, true, true));
            player.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING, 60, 0, false, true, true));
            pData.putInt(STAR_TIMER_TAG, pData.getInt(STAR_TIMER_TAG) + 100);
        }

        nearest.shatter();
        Deque<UUID> queue = OWNED_STARS.get(player.getUUID());
        if (queue != null) {
            queue.remove(nearest.getUUID());
        }

        List<SeleniteStarEntity> remaining = getLiveOwnedStars(player, serverLevel);
        boolean stillNear = findNearestStar(player, remaining, radius) != null;
        pData.putBoolean(NEAR_STAR_TAG, stillNear);
        if (player instanceof ServerPlayer serverPlayer) {
            int baseInterval = Math.max(20, SimpleRPGRacesConfiguration.SELENITE_STAR_INTERVAL_SECONDS.get() * 20);
            int intervalTicks = fourthStar ? Math.max(40, baseInterval - 60) : baseInterval;
            int timer = pData.getInt(STAR_TIMER_TAG);
            ModMessages.sendToPlayer(serverPlayer, new SyncSeleniteStatePacket(
                    player.getUUID(), stillNear, remaining.size(),
                    Math.max(0, intervalTicks - timer), intervalTicks));
        }
    }

    public static void onTargetSet(LivingChangeTargetEvent event) {
        if (event.getNewAboutToBeSetTarget() == null) return;
        MobEffectInstance lunacy = event.getEntity().getEffect(ModEffects.STAR_LUNACY);
        if (lunacy != null && lunacy.getAmplifier() == 0) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (!event.getEntity().level().isClientSide()) {
            refreshAttributes(event.getEntity(), true);
        }
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (!event.getEntity().level().isClientSide()) {
            discardOwnedStars(event.getEntity());
            PENDING_CASTS.remove(event.getEntity().getUUID());
        }
    }

    @SubscribeEvent
    public static void onDimensionChange(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (!event.getEntity().level().isClientSide()) {
            discardOwnedStars(event.getEntity());
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onDeathClone(PlayerEvent.Clone event) {
        if (event.isWasDeath() && !event.getEntity().level().isClientSide()) {
            discardOwnedStars(event.getOriginal());
        }
    }

    // ---- Internal Helpers ----

    private static void applyStarSicknessStack(Player caster, LivingEntity victim) {
        if (victim == caster || !victim.isAlive()) return;
        if (!RaceTargetingHelper.canApplyNegativeRaceEffect(caster, victim)) return;
        if (RaceTargetingHelper.isOwnersPetOrSummon(caster, victim)) return;

        // If already in normal skyward lunacy trance, let the hit wake them instead of re-stacking
        MobEffectInstance activeLunacy = victim.getEffect(ModEffects.STAR_LUNACY);
        if (activeLunacy != null && activeLunacy.getAmplifier() == 0) {
            return;
        }

        long now = victim.level().getGameTime();
        CompoundTag vData = victim.getPersistentData();
        long lastTick = vData.getLong(VICTIM_LAST_STACK_TICK_TAG);
        if (now - lastTick < STACK_DEBOUNCE_TICKS) {
            return;
        }
        vData.putLong(VICTIM_LAST_STACK_TICK_TAG, now);

        MobEffectInstance current = victim.getEffect(ModEffects.STAR_SICKNESS);
        int gain = 1;
        if (caster.getPersistentData().getBoolean(MUT_STAR_GRAVITY)) {
            vData.putLong(VICTIM_GRAVITY_UNTIL_TAG, now + STAR_SICKNESS_DURATION_TICKS);
            if (caster.getRandom().nextFloat() < 0.35F) {
                gain = 2;
            }
        }
        int nextStacks = (current == null ? 0 : current.getAmplifier() + 1) + gain;

        if (nextStacks < MAX_STAR_SICKNESS_STACKS) {
            victim.addEffect(new MobEffectInstance(
                    ModEffects.STAR_SICKNESS, STAR_SICKNESS_DURATION_TICKS, nextStacks - 1, false, true, true));
            if (victim.level() instanceof ServerLevel sl) {
                sl.sendParticles(ParticleTypes.END_ROD,
                        victim.getX(), victim.getEyeY() + 0.1D, victim.getZ(),
                        3 + nextStacks, 0.28D, 0.25D, 0.28D, 0.025D);
            }
            return;
        }

        // 8 stacks reached -> Star Lunacy eruption!
        victim.removeEffect(ModEffects.STAR_SICKNESS);
        vData.putLong(VICTIM_LUNACY_TICK_TAG, now);

        boolean shatteredMind = caster.getPersistentData().getBoolean(MUT_SHATTERED_MIND);
        if (shatteredMind && victim.level() instanceof ServerLevel sl) {
            for (LivingEntity nearby : sl.getEntitiesOfClass(LivingEntity.class,
                    victim.getBoundingBox().inflate(3.5D),
                    e -> e != victim && isValidHomingTarget(caster, e))) {
                MobEffectInstance cur = nearby.getEffect(ModEffects.STAR_SICKNESS);
                int amp = Math.min(MAX_STAR_SICKNESS_STACKS - 2, (cur == null ? -1 : cur.getAmplifier()) + 2);
                nearby.addEffect(new MobEffectInstance(
                        ModEffects.STAR_SICKNESS, STAR_SICKNESS_DURATION_TICKS, amp, false, true, true));
            }
        }

        if (victim.level() instanceof ServerLevel sl) {
            sl.playSound(null, victim.blockPosition(),
                    SoundEvents.AMETHYST_BLOCK_RESONATE, SoundSource.PLAYERS, 1.05F, 1.25F);
            sl.playSound(null, victim.blockPosition(),
                    SoundEvents.ALLAY_AMBIENT_WITH_ITEM, SoundSource.PLAYERS, 0.85F, 0.72F);
            sl.sendParticles(ParticleTypes.END_ROD,
                    victim.getX(), victim.getY() + victim.getBbHeight() * 0.6D, victim.getZ(),
                    28, 0.55D, 0.55D, 0.55D, 0.11D);
            sl.sendParticles(ParticleTypes.ENCHANT,
                    victim.getX(), victim.getEyeY(), victim.getZ(),
                    24, 0.5D, 0.4D, 0.5D, 0.6D);
        }

        if (isBoss(victim)) {
            // Memory Lapse on bosses: burst magic damage + heavy poise break + brief visual twist
            float burst = (10.0F + Math.min(20.0F, victim.getMaxHealth() * 0.025F)) * (shatteredMind ? 1.30F : 1.0F);
            MaledictomCombatCompat.dealPoiseDamage(victim, shatteredMind ? 40.0F : 28.0F, caster);
            victim.addEffect(new MobEffectInstance(
                    ModEffects.STAR_LUNACY, BOSS_LUNACY_TWIST_TICKS, 1, false, true, true));
            caster.getPersistentData().putBoolean(INTERNAL_LUNACY_BURST_TAG, true);
            try {
                victim.hurt(caster.damageSources().indirectMagic(caster, caster), burst);
            } finally {
                caster.getPersistentData().remove(INTERNAL_LUNACY_BURST_TAG);
            }
        } else {
            // Normal mobs & players: 3s skyward trance + dramatic twisting animation
            victim.addEffect(new MobEffectInstance(
                    ModEffects.STAR_LUNACY, STAR_LUNACY_DURATION_TICKS, 0, false, true, true));
            if (victim instanceof Mob mob) {
                mob.setTarget(null);
                mob.getNavigation().stop();
            } else if (victim instanceof Player) {
                victim.addEffect(new MobEffectInstance(MobEffects.CONFUSION, 60, 0, false, true, true));
                victim.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 40, 1, false, true, true));
            }
        }
    }

    private static void spawnStarBeacon(Player player, ServerLevel level,
                                        List<SeleniteStarEntity> currentStars, int maxStars, float radius) {
        Deque<UUID> queue = OWNED_STARS.computeIfAbsent(player.getUUID(), id -> new ArrayDeque<>());
        while (currentStars.size() >= maxStars && !queue.isEmpty()) {
            UUID oldestId = queue.pollFirst();
            if (oldestId != null) {
                Entity old = level.getEntity(oldestId);
                if (old instanceof SeleniteStarEntity star && star.isAlive()) {
                    star.dissipate();
                    currentStars.remove(star);
                }
            }
        }

        SeleniteStarEntity star = SimpleracesModEntities.SELENITE_STAR.get().create(level);
        if (star == null) return;
        Vec3 behind = player.getLookAngle().multiply(1.0D, 0.0D, 1.0D);
        Vec3 offset = behind.lengthSqr() > 0.01D ? behind.normalize().scale(-0.55D) : Vec3.ZERO;
        star.setPos(player.getX() + offset.x, player.getY() + 1.05D, player.getZ() + offset.z);
        star.initializeOwner(player, radius);
        level.addFreshEntity(star);
        queue.addLast(star.getUUID());

        level.playSound(null, star.blockPosition(),
                SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 0.55F, 1.55F);
        level.sendParticles(ParticleTypes.END_ROD,
                star.getX(), star.getY(), star.getZ(), 14, 0.25D, 0.25D, 0.25D, 0.04D);
    }

    private static List<SeleniteStarEntity> getLiveOwnedStars(Player player, ServerLevel level) {
        Deque<UUID> queue = OWNED_STARS.computeIfAbsent(player.getUUID(), id -> new ArrayDeque<>());
        List<SeleniteStarEntity> live = new ArrayList<>(queue.size());
        Iterator<UUID> it = queue.iterator();
        while (it.hasNext()) {
            Entity e = level.getEntity(it.next());
            if (e instanceof SeleniteStarEntity star && star.isAlive() && !star.isRemoved()
                    && player.getUUID().equals(star.getOwnerUuid())) {
                live.add(star);
            } else {
                it.remove();
            }
        }
        return live;
    }

    @Nullable
    private static SeleniteStarEntity findNearestStar(Player player, List<SeleniteStarEntity> stars, double radius) {
        Vec3 playerCenter = player.position().add(0.0D, 1.0D, 0.0D);
        double maxDistSqr = (radius + 0.35D) * (radius + 0.35D);
        SeleniteStarEntity best = null;
        double bestDistSqr = maxDistSqr;
        for (SeleniteStarEntity star : stars) {
            double d2 = star.position().distanceToSqr(playerCenter);
            if (d2 <= bestDistSqr) {
                bestDistSqr = d2;
                best = star;
            }
        }
        return best;
    }

    @Nullable
    public static LivingEntity findLookTarget(Player player, double maxRange) {
        Vec3 eye = player.getEyePosition();
        Vec3 look = player.getLookAngle().normalize();
        AABB area = player.getBoundingBox().expandTowards(look.scale(maxRange)).inflate(5.0D);
        LivingEntity best = null;
        double bestScore = -1.0D;

        for (LivingEntity candidate : player.level().getEntitiesOfClass(LivingEntity.class, area,
                e -> isValidHomingTarget(player, e))) {
            Vec3 to = candidate.getBoundingBox().getCenter().subtract(eye);
            double dist = to.length();
            if (dist < 0.5D || dist > maxRange) continue;
            double dot = look.dot(to.normalize());
            // Allow ~20 degree cone near the crosshair
            if (dot < 0.935D) continue;

            boolean hasLos = player.hasLineOfSight(candidate);
            double hostileBonus = (candidate.getType().getCategory() == MobCategory.MONSTER || candidate instanceof Player)
                    ? 0.04D : 0.0D;
            double losBonus = hasLos ? 0.08D : -0.06D;
            double distPenalty = (dist / maxRange) * 0.06D;
            double score = dot + hostileBonus + losBonus - distPenalty;
            if (score > bestScore) {
                bestScore = score;
                best = candidate;
            }
        }
        return best;
    }

    private static boolean isValidHomingTarget(Player caster, LivingEntity candidate) {
        return candidate != caster
                && candidate.isAlive()
                && !candidate.isSpectator()
                && RaceTargetingHelper.canApplyNegativeRaceEffect(caster, candidate)
                && !RaceTargetingHelper.isOwnersPetOrSummon(caster, candidate);
    }

    private static boolean isBoss(LivingEntity entity) {
        return entity.getType().is(Tags.EntityTypes.BOSSES)
                || entity instanceof EnderDragon
                || entity instanceof WitherBoss
                || entity.getMaxHealth() >= 150.0F;
    }

    private static void clampMana(Player player) {
        if (!(player instanceof ServerPlayer serverPlayer)) return;
        MagicData magic = MagicData.getPlayerMagicData(player);
        float currentMana = magic.getMana();
        float maximumMana = (float) Math.max(0.0D, player.getAttributeValue(AttributeRegistry.MAX_MANA));
        float clampedMana = Float.isFinite(currentMana)
                ? Math.max(0.0F, Math.min(currentMana, maximumMana))
                : maximumMana;
        if (Float.compare(currentMana, clampedMana) == 0) return;
        magic.setMana(clampedMana);
        PacketDistributor.sendToPlayer(serverPlayer, new SyncManaPacket(magic));
    }

    private static boolean isSelenite(Player player) {
        return SimpleracesModVariables.getPlayerVariables(player).selenite;
    }

    private record StarCastCapture(UUID casterId, @Nullable UUID targetId, long expiresAt) {
        static final StarCastCapture NONE = new StarCastCapture(new UUID(0L, 0L), null, 0L);

        boolean active() {
            return expiresAt > 0L;
        }
    }
}
