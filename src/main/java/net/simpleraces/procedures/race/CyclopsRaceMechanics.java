package net.simpleraces.procedures.race;

import io.redspace.ironsspellbooks.api.registry.AttributeRegistry;
import io.redspace.ironsspellbooks.damage.SpellDamageSource;
import net.minecraft.core.Holder;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.entity.boss.wither.WitherBoss;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.BowItem;
import net.minecraft.world.item.CrossbowItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ProjectileWeaponItem;
import net.minecraft.world.item.TridentItem;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.NeoForgeMod;
import net.neoforged.neoforge.common.Tags;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingEntityUseItemEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.tick.EntityTickEvent;
import net.simpleraces.compat.MaledictomCombatCompat;
import net.simpleraces.compat.NtglCompat;
import net.simpleraces.configuration.SimpleRPGRacesConfiguration;
import net.simpleraces.network.ModMessages;
import net.simpleraces.network.SimpleracesModVariables;
import net.simpleraces.network.SyncCyclopsFocusPacket;
import net.simpleraces.util.AttributeCompat;
import org.jetbrains.annotations.Nullable;

import java.util.UUID;

@EventBusSubscriber
public final class CyclopsRaceMechanics {
    private static final double LOCK_RANGE = 64.0D;
    private static final int FOCUS_GRACE_TICKS = 8;
    private static final int HOMING_MAX_TICKS = 140;
    private static final double FRONT_CONE_COS = 0.35D; // ~70 deg half-angle => 140 deg front arc

    private static final UUID SPELL_POWER_PENALTY_UUID = UUID.fromString("c1c70950-7b21-4d33-a882-001122334401");
    private static final UUID MANA_REGEN_PENALTY_UUID = UUID.fromString("c1c70950-7b21-4d33-a882-001122334402");
    private static final UUID SWIM_SPEED_PENALTY_UUID = UUID.fromString("c1c70950-7b21-4d33-a882-001122334403");

    public static final String FOCUS_ACTIVE_TAG = "simpleraces_cyclops_focus_active";
    private static final String FOCUS_TICKS_TAG = "simpleraces_cyclops_focus_ticks";
    private static final String FOCUS_GRACE_UNTIL_TAG = "simpleraces_cyclops_focus_grace_until";
    private static final String FOCUS_LOCKED_TARGET_TAG = "simpleraces_cyclops_locked_target";
    private static final String CLIENT_CROSSBOW_AIM_TAG = "simpleraces_cyclops_crossbow_aim";
    private static final String CLIENT_CROSSBOW_AIM_UNTIL_TAG = "simpleraces_cyclops_crossbow_aim_until";
    private static final String BURST_TICK_TAG = "simpleraces_cyclops_burst_tick";
    private static final String BURST_TARGET_TAG = "simpleraces_cyclops_burst_target";
    private static final String LAST_SYNC_TICKS_TAG = "simpleraces_cyclops_last_sync_ticks";
    private static final String LAST_SYNC_FOCUSED_TAG = "simpleraces_cyclops_last_sync_focused";
    private static final String LAST_SYNC_TARGET_TAG = "simpleraces_cyclops_last_sync_target";

    private static final String PROJ_FOCUSED_TAG = "simpleraces_cyclops_focused";
    private static final String PROJ_NTGL_SCALED_TAG = "simpleraces_cyclops_ntgl_scaled";
    private static final String PROJ_HOMING_OWNER_TAG = "simpleraces_cyclops_homing_owner";
    private static final String PROJ_HOMING_TARGET_TAG = "simpleraces_cyclops_homing_target";
    private static final String PROJ_HOMING_TICKS_TAG = "simpleraces_cyclops_homing_ticks";
    private static final String FLANK_REFLEX_CD_TAG = "simpleraces_cyclops_flank_cd";
    public static final String VICTIM_FOCUSED_HIT_TICK = "simpleraces_cyclops_focused_hit_tick";

    public static final String MUT_SIEGE_STRIDE = "pst_cyclops_siege_stride";
    public static final String MUT_IRON_FLANK = "pst_cyclops_iron_flank";
    public static final String MUT_UNBLINKING_EYE = "pst_cyclops_unblinking_eye";
    public static final String MUT_SUNDER_SHOT = "pst_cyclops_sunder_shot";
    public static final String MUT_MAGEBREAKER_BOLT = "pst_cyclops_magebreaker_bolt";
    private static final String CHAIN_UNTIL = "simpleraces_cyclops_chain_until";
    public static final String MUT_CHAIN_LOCK = "pst_cyclops_chain_lock";

    private CyclopsRaceMechanics() {}

