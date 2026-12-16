package net.simpleraces.procedures.race;

import io.redspace.ironsspellbooks.api.events.SpellDamageEvent;
import io.redspace.ironsspellbooks.api.events.SpellOnCastEvent;
import io.redspace.ironsspellbooks.api.events.SpellPreCastEvent;
import io.redspace.ironsspellbooks.api.item.weapons.MagicSwordItem;
import io.redspace.ironsspellbooks.api.magic.MagicData;
import io.redspace.ironsspellbooks.api.registry.AttributeRegistry;
import io.redspace.ironsspellbooks.damage.SpellDamageSource;
import io.redspace.ironsspellbooks.network.SyncManaPacket;
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.Holder;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.EntityTypeTags;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.simpleraces.SimpleracesMod;
import net.simpleraces.network.SimpleracesModVariables;
import net.simpleraces.util.AttributeCompat;

import java.util.ArrayDeque;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

@EventBusSubscriber
public final class WarlockRaceMechanics {
    public static final int MAX_SOULS = 6;
    public static final int KILLS_PER_SOUL = 6;
    public static final int SOUL_LIFETIME_TICKS = 66 * 20;
    public static final int HARVEST_WINDOW_TICKS = 333;
    public static final int PENALTY_TICKS = 333;

    private static final double SOUL_MANA_REGEN = 0.0666;
    private static final double SOUL_MAX_MANA = 0.0666;
    private static final double SOUL_CAST_SPEED = 0.03666;
    private static final double SOUL_MAGIC_MELEE = 0.0366;
    private static final double MISSING_SOUL_POWER = -0.0333;
    private static final String EMPOWERED_SPELL = "simpleraces_warlock_empowered_spell";
    private static final String EMPOWERED_UNTIL = "simpleraces_warlock_empowered_until";
    private static final String EMPOWERED_RADIUS_USED = "simpleraces_warlock_radius_used";
    private static final String PROTECTED_CAST = "simpleraces_warlock_protected_cast";
    private static final String INTERNAL_SPLASH = "simpleraces_warlock_internal_splash";
    private static final String ATTRIBUTE_SIGNATURE = "simpleraces_warlock_attr_signature";
    private static final String CAST_SEQUENCE = "simpleraces_warlock_cast_sequence";
    private static final String CAST_GENERATION = "simpleraces_warlock_cast_generation";
    private static final String LAST_RADIUS_CAST = "simpleraces_warlock_last_radius_cast";
    private static final String ENTITY_CAST_ID = "simpleraces_warlock_harvest_cast";
    private static final String ENTITY_CAST_GENERATION = "simpleraces_warlock_harvest_generation";
    private static final String ENTITY_CAST_OWNER = "simpleraces_warlock_harvest_owner";
    private static final String ENTITY_CAST_EXPIRES = "simpleraces_warlock_harvest_expires";
    private static final String ENTITY_CAST_SPELL = "simpleraces_warlock_harvest_spell";
    private static final int HARVEST_DAMAGE_WINDOW_TICKS = 400;

    private static final Map<UUID, CastCapture> PENDING_CASTS = new ConcurrentHashMap<>();
    private static final ThreadLocal<ArrayDeque<CastCapture>> ACTIVE_CASTS =
            ThreadLocal.withInitial(ArrayDeque::new);

    private static final UUID BLOOD_POWER = UUID.fromString("16a1c888-1d11-4adc-b210-430802aa6601");
    private static final UUID ELDRITCH_POWER = UUID.fromString("16a1c888-1d11-4adc-b210-430802aa6602");
    private static final UUID MAX_MANA = UUID.fromString("16a1c888-1d11-4adc-b210-430802aa6603");
    private static final UUID MANA_REGEN = UUID.fromString("16a1c888-1d11-4adc-b210-430802aa6604");
    private static final UUID CAST_SPEED = UUID.fromString("16a1c888-1d11-4adc-b210-430802aa6605");
    private static final UUID SPELL_POWER = UUID.fromString("16a1c888-1d11-4adc-b210-430802aa6606");
    private static final UUID PENALTY_REGEN = UUID.fromString("16a1c888-1d11-4adc-b210-430802aa6607");
    private static final UUID PENALTY_POWER = UUID.fromString("16a1c888-1d11-4adc-b210-430802aa6608");
    private static final UUID PENALTY_CAST = UUID.fromString("16a1c888-1d11-4adc-b210-430802aa6609");

    private WarlockRaceMechanics() {}

    public static void applyTick(Player player, SimpleracesModVariables.PlayerVariables vars) {
        if (player.level().isClientSide()) return;
        long now = player.level().getGameTime();
        boolean changed = false;

        if (vars.warlockSouls > 0 && vars.warlockSouls < MAX_SOULS && now >= vars.warlockSoulExpiresAt) {
            vars.warlockSouls = 0;
            vars.warlockSoulExpiresAt = 0;
            changed = true;
        }
        if (vars.warlockSouls == MAX_SOULS && now >= vars.warlockHarvestDeadline) {
            failHarvest(player, vars, now);
            changed = true;
        }
        if (player.getPersistentData().getBoolean(PROTECTED_CAST)
                && !MagicData.getPlayerMagicData(player).isCasting()) {
            player.getPersistentData().remove(PROTECTED_CAST);
        }
        PENDING_CASTS.computeIfPresent(player.getUUID(), (uuid, cast) ->
                cast.expiresAt() < now ? null : cast);
        refreshAttributes(player, changed);
        clampMana(player);
        if (changed) vars.syncPlayerVariables(player);
    }

    @SubscribeEvent
    public static void restoreAttributesOnLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (!event.getEntity().level().isClientSide()) {
            refreshAttributes(event.getEntity(), true);
        }
    }

    @SubscribeEvent
    public static void onKill(LivingDeathEvent event) {
        if (event.getEntity().level().isClientSide()) return;
        Player killer = RaceTargetingHelper.findResponsiblePlayer(event.getSource().getEntity());
        if (!(killer instanceof ServerPlayer) || !isWarlock(killer)
                || RaceTargetingHelper.isOwnersPetOrSummon(killer, event.getEntity())
                || !isEnemy(event.getEntity())) return;

        var vars = SimpleracesModVariables.getPlayerVariables(killer);
        if (vars.warlockSouls >= MAX_SOULS) return;
        vars.warlockKillProgress++;
        if (vars.warlockKillProgress >= KILLS_PER_SOUL) {
            vars.warlockKillProgress = 0;
            vars.warlockSouls++;
            long now = killer.level().getGameTime();
            vars.warlockSoulExpiresAt = now + SOUL_LIFETIME_TICKS;
            if (vars.warlockSouls == MAX_SOULS) {
                vars.warlockHarvestDeadline = now + HARVEST_WINDOW_TICKS;
                killer.level().playSound(null, killer.blockPosition(), SoundEvents.WITHER_SPAWN, SoundSource.PLAYERS, .55f, 1.35f);
                if (killer.level() instanceof ServerLevel level) level.sendParticles(ParticleTypes.SOUL_FIRE_FLAME,
                        killer.getX(), killer.getY() + 1, killer.getZ(), 35, .5, .8, .5, .04);
            }
            refreshAttributes(killer, true);
        }
        vars.syncPlayerVariables(killer);
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void resetSoulsOnDeath(PlayerEvent.Clone event) {
        if (!event.isWasDeath() || event.getEntity().level().isClientSide()) return;
        var vars = SimpleracesModVariables.getPlayerVariables(event.getEntity());
        vars.warlockKillProgress = vars.warlockSouls = 0;
        vars.warlockSoulExpiresAt = vars.warlockHarvestDeadline = vars.warlockPenaltyUntil = 0;
        invalidateCastState(event.getEntity());
        vars.syncPlayerVariables(event.getEntity());
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void protectHarvestCast(SpellPreCastEvent event) {
        Player player = event.getEntity();
        if (!player.level().isClientSide() && isHarvestReady(player)) {
            player.getPersistentData().putBoolean(PROTECTED_CAST, true);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onSpellCast(SpellOnCastEvent event) {
        Player player = event.getEntity();
        if (player.level().isClientSide()) return;
        if (!isWarlock(player)) return;

        var data = player.getPersistentData();
        long castId = data.getLong(CAST_SEQUENCE) + 1L;
        if (castId <= 0L) castId = 1L;
        data.putLong(CAST_SEQUENCE, castId);
        boolean empowered = isHarvestReady(player);
        long expiresAt = player.level().getGameTime() + HARVEST_DAMAGE_WINDOW_TICKS;
        PENDING_CASTS.put(player.getUUID(), new CastCapture(player.getUUID(), castId,
                data.getLong(CAST_GENERATION), event.getSpellId(), empowered, expiresAt));
        if (!empowered) return;

        var vars = SimpleracesModVariables.getPlayerVariables(player);
        float manaBeforeCast = MagicData.getPlayerMagicData(player).getMana();
        data.putBoolean(PROTECTED_CAST, true);
        consumeSouls(vars);
        refreshAttributes(player, true);
        vars.syncPlayerVariables(player);

        if (player instanceof ServerPlayer serverPlayer) {
            SimpleracesMod.queueServerWork(1, () -> {
                var magic = MagicData.getPlayerMagicData(serverPlayer);
                float maximumMana = (float) Math.max(0.0,
                        serverPlayer.getAttributeValue(AttributeRegistry.MAX_MANA));
                float restoredMana = Float.isFinite(manaBeforeCast)
                        ? Math.max(0.0F, Math.min(manaBeforeCast, maximumMana))
                        : maximumMana;
                magic.setMana(restoredMana);
                PacketDistributor.sendToPlayer(serverPlayer, new SyncManaPacket(magic));
                magic.getPlayerCooldowns().removeCooldown(event.getSpellId());
                magic.getPlayerCooldowns().syncToPlayer(serverPlayer);
                serverPlayer.level().playSound(null, serverPlayer.blockPosition(),
                        SoundEvents.SOUL_ESCAPE.value(), SoundSource.PLAYERS, 1.0F, 0.8F);
                serverPlayer.displayClientMessage(
                        Component.translatable("message.simpleraces.warlock.harvest_success")
                                .withStyle(ChatFormatting.GOLD), true);
            });
        }
    }

    @SubscribeEvent
    public static void onSpellDamage(SpellDamageEvent event) {
        if (event.getEntity().level().isClientSide()) return;
        Player caster = RaceTargetingHelper.findResponsiblePlayer(event.getSpellDamageSource().getEntity());
        if (caster == null) return;

        if (event.getEntity() instanceof Player victim && isWarlock(victim)
                && "holy".equals(event.getSpellDamageSource().spell().getSchoolType().getId().getPath())) {
            event.setAmount(event.getAmount() * 1.333f);
        }
        if (!caster.isAlive() || !isWarlock(caster)
                || caster.getPersistentData().getBoolean(INTERNAL_SPLASH)) return;
        String spellId = event.getSpellDamageSource().spell().getSpellId();
        long castId = findEmpoweredCastId(caster, event.getSpellDamageSource().getDirectEntity(), spellId);
        if (castId < 0L) return;

        // Souls are consumed at cast time, so the ordinary 19.98% no-soul penalty
        // is already active when delayed projectiles land. Compensate it here so
        // the Harvest is a real +20% compared with casting at six souls.
        event.setAmount(event.getAmount() * (float) (1.20 / (1.0 + MAX_SOULS * MISSING_SOUL_POWER)));
        if (caster.getPersistentData().getLong(LAST_RADIUS_CAST) != castId) {
            caster.getPersistentData().putLong(LAST_RADIUS_CAST, castId);
            LivingEntity primary = event.getEntity();
            float splashDamage = event.getAmount();
            List<LivingEntity> extra = primary.level().getEntitiesOfClass(LivingEntity.class,
                    primary.getBoundingBox().inflate(2.0), e -> e != primary && e != caster && e.isAlive()
                            && RaceTargetingHelper.canApplyNegativeRaceEffect(caster, e));
            for (LivingEntity target : extra) {
                caster.getPersistentData().putBoolean(INTERNAL_SPLASH, true);
                try { target.hurt(event.getSpellDamageSource(), splashDamage); }
                finally { caster.getPersistentData().remove(INTERNAL_SPLASH); }
            }
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void preventHarvestInterruption(LivingIncomingDamageEvent event) {
        if (event.getEntity() instanceof Player player && isWarlock(player)
                && player.getPersistentData().getBoolean(PROTECTED_CAST)
                && MagicData.getPlayerMagicData(player).isCasting()) {
            MagicData.getPlayerMagicData(player).markPoisoned();
        }
    }

    @SubscribeEvent
    public static void markHarvestSpellEntity(EntityJoinLevelEvent event) {
        if (event.getLevel().isClientSide()) return;
        Entity entity = event.getEntity();
        CastCapture active = ACTIVE_CASTS.get().peek();
        if (active != null && active.empowered() && !entity.getUUID().equals(active.casterId())) {
            markEntity(entity, active);
            return;
        }

        Entity owner = immediateOwner(entity);
        if (owner == null) return;
        var ownerData = owner.getPersistentData();
        if (!ownerData.hasUUID(ENTITY_CAST_OWNER)
                || ownerData.getLong(ENTITY_CAST_EXPIRES) < entity.level().getGameTime()) return;
        var data = entity.getPersistentData();
        data.putUUID(ENTITY_CAST_OWNER, ownerData.getUUID(ENTITY_CAST_OWNER));
        data.putLong(ENTITY_CAST_ID, ownerData.getLong(ENTITY_CAST_ID));
        data.putLong(ENTITY_CAST_GENERATION, ownerData.getLong(ENTITY_CAST_GENERATION));
        data.putLong(ENTITY_CAST_EXPIRES, ownerData.getLong(ENTITY_CAST_EXPIRES));
        data.putString(ENTITY_CAST_SPELL, ownerData.getString(ENTITY_CAST_SPELL));
    }

    /** Called by the AbstractSpell mixin immediately around the synchronous onCast invocation. */
    public static void beginCastCapture(ServerPlayer player) {
        CastCapture pending = PENDING_CASTS.remove(player.getUUID());
        if (pending == null || pending.expiresAt() < player.level().getGameTime()) {
            pending = new CastCapture(player.getUUID(), -1L, -1L, "", false, 0L);
        }
        ACTIVE_CASTS.get().push(pending);
    }

    /** Balances {@link #beginCastCapture(ServerPlayer)}. */
    public static void endCastCapture() {
        ArrayDeque<CastCapture> stack = ACTIVE_CASTS.get();
        if (!stack.isEmpty()) stack.pop();
        if (stack.isEmpty()) ACTIVE_CASTS.remove();
    }

    @SubscribeEvent(priority = EventPriority.LOW)
    public static void onPhysicalDamage(LivingDamageEvent.Pre event) {
        Player attacker = RaceTargetingHelper.findResponsiblePlayer(event.getSource().getEntity());
        if (attacker == null || !isWarlock(attacker)) return;
        float amount = event.getNewDamage();
        if (!event.getEntity().getType().is(EntityTypeTags.UNDEAD)) amount *= .934f;
        if (!(event.getSource() instanceof SpellDamageSource)
                && event.getSource().getDirectEntity() == attacker
                && attacker.getMainHandItem().getItem() instanceof MagicSwordItem) {
            amount *= (float) (1.0 + SimpleracesModVariables.getPlayerVariables(attacker).warlockSouls * SOUL_MAGIC_MELEE);
        }
        event.setNewDamage(amount);
    }

    public static boolean isHarvestReady(Player player) {
        var vars = SimpleracesModVariables.getPlayerVariables(player);
        return vars.warlock && vars.warlockSouls == MAX_SOULS
                && player.level().getGameTime() < vars.warlockHarvestDeadline;
    }

    public static void refreshAttributes(Player player, boolean force) {
        var vars = SimpleracesModVariables.getPlayerVariables(player);
        boolean penalty = player.level().getGameTime() < vars.warlockPenaltyUntil;
        int signature = vars.warlock ? vars.warlockSouls + (penalty ? 100 : 0) : -1;
        if (!force && player.getPersistentData().getInt(ATTRIBUTE_SIGNATURE) == signature + 1000
                && attributesMatch(player, vars.warlock, vars.warlockSouls, penalty)) return;
        player.getPersistentData().putInt(ATTRIBUTE_SIGNATURE, signature + 1000);
        removeAll(player);
        if (!vars.warlock) return;
        add(player, AttributeRegistry.BLOOD_SPELL_POWER, BLOOD_POWER, .20);
        add(player, AttributeRegistry.ELDRITCH_SPELL_POWER, ELDRITCH_POWER, .20);
        add(player, AttributeRegistry.MAX_MANA, MAX_MANA, vars.warlockSouls * SOUL_MAX_MANA);
        add(player, AttributeRegistry.MANA_REGEN, MANA_REGEN, vars.warlockSouls * SOUL_MANA_REGEN);
        add(player, AttributeRegistry.CAST_TIME_REDUCTION, CAST_SPEED, vars.warlockSouls * SOUL_CAST_SPEED);
        add(player, AttributeRegistry.SPELL_POWER, SPELL_POWER, (MAX_SOULS - vars.warlockSouls) * MISSING_SOUL_POWER);
        if (player.level().getGameTime() < vars.warlockPenaltyUntil) {
            add(player, AttributeRegistry.MANA_REGEN, PENALTY_REGEN, -.666);
            add(player, AttributeRegistry.SPELL_POWER, PENALTY_POWER, -.333);
            add(player, AttributeRegistry.CAST_TIME_REDUCTION, PENALTY_CAST, -.333);
        }
    }

    public static void clear(Player player) {
        clear(player, true);
    }

    static void clear(Player player, boolean sync) {
        var vars = SimpleracesModVariables.getPlayerVariables(player);
        vars.warlockKillProgress = vars.warlockSouls = 0;
        vars.warlockSoulExpiresAt = vars.warlockHarvestDeadline = vars.warlockPenaltyUntil = 0;
        invalidateCastState(player);
        player.getPersistentData().remove(INTERNAL_SPLASH);
        player.getPersistentData().remove(ATTRIBUTE_SIGNATURE);
        removeAll(player);
        if (sync) vars.syncPlayerVariables(player);
    }

    private static void failHarvest(Player player, SimpleracesModVariables.PlayerVariables vars, long now) {
        consumeSouls(vars);
        vars.warlockPenaltyUntil = now + PENALTY_TICKS;
        MagicData magic = MagicData.getPlayerMagicData(player);
        magic.setMana(magic.getMana() * .34f);
        player.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, PENALTY_TICKS, 0));
        player.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, PENALTY_TICKS, 0));
        player.displayClientMessage(Component.translatable("message.simpleraces.warlock.harvest_failed")
                .withStyle(ChatFormatting.DARK_RED), true);
    }

    private static void consumeSouls(SimpleracesModVariables.PlayerVariables vars) {
        vars.warlockSouls = 0;
        vars.warlockSoulExpiresAt = 0;
        vars.warlockHarvestDeadline = 0;
    }

    private static void clampMana(Player player) {
        if (!(player instanceof ServerPlayer serverPlayer)) return;
        MagicData magic = MagicData.getPlayerMagicData(player);
        float currentMana = magic.getMana();
        float maximumMana = (float) Math.max(0.0, player.getAttributeValue(AttributeRegistry.MAX_MANA));
        float clampedMana = Float.isFinite(currentMana)
                ? Math.max(0.0F, Math.min(currentMana, maximumMana))
                : maximumMana;
        if (Float.compare(currentMana, clampedMana) == 0) return;
        magic.setMana(clampedMana);
        PacketDistributor.sendToPlayer(serverPlayer, new SyncManaPacket(magic));
    }

    private static long findEmpoweredCastId(Player caster, Entity directEntity, String spellId) {
        long now = caster.level().getGameTime();
        CastCapture active = ACTIVE_CASTS.get().peek();
        if (active != null && active.empowered()
                && active.casterId().equals(caster.getUUID())
                && active.spellId().equals(spellId)
                && active.expiresAt() >= now) {
            return active.castId();
        }
        if (directEntity == null || directEntity == caster) return -1L;
        var data = directEntity.getPersistentData();
        if (!data.hasUUID(ENTITY_CAST_OWNER)
                || !data.getUUID(ENTITY_CAST_OWNER).equals(caster.getUUID())
                || data.getLong(ENTITY_CAST_GENERATION) != caster.getPersistentData().getLong(CAST_GENERATION)
                || !data.getString(ENTITY_CAST_SPELL).equals(spellId)
                || data.getLong(ENTITY_CAST_EXPIRES) < now) {
            return -1L;
        }
        return data.getLong(ENTITY_CAST_ID);
    }

    private static void markEntity(Entity entity, CastCapture cast) {
        var data = entity.getPersistentData();
        data.putUUID(ENTITY_CAST_OWNER, cast.casterId());
        data.putLong(ENTITY_CAST_ID, cast.castId());
        data.putLong(ENTITY_CAST_GENERATION, cast.generation());
        data.putLong(ENTITY_CAST_EXPIRES, cast.expiresAt());
        data.putString(ENTITY_CAST_SPELL, cast.spellId());
    }

    private static Entity immediateOwner(Entity entity) {
        if (entity instanceof Projectile projectile) return projectile.getOwner();
        if (entity instanceof OwnableEntity ownable) return ownable.getOwner();
        return null;
    }

    private static void invalidateCastState(Player player) {
        var data = player.getPersistentData();
        data.putLong(CAST_GENERATION, data.getLong(CAST_GENERATION) + 1L);
        data.remove(LAST_RADIUS_CAST);
        data.remove(EMPOWERED_SPELL);
        data.remove(EMPOWERED_UNTIL);
        data.remove(EMPOWERED_RADIUS_USED);
        data.remove(PROTECTED_CAST);
        PENDING_CASTS.remove(player.getUUID());
    }

    private record CastCapture(UUID casterId, long castId, long generation, String spellId,
                               boolean empowered, long expiresAt) {}

    private static boolean isWarlock(Player player) {
        return SimpleracesModVariables.getPlayerVariables(player).warlock;
    }

    private static boolean isEnemy(LivingEntity entity) {
        return entity instanceof Player || entity.getType().getCategory() == MobCategory.MONSTER;
    }

    private static void add(Player player, Holder<Attribute> attribute, UUID id, double amount) {
        if (amount == 0) return;
        AttributeInstance instance = player.getAttribute(attribute);
        if (instance != null) instance.addTransientModifier(new AttributeModifier(AttributeCompat.id(id), amount,
                AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
    }

    private static void removeAll(Player player) {
        remove(player, AttributeRegistry.BLOOD_SPELL_POWER, BLOOD_POWER);
        remove(player, AttributeRegistry.ELDRITCH_SPELL_POWER, ELDRITCH_POWER);
        remove(player, AttributeRegistry.MAX_MANA, MAX_MANA);
        remove(player, AttributeRegistry.MANA_REGEN, MANA_REGEN);
        remove(player, AttributeRegistry.CAST_TIME_REDUCTION, CAST_SPEED);
        remove(player, AttributeRegistry.SPELL_POWER, SPELL_POWER);
        remove(player, AttributeRegistry.MANA_REGEN, PENALTY_REGEN);
        remove(player, AttributeRegistry.SPELL_POWER, PENALTY_POWER);
        remove(player, AttributeRegistry.CAST_TIME_REDUCTION, PENALTY_CAST);
    }

    private static void remove(Player player, Holder<Attribute> attribute, UUID id) {
        AttributeInstance instance = player.getAttribute(attribute);
        if (instance != null) instance.removeModifier(AttributeCompat.id(id));
    }

    private static boolean attributesMatch(Player player, boolean warlock, int souls, boolean penalty) {
        if (!warlock) {
            return !has(player, AttributeRegistry.BLOOD_SPELL_POWER, BLOOD_POWER)
                    && !has(player, AttributeRegistry.ELDRITCH_SPELL_POWER, ELDRITCH_POWER)
                    && !has(player, AttributeRegistry.MAX_MANA, MAX_MANA)
                    && !has(player, AttributeRegistry.MANA_REGEN, MANA_REGEN)
                    && !has(player, AttributeRegistry.CAST_TIME_REDUCTION, CAST_SPEED)
                    && !has(player, AttributeRegistry.SPELL_POWER, SPELL_POWER)
                    && !has(player, AttributeRegistry.MANA_REGEN, PENALTY_REGEN)
                    && !has(player, AttributeRegistry.SPELL_POWER, PENALTY_POWER)
                    && !has(player, AttributeRegistry.CAST_TIME_REDUCTION, PENALTY_CAST);
        }
        return has(player, AttributeRegistry.BLOOD_SPELL_POWER, BLOOD_POWER)
                && has(player, AttributeRegistry.ELDRITCH_SPELL_POWER, ELDRITCH_POWER)
                && has(player, AttributeRegistry.MAX_MANA, MAX_MANA) == (souls > 0)
                && has(player, AttributeRegistry.MANA_REGEN, MANA_REGEN) == (souls > 0)
                && has(player, AttributeRegistry.CAST_TIME_REDUCTION, CAST_SPEED) == (souls > 0)
                && has(player, AttributeRegistry.SPELL_POWER, SPELL_POWER) == (souls < MAX_SOULS)
                && has(player, AttributeRegistry.MANA_REGEN, PENALTY_REGEN) == penalty
                && has(player, AttributeRegistry.SPELL_POWER, PENALTY_POWER) == penalty
                && has(player, AttributeRegistry.CAST_TIME_REDUCTION, PENALTY_CAST) == penalty;
    }

    private static boolean has(Player player, Holder<Attribute> attribute, UUID id) {
        AttributeInstance instance = player.getAttribute(attribute);
        return instance != null && instance.getModifier(AttributeCompat.id(id)) != null;
    }
}