    public static void applyTick(Player player, Level level) {
        if (level.isClientSide() || !(level instanceof ServerLevel)) {
            return;
        }
        refreshAttributes(player, false);

        // Accelerate NTGL firearm reload (~33% faster, or every tick on 2 of 3 ticks with Unblinking Eye)
        boolean unblinking = player.getPersistentData().getBoolean(MUT_UNBLINKING_EYE);
        if (player.tickCount % 2 == 0 || (unblinking && player.tickCount % 3 == 0)) {
            NtglCompat.accelerateReload(player);
        }

        CompoundTag data = player.getPersistentData();
        long now = level.getGameTime();
        int maxFocusTicks = getMaxFocusTicks(player);

        // Expire stale client crossbow aim if heartbeat stopped
        if (data.getBoolean(CLIENT_CROSSBOW_AIM_TAG) && now > data.getLong(CLIENT_CROSSBOW_AIM_UNTIL_TAG)) {
            data.putBoolean(CLIENT_CROSSBOW_AIM_TAG, false);
        }

        boolean aiming = isActivelyAiming(player, data);
        int ticks = data.getInt(FOCUS_TICKS_TAG);
        // A volley grants one opening boost, even if several projectiles hit together.
        if (data.contains(CHAIN_UNTIL)) {
            if (!data.getBoolean(MUT_CHAIN_LOCK) || now >= data.getLong(CHAIN_UNTIL)) {
                data.remove(CHAIN_UNTIL);
            } else if (aiming) {
                ticks = Math.max(ticks, maxFocusTicks / 4);
                data.remove(CHAIN_UNTIL);
            }
        }
        boolean wasFocused = ticks >= maxFocusTicks;

        if (aiming) {
            ticks = Math.min(maxFocusTicks, ticks + 1);
        } else {
            if (wasFocused) {
                data.putLong(FOCUS_GRACE_UNTIL_TAG, now + FOCUS_GRACE_TICKS);
            }
            ticks = Math.max(0, ticks - 4);
        }

        boolean focused = ticks >= maxFocusTicks;
        if (focused && !wasFocused) {
            level.playSound(null, player.blockPosition(),
                    SoundEvents.EXPERIENCE_ORB_PICKUP, SoundSource.PLAYERS, 0.75F, 0.62F);
            level.playSound(null, player.blockPosition(),
                    SoundEvents.SPYGLASS_USE, SoundSource.PLAYERS, 0.9F, 1.15F);
        }

        int lockedTargetEntityId = -1;
        if (aiming || focused || now <= data.getLong(FOCUS_GRACE_UNTIL_TAG)) {
            LivingEntity target = SeleniteRaceMechanics.findLookTarget(player, LOCK_RANGE);
            if (target != null) {
                data.putUUID(FOCUS_LOCKED_TARGET_TAG, target.getUUID());
                lockedTargetEntityId = target.getId();
            } else if (!focused && now > data.getLong(FOCUS_GRACE_UNTIL_TAG)) {
                data.remove(FOCUS_LOCKED_TARGET_TAG);
            }
        } else {
            data.remove(FOCUS_LOCKED_TARGET_TAG);
        }

        data.putInt(FOCUS_TICKS_TAG, ticks);
        data.putBoolean(FOCUS_ACTIVE_TAG, focused);

        if (player instanceof ServerPlayer serverPlayer) {
            boolean changed = data.getInt(LAST_SYNC_TICKS_TAG) != ticks
                    || data.getBoolean(LAST_SYNC_FOCUSED_TAG) != focused
                    || data.getInt(LAST_SYNC_TARGET_TAG) != lockedTargetEntityId;
            if (changed && (ticks == 0 || focused || player.tickCount % 2 == 0)) {
                data.putInt(LAST_SYNC_TICKS_TAG, ticks);
                data.putBoolean(LAST_SYNC_FOCUSED_TAG, focused);
                data.putInt(LAST_SYNC_TARGET_TAG, lockedTargetEntityId);
                ModMessages.sendToPlayer(serverPlayer,
                        new SyncCyclopsFocusPacket(player.getUUID(), ticks, maxFocusTicks, focused, lockedTargetEntityId));
            }
        }
    }

    public static boolean isHoldToAimInstantWeapon(Player player, ItemStack stack) {
        if (stack.isEmpty() || NtglCompat.isNtglWeapon(stack)) return false;
        if (player.getCooldowns().isOnCooldown(stack.getItem())) return false;
        if (stack.getItem() instanceof CrossbowItem) {
            return CrossbowItem.isCharged(stack);
        }
        if (stack.getItem() instanceof BowItem) {
            return false;
        }
        if (stack.getItem() instanceof ProjectileWeaponItem) {
            return stack.getUseDuration(player) <= 0;
        }
        return false;
    }

    public static void handleClientAimPacket(ServerPlayer player, boolean aiming, boolean releaseShot, InteractionHand hand) {
        if (!isCyclops(player)) return;
        CompoundTag data = player.getPersistentData();
        long now = player.level().getGameTime();
        ItemStack stack = player.getItemInHand(hand);

        if (aiming && isHoldToAimInstantWeapon(player, stack)) {
            data.putBoolean(CLIENT_CROSSBOW_AIM_TAG, true);
            data.putLong(CLIENT_CROSSBOW_AIM_UNTIL_TAG, now + 20L);
            return;
        }

        data.putBoolean(CLIENT_CROSSBOW_AIM_TAG, false);
        if (releaseShot && isHoldToAimInstantWeapon(player, stack)) {
            if (data.getInt(FOCUS_TICKS_TAG) >= getMaxFocusTicks(player)) {
                data.putLong(FOCUS_GRACE_UNTIL_TAG, now + FOCUS_GRACE_TICKS);
            }
            InteractionResultHolder<ItemStack> result = stack.getItem().use(player.level(), player, hand);
            if (result.getObject() != stack) {
                player.setItemInHand(hand, result.getObject());
            }
        }
    }

    /** Prevents vanilla server-side instant firing on crossbows & instant guns so Cyclops RMB hold-to-aim works cleanly. */
    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onRightClickItem(PlayerInteractEvent.RightClickItem event) {
        Player player = event.getEntity();
        if (player.level().isClientSide() || !isCyclops(player)) return;
        ItemStack stack = event.getItemStack();
        if (isHoldToAimInstantWeapon(player, stack)) {
            event.setCanceled(true);
            event.setCancellationResult(InteractionResult.CONSUME);
            CompoundTag data = player.getPersistentData();
            data.putBoolean(CLIENT_CROSSBOW_AIM_TAG, true);
            data.putLong(CLIENT_CROSSBOW_AIM_UNTIL_TAG, player.level().getGameTime() + 20L);
        }
    }

    /** Faster crossbow reloading (~33% quicker draw) for Cyclops. */
    @SubscribeEvent
    public static void onUseItemTick(LivingEntityUseItemEvent.Tick event) {
        if (!(event.getEntity() instanceof Player player) || player.level().isClientSide()) return;
        if (!isCyclops(player)) return;
        ItemStack stack = event.getItem();
        if (stack.getItem() instanceof CrossbowItem && !CrossbowItem.isCharged(stack)) {
            boolean unblinking = player.getPersistentData().getBoolean(MUT_UNBLINKING_EYE);
            if ((player.tickCount % 2 == 0 || (unblinking && player.tickCount % 3 == 0)) && event.getDuration() > 1) {
                event.setDuration(event.getDuration() - 1);
            }
        }
    }

    /** Empowers projectiles launched while One-Eyed Focus is locked. */
    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onProjectileSpawn(EntityJoinLevelEvent event) {
        if (event.getLevel().isClientSide()) return;
        Entity entity = event.getEntity();
        Player shooter = resolveRangedShooter(entity);
        if (shooter == null || !isCyclops(shooter)) return;

        // Exclude Iron's Spellbooks projectiles — Cyclops focus is strictly ranged weapons
        String className = entity.getClass().getName();
        if (className.contains("ironsspellbooks")) return;
        if (!(entity instanceof Projectile) && !NtglCompat.isNtglProjectile(entity)) return;

        CompoundTag sData = shooter.getPersistentData();
        long now = shooter.level().getGameTime();
        int maxTicks = getMaxFocusTicks(shooter);

        boolean sameTickBurst = sData.getLong(BURST_TICK_TAG) == now;
        boolean readyToConsume = sData.getInt(FOCUS_TICKS_TAG) >= maxTicks
                || now <= sData.getLong(FOCUS_GRACE_UNTIL_TAG);
        if (!sameTickBurst && !readyToConsume) {
            return;
        }

        UUID targetId = null;
        if (sameTickBurst) {
            if (sData.hasUUID(BURST_TARGET_TAG)) {
                targetId = sData.getUUID(BURST_TARGET_TAG);
            }
        } else {
            LivingEntity liveTarget = SeleniteRaceMechanics.findLookTarget(shooter, LOCK_RANGE);
            if (liveTarget != null) {
                targetId = liveTarget.getUUID();
            } else if (sData.hasUUID(FOCUS_LOCKED_TARGET_TAG)) {
                targetId = sData.getUUID(FOCUS_LOCKED_TARGET_TAG);
            }

            // Consume focus & open single-tick burst window (for Multishot / shotgun pellets)
            sData.putInt(FOCUS_TICKS_TAG, 0);
            sData.putBoolean(FOCUS_ACTIVE_TAG, false);
            sData.putLong(FOCUS_GRACE_UNTIL_TAG, 0L);
            sData.putLong(BURST_TICK_TAG, now);
            if (targetId != null) {
                sData.putUUID(BURST_TARGET_TAG, targetId);
            } else {
                sData.remove(BURST_TARGET_TAG);
            }

            if (shooter instanceof ServerPlayer sp) {
                sData.putInt(LAST_SYNC_TICKS_TAG, 0);
                sData.putBoolean(LAST_SYNC_FOCUSED_TAG, false);
                sData.putInt(LAST_SYNC_TARGET_TAG, -1);
                ModMessages.sendToPlayer(sp, new SyncCyclopsFocusPacket(sp.getUUID(), 0, maxTicks, false, -1));
            }

            shooter.level().playSound(null, shooter.blockPosition(),
                    SoundEvents.TRIDENT_THUNDER.value(), SoundSource.PLAYERS, 0.55F, 1.65F);
            if (sData.getBoolean(MUT_SIEGE_STRIDE)) {
                shooter.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 60, 0, false, true, true));
            }
        }

        CompoundTag pData = entity.getPersistentData();
        pData.putBoolean(PROJ_FOCUSED_TAG, true);
        pData.putUUID(PROJ_HOMING_OWNER_TAG, shooter.getUUID());
        if (targetId != null) {
            pData.putUUID(PROJ_HOMING_TARGET_TAG, targetId);
        }
        pData.putInt(PROJ_HOMING_TICKS_TAG, HOMING_MAX_TICKS);

        // Accelerate projectile speed (capped safely to prevent wall/mob tunneling)
        double velMult = SimpleRPGRacesConfiguration.CYCLOPS_FOCUS_VELOCITY_MULTIPLIER.get();
        boolean isNtgl = NtglCompat.isNtglProjectile(entity);
        Vec3 vel = entity.getDeltaMovement();
        double speed = vel.length();
        if (speed > 0.05D) {
            double effectiveMult = isNtgl ? Math.min(velMult, 1.35D) : velMult;
            double newSpeed = Math.min(isNtgl ? 8.0D : 5.4D, speed * effectiveMult);
            entity.setDeltaMovement(vel.normalize().scale(newSpeed));
            entity.hurtMarked = true;
        }
        if (entity instanceof AbstractArrow arrow) {
            arrow.setCritArrow(true);
        }
        if (isNtgl) {
            float dmgMult = SimpleRPGRacesConfiguration.CYCLOPS_FOCUS_DAMAGE_MULTIPLIER.get().floatValue();
            if (NtglCompat.scaleProjectileDamage(entity, dmgMult)) {
                pData.putBoolean(PROJ_NTGL_SCALED_TAG, true);
            }
        }
    }

    /** Smart homing steering for focused Cyclops shots. */
    @SubscribeEvent
    public static void onProjectileTick(EntityTickEvent.Post event) {
        Entity entity = event.getEntity();
        if (entity.level().isClientSide() || (!(entity instanceof Projectile) && !NtglCompat.isNtglProjectile(entity))) return;
        CompoundTag data = entity.getPersistentData();
        if (!data.hasUUID(PROJ_HOMING_OWNER_TAG)) return;

        int remaining = data.getInt(PROJ_HOMING_TICKS_TAG);
        if (remaining <= 0 || entity.onGround() || !entity.isAlive()
                || (entity instanceof AbstractArrow arrow && arrow.tickCount > 2 && arrow.getDeltaMovement().lengthSqr() < 0.01D)) {
            data.remove(PROJ_HOMING_OWNER_TAG);
            return;
        }
        data.putInt(PROJ_HOMING_TICKS_TAG, remaining - 1);

        if (!(entity.level() instanceof ServerLevel serverLevel)) return;
        Player shooter = serverLevel.getPlayerByUUID(data.getUUID(PROJ_HOMING_OWNER_TAG));
        if (shooter == null) {
            data.remove(PROJ_HOMING_OWNER_TAG);
            return;
        }

        Vec3 vel = entity.getDeltaMovement();
        double speed = vel.length();
        if (speed < 0.15D) return;

        LivingEntity target = resolveHomingTarget(entity, shooter, serverLevel, data);
        if (target != null) {
            Vec3 pos = entity.position();
            Vec3 targetCenter = target.getBoundingBox().getCenter();
            double dist = pos.distanceTo(targetCenter);
            if (dist >= 0.3D) {
                double tti = Math.min(6.0D, dist / Math.max(0.6D, speed));
                Vec3 predicted = targetCenter.add(target.getDeltaMovement().scale(tti * 0.55D));
                Vec3 desiredDir = predicted.subtract(pos).normalize();

                // Mild obstacle clearance
                Vec3 lookAhead = pos.add(desiredDir.scale(Math.min(2.0D, dist * 0.65D)));
                HitResult hit = serverLevel.clip(new ClipContext(
                        pos, lookAhead, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, entity));
                if (hit.getType() == HitResult.Type.BLOCK && dist > 2.0D) {
                    desiredDir = desiredDir.add(0.0D, 0.45D, 0.0D).normalize();
                }

                double turnRate = dist < 6.0D ? 0.48D : 0.30D;
                Vec3 newVel = vel.normalize().lerp(desiredDir, turnRate).normalize().scale(speed);
                entity.setDeltaMovement(newVel);

                double horiz = Math.sqrt(newVel.x * newVel.x + newVel.z * newVel.z);
                entity.setYRot((float) (Mth.atan2(newVel.x, newVel.z) * (180.0D / Math.PI)));
                entity.setXRot((float) (Mth.atan2(newVel.y, horiz) * (180.0D / Math.PI)));
                entity.hurtMarked = true;
            }
        }

        // Golden streak trail for focused shots
        serverLevel.sendParticles(ParticleTypes.CRIT,
                entity.getX(), entity.getY(), entity.getZ(), 1, 0.02D, 0.02D, 0.02D, 0.01D);
    }

    /** Applies focused shot bonus damage + stun, AND handles Cyclops flank/backstab vulnerability & sensitive eye. */
    @SubscribeEvent
    public static void onLivingDamagePre(LivingDamageEvent.Pre event) {
        LivingEntity victim = event.getEntity();
        if (victim.level().isClientSide()) return;

        // 1. Focused shot impact: bonus damage + stun + heavy Poise damage + mutations
        Entity direct = event.getSource().getDirectEntity();
        if (direct != null && direct.getPersistentData().getBoolean(PROJ_FOCUSED_TAG)
                && event.getSource().getEntity() instanceof Player shooter
                && RaceTargetingHelper.canApplyNegativeRaceEffect(shooter, victim)) {
            victim.getPersistentData().putLong(VICTIM_FOCUSED_HIT_TICK, victim.level().getGameTime());
            float dmg = event.getNewDamage();
            if (!direct.getPersistentData().getBoolean(PROJ_NTGL_SCALED_TAG)) {
                dmg *= SimpleRPGRacesConfiguration.CYCLOPS_FOCUS_DAMAGE_MULTIPLIER.get().floatValue();
            }
            CompoundTag sData = shooter.getPersistentData();
            if (dmg > 0 && sData.getBoolean(MUT_CHAIN_LOCK) && isCyclops(shooter)) {
                sData.putLong(CHAIN_UNTIL, shooter.level().getGameTime() + 80L);
            }
            // Sunder Shot mutation: +20% vs high-health (>85%) targets
            if (sData.getBoolean(MUT_SUNDER_SHOT) && victim.getHealth() >= victim.getMaxHealth() * 0.85F) {
                dmg *= 1.20F;
            }
            // Magebreaker Bolt mutation: +18% vs buffed targets + dispel one random beneficial effect
            if (sData.getBoolean(MUT_MAGEBREAKER_BOLT)) {
                MobEffectInstance toStrip = null;
                for (MobEffectInstance eff : victim.getActiveEffects()) {
                    if (eff.getEffect().value().isBeneficial()) {
                        toStrip = eff;
                        break;
                    }
                }
                if (toStrip != null) {
                    dmg *= 1.18F;
                    victim.removeEffect(toStrip.getEffect());
                }
            }
            event.setNewDamage(dmg);
            applyFocusedShotStun(shooter, victim);
        }

        // 2. Cyclops defender weaknesses: flank/backstab (+30%) & sensitive single eye (frontal hit breaks focus)
        if (victim instanceof Player cyclops && isCyclops(cyclops) && event.getNewDamage() > 0.0F) {
            Vec3 srcPos = resolveAttackOrigin(event.getSource());
            if (srcPos != null) {
                Vec3 lookHoriz = new Vec3(cyclops.getLookAngle().x, 0.0D, cyclops.getLookAngle().z);
                Vec3 toSource = new Vec3(srcPos.x - cyclops.getX(), 0.0D, srcPos.z - cyclops.getZ());
                if (lookHoriz.lengthSqr() > 1.0E-4D && toSource.lengthSqr() > 1.0E-4D) {
                    double dot = lookHoriz.normalize().dot(toSource.normalize());
                    if (dot < FRONT_CONE_COS) {
                        // Flank or backstab! +30% incoming damage
                        float flankMult = SimpleRPGRacesConfiguration.CYCLOPS_FLANK_DAMAGE_MULTIPLIER.get().floatValue();
                        float newDmg = event.getNewDamage() * flankMult;
                        CompoundTag cData = cyclops.getPersistentData();
                        long now = cyclops.level().getGameTime();
                        // Iron Flank mutation: every 10s reduces flank hit by 20%, knocks back & slows attacker
                        if (cData.getBoolean(MUT_IRON_FLANK) && now >= cData.getLong(FLANK_REFLEX_CD_TAG)) {
                            cData.putLong(FLANK_REFLEX_CD_TAG, now + 10L * 20L);
                            newDmg *= 0.80F;
                            if (event.getSource().getEntity() instanceof LivingEntity attacker
                                    && RaceTargetingHelper.canApplyNegativeRaceEffect(cyclops, attacker)) {
                                Vec3 away = attacker.position().subtract(cyclops.position());
                                Vec3 flat = new Vec3(away.x, 0.0D, away.z);
                                if (flat.lengthSqr() > 1.0E-4D) {
                                    Vec3 push = flat.normalize().scale(0.65D);
                                    attacker.setDeltaMovement(attacker.getDeltaMovement().add(push.x, 0.25D, push.z));
                                    attacker.hurtMarked = true;
                                }
                                attacker.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 50, 1, false, true, true));
                            }
                        }
                        event.setNewDamage(newDmg);
                        if (cyclops.level() instanceof ServerLevel sl) {
                            sl.sendParticles(ParticleTypes.DAMAGE_INDICATOR,
                                    cyclops.getX(), cyclops.getY() + 1.1D, cyclops.getZ(),
                                    4, 0.25D, 0.25D, 0.25D, 0.05D);
                        }
                    } else if (!(event.getSource() instanceof SpellDamageSource)) {
                        // Direct frontal hit to the single eye breaks current One-Eyed Focus!
                        breakFocus(cyclops);
                    }
                }
            }
        }
    }

    private static void applyFocusedShotStun(Player shooter, LivingEntity victim) {
        if (victim.level() instanceof ServerLevel sl) {
            sl.playSound(null, victim.blockPosition(),
                    SoundEvents.ANVIL_LAND, SoundSource.PLAYERS, 0.45F, 0.72F);
            sl.sendParticles(ParticleTypes.CRIT,
                    victim.getX(), victim.getEyeY(), victim.getZ(),
                    16, 0.35D, 0.35D, 0.35D, 0.14D);
            sl.sendParticles(ParticleTypes.FLASH,
                    victim.getX(), victim.getEyeY(), victim.getZ(),
                    1, 0.0D, 0.0D, 0.0D, 0.0D);
        }

        boolean sunder = shooter.getPersistentData().getBoolean(MUT_SUNDER_SHOT);
        boolean magebreaker = shooter.getPersistentData().getBoolean(MUT_MAGEBREAKER_BOLT);
        int extraStun = magebreaker ? 15 : 0;
        float extraPoise = sunder ? 18.0F : 0.0F;

        if (magebreaker) {
            victim.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 120, 1, false, true, true));
            victim.addEffect(new MobEffectInstance(MobEffects.GLOWING, 120, 0, false, true, true));
        }

        if (isBoss(victim)) {
            victim.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 25 + extraStun, 1, false, true, true));
            MaledictomCombatCompat.dealPoiseDamage(victim, 45.0F + extraPoise, shooter);
        } else if (victim instanceof Mob mob) {
            mob.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 35 + extraStun, 5, false, true, true));
            mob.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 40 + extraStun, 1, false, true, true));
            mob.getNavigation().stop();
            mob.setDeltaMovement(mob.getDeltaMovement().multiply(0.15D, 0.5D, 0.15D));
            MaledictomCombatCompat.dealPoiseDamage(mob, 40.0F + extraPoise, shooter);
        } else {
            victim.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 30 + extraStun, 3, false, true, true));
            victim.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 30 + extraStun, 0, false, true, true));
            victim.addEffect(new MobEffectInstance(MobEffects.DIG_SLOWDOWN, 30, 1, false, true, true));
        }
    }

    private static void breakFocus(Player cyclops) {
        CompoundTag data = cyclops.getPersistentData();
        int current = data.getInt(FOCUS_TICKS_TAG);
        if (current <= 0 && !data.getBoolean(FOCUS_ACTIVE_TAG)) return;
        int retained = data.getBoolean(MUT_UNBLINKING_EYE) ? current / 2 : 0;
        data.putInt(FOCUS_TICKS_TAG, retained);
        data.putBoolean(FOCUS_ACTIVE_TAG, false);
        data.putLong(FOCUS_GRACE_UNTIL_TAG, 0L);
        if (retained == 0) {
            data.remove(FOCUS_LOCKED_TARGET_TAG);
        }
        cyclops.level().playSound(null, cyclops.blockPosition(),
                SoundEvents.SHIELD_BREAK, SoundSource.PLAYERS, 0.55F, 1.35F);
        if (cyclops instanceof ServerPlayer sp) {
            int maxTicks = getMaxFocusTicks(cyclops);
            data.putInt(LAST_SYNC_TICKS_TAG, retained);
            data.putBoolean(LAST_SYNC_FOCUSED_TAG, false);
            data.putInt(LAST_SYNC_TARGET_TAG, -1);
            ModMessages.sendToPlayer(sp, new SyncCyclopsFocusPacket(sp.getUUID(), retained, maxTicks, false, -1));
        }
    }

    // ---- Attributes & Lifecycle ----

    public static void refreshAttributes(Player player, boolean force) {
        boolean cyclops = isCyclops(player);
        double spellPenalty = cyclops ? SimpleRPGRacesConfiguration.CYCLOPS_MAGIC_PENALTY.get() : 0.0D;
        double manaRegenPenalty = cyclops ? -0.25D : 0.0D;
        double swimPenalty = cyclops ? SimpleRPGRacesConfiguration.CYCLOPS_SWIM_SPEED_PENALTY.get() : 0.0D;

        syncModifier(player, AttributeRegistry.SPELL_POWER, SPELL_POWER_PENALTY_UUID, spellPenalty, force);
        syncModifier(player, AttributeRegistry.MANA_REGEN, MANA_REGEN_PENALTY_UUID, manaRegenPenalty, force);
        syncModifier(player, NeoForgeMod.SWIM_SPEED, SWIM_SPEED_PENALTY_UUID, swimPenalty, force);
    }

    public static void clear(Player player) {
        CompoundTag data = player.getPersistentData();
        data.remove(CHAIN_UNTIL);
        data.remove(FOCUS_ACTIVE_TAG);
        data.remove(FOCUS_TICKS_TAG);
        data.remove(FOCUS_GRACE_UNTIL_TAG);
        data.remove(FOCUS_LOCKED_TARGET_TAG);
        data.remove(CLIENT_CROSSBOW_AIM_TAG);
        data.remove(CLIENT_CROSSBOW_AIM_UNTIL_TAG);
        data.remove(BURST_TICK_TAG);
        data.remove(BURST_TARGET_TAG);
        data.remove(LAST_SYNC_TICKS_TAG);
        data.remove(LAST_SYNC_FOCUSED_TAG);
        data.remove(LAST_SYNC_TARGET_TAG);
        removeModifier(player, AttributeRegistry.SPELL_POWER, SPELL_POWER_PENALTY_UUID);
        removeModifier(player, AttributeRegistry.MANA_REGEN, MANA_REGEN_PENALTY_UUID);
        removeModifier(player, NeoForgeMod.SWIM_SPEED, SWIM_SPEED_PENALTY_UUID);
        if (player instanceof ServerPlayer sp) {
            ModMessages.sendToPlayer(sp, new SyncCyclopsFocusPacket(sp.getUUID(), 0, getMaxFocusTicks(), false, -1));
        }
    }

    @SubscribeEvent
    public static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (!event.getEntity().level().isClientSide()) {
            refreshAttributes(event.getEntity(), true);
        }
    }

    // ---- Internal Helpers ----

    private static boolean isActivelyAiming(Player player, CompoundTag data) {
        if (!player.isAlive() || player.isSpectator()) return false;
        if (data.getBoolean(CLIENT_CROSSBOW_AIM_TAG)) {
            if (isHoldToAimInstantWeapon(player, player.getMainHandItem())
                    || isHoldToAimInstantWeapon(player, player.getOffhandItem())) {
                return true;
            }
        }
        if (player.isUsingItem()) {
            ItemStack used = player.getUseItem();
            if (used.getItem() instanceof BowItem
                    || used.getItem() instanceof TridentItem
                    || (used.getItem() instanceof ProjectileWeaponItem && !(used.getItem() instanceof CrossbowItem))) {
                return true;
            }
        }
        return NtglCompat.isAiming(player)
                && (NtglCompat.isNtglWeapon(player.getMainHandItem()) || NtglCompat.isNtglWeapon(player.getOffhandItem()));
    }

    @Nullable
    private static Player resolveRangedShooter(Entity entity) {
        if (entity instanceof Projectile projectile && projectile.getOwner() instanceof Player p) {
            return p;
        }
        Entity ntglOwner = NtglCompat.getProjectileShooter(entity);
        return ntglOwner instanceof Player p ? p : null;
    }

    @Nullable
    private static LivingEntity resolveHomingTarget(Entity projectile, Player shooter,
                                                    ServerLevel level, CompoundTag data) {
        if (data.hasUUID(PROJ_HOMING_TARGET_TAG)) {
            Entity existing = level.getEntity(data.getUUID(PROJ_HOMING_TARGET_TAG));
            if (existing instanceof LivingEntity living && living.isAlive() && !living.isSpectator()
                    && living != shooter
                    && RaceTargetingHelper.canApplyNegativeRaceEffect(shooter, living)
                    && !RaceTargetingHelper.isOwnersPetOrSummon(shooter, living)
                    && living.distanceToSqr(projectile) <= 68.0D * 68.0D) {
                return living;
            }
        }
        // Subtle cone retarget if locked mob died mid-flight
        Vec3 pos = projectile.position();
        Vec3 dir = projectile.getDeltaMovement().normalize();
        AABB box = projectile.getBoundingBox().inflate(7.5D);
        LivingEntity best = null;
        double bestScore = Double.MAX_VALUE;
        for (LivingEntity cand : level.getEntitiesOfClass(LivingEntity.class, box,
                e -> e != shooter && e.isAlive() && !e.isSpectator()
                        && RaceTargetingHelper.canApplyNegativeRaceEffect(shooter, e)
                        && !RaceTargetingHelper.isOwnersPetOrSummon(shooter, e))) {
            Vec3 to = cand.getBoundingBox().getCenter().subtract(pos);
            double d = to.length();
            if (d < 0.25D || d > 8.0D) continue;
            double dot = dir.dot(to.normalize());
            if (dot < 0.5D) continue;
            double score = d * (1.3D - dot);
            if (score < bestScore) {
                bestScore = score;
                best = cand;
            }
        }
        if (best != null) {
            data.putUUID(PROJ_HOMING_TARGET_TAG, best.getUUID());
        }
        return best;
    }

    @Nullable
    private static Vec3 resolveAttackOrigin(net.minecraft.world.damagesource.DamageSource source) {
        if (source.getDirectEntity() != null) {
            return source.getDirectEntity().position();
        }
        if (source.getEntity() != null) {
            return source.getEntity().position();
        }
        return source.getSourcePosition();
    }

    private static int getMaxFocusTicks(Player player) {
        int base = Math.max(10, (int) Math.round(SimpleRPGRacesConfiguration.CYCLOPS_FOCUS_SECONDS.get() * 20.0D));
        return player.getPersistentData().getBoolean(MUT_SIEGE_STRIDE)
                ? Math.max(10, (int) Math.round(base * 0.80D))
                : base;
    }

    private static int getMaxFocusTicks() {
        return Math.max(10, (int) Math.round(SimpleRPGRacesConfiguration.CYCLOPS_FOCUS_SECONDS.get() * 20.0D));
    }

    private static boolean isBoss(LivingEntity entity) {
        return entity.getType().is(Tags.EntityTypes.BOSSES)
                || entity instanceof EnderDragon
                || entity instanceof WitherBoss
                || entity.getMaxHealth() >= 150.0F;
    }

    private static void syncModifier(Player player, Holder<Attribute> attr, UUID id, double amount, boolean force) {
        AttributeInstance inst = player.getAttribute(attr);
        if (inst == null) return;
        AttributeModifier current = inst.getModifier(AttributeCompat.id(id));
        if (!force && ((Math.abs(amount) < 1.0E-4D && current == null)
                || (Math.abs(amount) >= 1.0E-4D && current != null && Math.abs(current.amount() - amount) < 1.0E-4D))) {
            return;
        }
        inst.removeModifier(AttributeCompat.id(id));
        if (Math.abs(amount) >= 1.0E-4D) {
            inst.addTransientModifier(new AttributeModifier(
                    AttributeCompat.id(id), amount, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
        }
    }

    private static void removeModifier(Player player, Holder<Attribute> attr, UUID id) {
        AttributeInstance inst = player.getAttribute(attr);
        if (inst != null) {
            inst.removeModifier(AttributeCompat.id(id));
        }
    }

    public static boolean isCyclops(Player player) {
        return SimpleracesModVariables.getPlayerVariables(player).cyclops;
    }
}
