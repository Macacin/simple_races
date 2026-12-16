package net.simpleraces.network;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.capabilities.EntityCapability;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.simpleraces.compat.neoforge.network.NetworkEvent;
import net.simpleraces.heat.HeatProvider;
import net.simpleraces.heat.IHeat;
import net.simpleraces.SimpleracesMod;
import net.simpleraces.configuration.SimpleRPGRacesConfiguration;
import net.simpleraces.mechari.MechariModule;
import net.simpleraces.procedures.AttributeDeathFixProcedure;
import net.simpleraces.procedures.race.RaceStateCleanup;

import java.util.ArrayList;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;
import java.util.function.Supplier;

@EventBusSubscriber
public class SimpleracesModVariables {
    private static final String PLAYER_VARS_TAG = "simpleraces_player_variables";
    // Optimized: ConcurrentHashMap is more efficient for frequent reads
    private static final Map<UUID, PlayerVariables> PLAYER_VARIABLES_CACHE = new ConcurrentHashMap<>(64, 0.75f, 4);

    public static final EntityCapability<IHeat, Void> HEAT = EntityCapability.createVoid(ResourceLocation.fromNamespaceAndPath("simpleraces", "heat"), IHeat.class);
    public static final EntityCapability<PlayerVariables, Void> PLAYER_VARIABLES_CAPABILITY = EntityCapability.createVoid(ResourceLocation.fromNamespaceAndPath("simpleraces", "player_variables"), PlayerVariables.class);

    @SubscribeEvent
    public static void init(RegisterCapabilitiesEvent event) {
        event.registerEntity(HEAT, EntityType.PLAYER, (entity, context) -> entity instanceof FakePlayer ? null : HeatProvider.get((Player) entity));
        event.registerEntity(PLAYER_VARIABLES_CAPABILITY, EntityType.PLAYER, (entity, context) -> entity instanceof FakePlayer ? null : getPlayerVariables((Player) entity));
    }

    @EventBusSubscriber
    public static class EventBusVariableHandlers {
        @SubscribeEvent(priority = EventPriority.HIGHEST)
        public static void onPlayerLoggedInSyncPlayerVariables(PlayerEvent.PlayerLoggedInEvent event) {
            if (!event.getEntity().level().isClientSide()) {
                reloadPlayerVariables(event.getEntity());
                syncAllPlayers(event.getEntity());
            }
        }

        @SubscribeEvent
        public static void onPlayerRespawnedSyncPlayerVariables(PlayerEvent.PlayerRespawnEvent event) {
            if (!event.getEntity().level().isClientSide()) {
                syncAllPlayers(event.getEntity());
            }
        }

        @SubscribeEvent
        public static void onPlayerChangedDimensionSyncPlayerVariables(PlayerEvent.PlayerChangedDimensionEvent event) {
            if (!event.getEntity().level().isClientSide()) {
                syncAllPlayers(event.getEntity());
            }
        }

        @SubscribeEvent
        public static void onPlayerSave(PlayerEvent.SaveToFile event) {
            savePlayerVariables(event.getEntity());
            HeatProvider.save(event.getEntity());
        }

        @SubscribeEvent
        public static void onPlayerLoggedOut(PlayerEvent.PlayerLoggedOutEvent event) {
            savePlayerVariables(event.getEntity());
            HeatProvider.save(event.getEntity());
            PLAYER_VARIABLES_CACHE.remove(event.getEntity().getUUID());
            HeatProvider.clear(event.getEntity());
        }

        @SubscribeEvent
        public static void clonePlayer(PlayerEvent.Clone event) {
            PlayerVariables original = getPlayerVariables(event.getOriginal());
            PlayerVariables clone = getPlayerVariables(event.getEntity());

            clone.copyFrom(original);
            if (event.isWasDeath()) {
                clone.fervorStacks = 0;
                clone.lastTarget = null;
                clone.previousFoodLevel = event.getEntity().getFoodData().getFoodLevel();
                event.getEntity().getPersistentData().remove("orc_fervor_debuff_ticks");
            } else {
                AttributeDeathFixProcedure.rememberHealthRatio(event.getOriginal());
                RaceStateCleanup.copyNonDeathCloneState(event.getOriginal(), event.getEntity());
            }
            clone.raceCapacityInitialized = false;
            savePlayerVariables(event.getEntity());
            HeatProvider.copy(event.getOriginal(), event.getEntity());

            if (!event.getEntity().level().isClientSide()) {
                syncAllPlayers(event.getEntity());
            }
        }

        private static void syncAllPlayers(Player referencePlayer) {
            for (Entity entityiterator : new ArrayList<>(referencePlayer.level().players())) {
                getPlayerVariables((Player) entityiterator).syncPlayerVariables(entityiterator);
            }
        }
    }

    public static PlayerVariables getPlayerVariables(Player player) {
        return PLAYER_VARIABLES_CACHE.computeIfAbsent(player.getUUID(), id -> {
            PlayerVariables variables = new PlayerVariables();
            Tag stored = player.getPersistentData().get(PLAYER_VARS_TAG);
            if (stored != null) {
                variables.readNBT(stored);
                variables.normalizeRaceSelection();
            }
            return variables;
        });
    }

    /**
     * A reconnect creates a new ServerPlayer instance, so its saved NBT must be
     * authoritative. Never reuse a UUID cache entry left by an older connection.
     */
    public static PlayerVariables reloadPlayerVariables(Player player) {
        PlayerVariables variables = new PlayerVariables();
        Tag stored = player.getPersistentData().get(PLAYER_VARS_TAG);
        if (stored instanceof CompoundTag) {
            variables.readNBT(stored);
        }
        String inferredRace = inferLegacyRaceFromBaseHealth(player, variables);
        if (inferredRace != null) {
            variables.selectRace(inferredRace);
            SimpleracesMod.LOGGER.info("[SR-RACE-SAVE] Recovered canonical race for {} from legacy health: {}",
                    player.getGameProfile().getName(), inferredRace);
        }
        boolean validSelection = variables.normalizeRaceSelection();
        PLAYER_VARIABLES_CACHE.put(player.getUUID(), variables);
        var maxHealth = player.getAttribute(Attributes.MAX_HEALTH);
        boolean staleNoRaceHealth = stored instanceof CompoundTag && !variables.selected && maxHealth != null
                && Math.abs(maxHealth.getBaseValue() - RaceStateCleanup.VANILLA_MAX_HEALTH) > 0.001D;
        if (!validSelection || staleNoRaceHealth) {
            SimpleracesMod.LOGGER.warn("[SR-RACE-SAVE] Inconsistent legacy race state for {}; state was safely cleared",
                    player.getGameProfile().getName());
            if (!player.level().isClientSide()) {
                RaceStateCleanup.reset(player);
            }
        }
        SimpleracesMod.LOGGER.info("[SR-RACE-SAVE] Loaded race for {}: selected={}, race={}",
                player.getGameProfile().getName(), variables.selected, variables.getRaceName());
        return variables;
    }

    private static String inferLegacyRaceFromBaseHealth(Player player, PlayerVariables variables) {
        if (!variables.selected || !variables.raceId.isEmpty()) return null;
        int flagCount = (variables.dwarf ? 1 : 0) + (variables.elf ? 1 : 0) + (variables.orc ? 1 : 0)
                + (variables.merfolk ? 1 : 0) + (variables.dragon ? 1 : 0) + (variables.fairy ? 1 : 0)
                + (variables.halfdead ? 1 : 0) + (variables.serpentin ? 1 : 0)
                + (variables.werewolf ? 1 : 0) + (variables.aracha ? 1 : 0)
                + (variables.gargoyle ? 1 : 0) + (variables.human ? 1 : 0)
                + (variables.warlock ? 1 : 0) + (variables.mechari ? 1 : 0)
                + (variables.selenite ? 1 : 0) + (variables.cyclops ? 1 : 0);
        if (flagCount < 2) return null;

        var maxHealth = player.getAttribute(Attributes.MAX_HEALTH);
        if (maxHealth == null) return null;
        double base = maxHealth.getBaseValue();
        String match = null;
        int matches = 0;
        if (variables.dwarf && healthMatches(base, SimpleRPGRacesConfiguration.DWARF_MAX_HEALTH.get())) { match = "dwarf"; matches++; }
        if (variables.elf && healthMatches(base, SimpleRPGRacesConfiguration.ELF_MAX_HEALTH.get())) { match = "elf"; matches++; }
        if (variables.orc && healthMatches(base, 20.0D)) { match = "orc"; matches++; }
        if (variables.merfolk && healthMatches(base, SimpleRPGRacesConfiguration.MERFOLK_SURFACE_HEALTH.get())) { match = "merfolk"; matches++; }
        if (variables.dragon && healthMatches(base, 20.0D)) { match = "dragon"; matches++; }
        if (variables.fairy && healthMatches(base, SimpleRPGRacesConfiguration.FAIRY_MAX_HEALTH.get())) { match = "fairy"; matches++; }
        if (variables.halfdead && healthMatches(base, SimpleRPGRacesConfiguration.HALFDEAD_MAX_HEALTH.get())) { match = "halfdead"; matches++; }
        if (variables.serpentin && healthMatches(base, SimpleRPGRacesConfiguration.SERPENTIN_MAX_HEALTH.get())) { match = "serpentin"; matches++; }
        if (variables.werewolf && healthMatches(base, 20.0D)) { match = "werewolf"; matches++; }
        if (variables.aracha && healthMatches(base, SimpleRPGRacesConfiguration.ARACHA_MAX_HEALTH.get())) { match = "aracha"; matches++; }
        if (variables.gargoyle && healthMatches(base, 16.0D)) { match = "gargoyle"; matches++; }
        if (variables.human && healthMatches(base, 20.0D)) { match = "human"; matches++; }
        if (variables.warlock && healthMatches(base, 16.0D)) { match = "warlock"; matches++; }
        if (variables.mechari && healthMatches(base, 16.0D)) { match = "mechari"; matches++; }
        if (variables.selenite && healthMatches(base, SimpleRPGRacesConfiguration.SELENITE_MAX_HEALTH.get())) { match = "selenite"; matches++; }
        if (variables.cyclops && healthMatches(base, SimpleRPGRacesConfiguration.CYCLOPS_MAX_HEALTH.get())) { match = "cyclops"; matches++; }
        return matches == 1 ? match : null;
    }

    private static boolean healthMatches(double actual, double expected) {
        return Math.abs(actual - expected) < 0.001D;
    }

    public static PlayerVariables getPlayerVariables(Entity entity) {
        return entity instanceof Player player ? getPlayerVariables(player) : new PlayerVariables();
    }

    public static void updatePlayerVariables(Entity entity, Consumer<PlayerVariables> updater) {
        if (entity instanceof Player player) {
            PlayerVariables variables = getPlayerVariables(player);
            updater.accept(variables);
            variables.syncPlayerVariables(player);
        }
    }

    public static IHeat getHeat(Player player) {
        return HeatProvider.get(player);
    }

    public static void savePlayerVariables(Player player) {
        PlayerVariables variables = PLAYER_VARIABLES_CACHE.get(player.getUUID());
        if (variables != null) {
            variables.normalizeRaceSelection();
            player.getPersistentData().put(PLAYER_VARS_TAG, variables.writeNBT());
        }
    }

    public static class PlayerVariables {
        public boolean dwarf = false;
        public boolean elf = false;
        public boolean orc = false;
        public boolean merfolk = false;
        public boolean dragon = false;
        public boolean fairy = false;
        public boolean halfdead = false;
        public boolean serpentin = false;
        public boolean werewolf = false;
        public boolean aracha = false;
        public boolean gargoyle = false;
        public boolean human = false;
        public boolean warlock = false;
        public boolean mechari = false;
        public boolean selenite = false;
        public boolean cyclops = false;
        public boolean keepRaceSkin = false;
        public boolean selected = false;
		public boolean raceSelectionScreenOpen = false;
		public boolean raceSelectionCompleted = false;
        /** Canonical race id. Boolean fields are retained for packet/NBT compatibility. */
        public String raceId = "";

        // Server-authoritative and client-synced foundation for the future soul HUD.
        public int warlockKillProgress = 0;
        public int warlockSouls = 0;
        public long warlockSoulExpiresAt = 0L;
        public long warlockHarvestDeadline = 0L;
        public long warlockPenaltyUntil = 0L;

        // Permanent Mechari progression. Cooldown is an absolute level game-time tick.
        public int mechariUpgradeTier = 0;
        /** Bit mask of permanent modules installed through the Paw-Calibrator. */
        public int mechariInstalledModules = 0;
        public long mechariUpgradeCooldownUntil = 0L;

        public int fervorStacks = 0;
        public UUID lastTarget = null;
        public int previousFoodLevel = 20;
        public int forestSpirits = 3;
        public int[] spiritCooldowns = new int[3];
        public boolean raceCapacityInitialized = false;
        public int humanMiningActions = 0;
        public int humanRangedActions = 0;
        public int humanSwordActions = 0;
        public int humanAxeActions = 0;
        public int humanTridentActions = 0;
        public int humanPickaxeActions = 0;
        public int humanShovelActions = 0;
        public int humanHoeActions = 0;
        public int humanDaggerActions = 0;
        public int humanPolearmActions = 0;
        public int humanBluntActions = 0;
        public int humanGenericMeleeActions = 0;

        public void syncPlayerVariables(Entity entity) {
            normalizeRaceSelection();
            if (entity instanceof Player player) {
                savePlayerVariables(player);
            }
            if (entity instanceof ServerPlayer serverPlayer) {
                ModMessages.sendToDimension((ServerLevel) entity.level(), new PlayerVariablesSyncMessage(this, entity.getId()));
            }
        }

        public CompoundTag writeNBT() {
            CompoundTag nbt = new CompoundTag();
            nbt.putBoolean("dwarf", dwarf);
            nbt.putBoolean("elf", elf);
            nbt.putBoolean("orc", orc);
            nbt.putBoolean("merfolk", merfolk);
            nbt.putBoolean("dragon", dragon);
            nbt.putBoolean("selected", selected);
			nbt.putBoolean("raceSelectionCompleted", raceSelectionCompleted || selected);
            nbt.putBoolean("fairy", fairy);
            nbt.putBoolean("halfdead", halfdead);
            nbt.putBoolean("Serpentin", serpentin);
            nbt.putBoolean("werewolf", werewolf);
            nbt.putBoolean("aracha", aracha);
            nbt.putBoolean("gargoyle", gargoyle);
            nbt.putBoolean("human", human);
            nbt.putBoolean("warlock", warlock);
            nbt.putBoolean("mechari", mechari);
            nbt.putBoolean("selenite", selenite);
            nbt.putBoolean("cyclops", cyclops);
            nbt.putBoolean("keepRaceSkin", keepRaceSkin);
            nbt.putString("raceId", raceId);
            nbt.putInt("warlockKillProgress", warlockKillProgress);
            nbt.putInt("warlockSouls", warlockSouls);
            nbt.putLong("warlockSoulExpiresAt", warlockSoulExpiresAt);
            nbt.putLong("warlockHarvestDeadline", warlockHarvestDeadline);
            nbt.putLong("warlockPenaltyUntil", warlockPenaltyUntil);
            nbt.putInt("mechariUpgradeTier", mechariUpgradeTier);
            nbt.putInt("mechariInstalledModules", MechariModule.sanitize(mechariInstalledModules));
            nbt.putLong("mechariUpgradeCooldownUntil", mechariUpgradeCooldownUntil);
            nbt.putBoolean("raceCapacityInitialized", raceCapacityInitialized);
            nbt.putInt("fervorStacks", fervorStacks);
            nbt.putInt("forestSpirits", forestSpirits);
            nbt.putIntArray("spiritCooldowns", spiritCooldowns);
            nbt.putInt("humanMiningActions", humanMiningActions);
            nbt.putInt("humanRangedActions", humanRangedActions);
            nbt.putInt("humanSwordActions", humanSwordActions);
            nbt.putInt("humanAxeActions", humanAxeActions);
            nbt.putInt("humanTridentActions", humanTridentActions);
            nbt.putInt("humanPickaxeActions", humanPickaxeActions);
            nbt.putInt("humanShovelActions", humanShovelActions);
            nbt.putInt("humanHoeActions", humanHoeActions);
            nbt.putInt("humanDaggerActions", humanDaggerActions);
            nbt.putInt("humanPolearmActions", humanPolearmActions);
            nbt.putInt("humanBluntActions", humanBluntActions);
            nbt.putInt("humanGenericMeleeActions", humanGenericMeleeActions);
            if (lastTarget != null) {
                nbt.putUUID("lastTarget", lastTarget);
            }
            nbt.putInt("previousFoodLevel", previousFoodLevel);
            return nbt;
        }

        public void readNBT(Tag tag) {
            CompoundTag nbt = (CompoundTag) tag;
            dwarf = nbt.getBoolean("dwarf");
            elf = nbt.getBoolean("elf");
            orc = nbt.getBoolean("orc");
            merfolk = nbt.getBoolean("merfolk");
            dragon = nbt.getBoolean("dragon");
            selected = nbt.getBoolean("selected");
			raceSelectionCompleted = nbt.getBoolean("raceSelectionCompleted") || selected;
			raceSelectionScreenOpen = false;
            fairy = nbt.getBoolean("fairy");
            halfdead = nbt.getBoolean("halfdead");
            serpentin = nbt.getBoolean("Serpentin");
            werewolf = nbt.getBoolean("werewolf");
            aracha = nbt.getBoolean("aracha");
            gargoyle = nbt.getBoolean("gargoyle");
            human = nbt.getBoolean("human");
            warlock = nbt.getBoolean("warlock");
            mechari = nbt.getBoolean("mechari");
            selenite = nbt.getBoolean("selenite");
            cyclops = nbt.getBoolean("cyclops");
            keepRaceSkin = nbt.getBoolean("keepRaceSkin");
            raceId = nbt.getString("raceId");
            warlockKillProgress = nbt.getInt("warlockKillProgress");
            warlockSouls = nbt.getInt("warlockSouls");
            warlockSoulExpiresAt = nbt.getLong("warlockSoulExpiresAt");
            warlockHarvestDeadline = nbt.getLong("warlockHarvestDeadline");
            warlockPenaltyUntil = nbt.getLong("warlockPenaltyUntil");
            mechariUpgradeTier = Math.max(0, Math.min(4, nbt.getInt("mechariUpgradeTier")));
            mechariInstalledModules = nbt.contains("mechariInstalledModules", Tag.TAG_INT)
                    ? MechariModule.sanitize(nbt.getInt("mechariInstalledModules"))
                    : MechariModule.migrateLegacyModule(nbt.getString("mechariUpgradeModule"));
            mechariUpgradeCooldownUntil = Math.max(0L, nbt.getLong("mechariUpgradeCooldownUntil"));
            raceCapacityInitialized = nbt.getBoolean("raceCapacityInitialized");
            fervorStacks = nbt.getInt("fervorStacks");
            humanMiningActions = nbt.getInt("humanMiningActions");
            humanRangedActions = nbt.getInt("humanRangedActions");
            humanSwordActions = nbt.getInt("humanSwordActions");
            humanAxeActions = nbt.getInt("humanAxeActions");
            humanTridentActions = nbt.getInt("humanTridentActions");
            humanPickaxeActions = nbt.getInt("humanPickaxeActions");
            humanShovelActions = nbt.getInt("humanShovelActions");
            humanHoeActions = nbt.getInt("humanHoeActions");
            humanDaggerActions = nbt.getInt("humanDaggerActions");
            humanPolearmActions = nbt.getInt("humanPolearmActions");
            humanBluntActions = nbt.getInt("humanBluntActions");
            humanGenericMeleeActions = nbt.getInt("humanGenericMeleeActions");
            lastTarget = nbt.hasUUID("lastTarget") ? nbt.getUUID("lastTarget") : null;
            previousFoodLevel = nbt.getInt("previousFoodLevel");
            forestSpirits = nbt.getInt("forestSpirits");
            spiritCooldowns = nbt.getIntArray("spiritCooldowns");
            if (spiritCooldowns.length != 3) {
                spiritCooldowns = new int[3];
            }
        }

        public void copyFrom(PlayerVariables other) {
            dwarf = other.dwarf;
            elf = other.elf;
            orc = other.orc;
            merfolk = other.merfolk;
            dragon = other.dragon;
            selected = other.selected;
			raceSelectionCompleted = other.raceSelectionCompleted || other.selected;
			raceSelectionScreenOpen = false;
            fairy = other.fairy;
            halfdead = other.halfdead;
            serpentin = other.serpentin;
            werewolf = other.werewolf;
            aracha = other.aracha;
            gargoyle = other.gargoyle;
            human = other.human;
            warlock = other.warlock;
            mechari = other.mechari;
            selenite = other.selenite;
            cyclops = other.cyclops;
            keepRaceSkin = other.keepRaceSkin;
            raceId = other.raceId;
            warlockKillProgress = other.warlockKillProgress;
            warlockSouls = other.warlockSouls;
            warlockSoulExpiresAt = other.warlockSoulExpiresAt;
            warlockHarvestDeadline = other.warlockHarvestDeadline;
            warlockPenaltyUntil = other.warlockPenaltyUntil;
            mechariUpgradeTier = Math.max(0, Math.min(4, other.mechariUpgradeTier));
            mechariInstalledModules = MechariModule.sanitize(other.mechariInstalledModules);
            mechariUpgradeCooldownUntil = Math.max(0L, other.mechariUpgradeCooldownUntil);
            humanMiningActions = other.humanMiningActions;
            humanRangedActions = other.humanRangedActions;
            humanSwordActions = other.humanSwordActions;
            humanAxeActions = other.humanAxeActions;
            humanTridentActions = other.humanTridentActions;
            humanPickaxeActions = other.humanPickaxeActions;
            humanShovelActions = other.humanShovelActions;
            humanHoeActions = other.humanHoeActions;
            humanDaggerActions = other.humanDaggerActions;
            humanPolearmActions = other.humanPolearmActions;
            humanBluntActions = other.humanBluntActions;
            humanGenericMeleeActions = other.humanGenericMeleeActions;
            raceCapacityInitialized = other.raceCapacityInitialized;
            fervorStacks = other.fervorStacks;
            lastTarget = other.lastTarget;
            previousFoodLevel = other.previousFoodLevel;
            forestSpirits = other.forestSpirits;
            System.arraycopy(other.spiritCooldowns, 0, spiritCooldowns, 0, 3);
            normalizeRaceSelection();
        }

        public String getRaceName() {
            return selected && isValidRaceId(raceId) ? raceId : "none";
        }

        /** Selects exactly one race and clears every stale race flag in one atomic update. */
        public void selectRace(String newRaceId) {
            if (!isValidRaceId(newRaceId)) {
                throw new IllegalArgumentException("Unknown race id: " + newRaceId);
            }
            clearRaceFlags();
            switch (newRaceId) {
                case "dwarf" -> dwarf = true;
                case "elf" -> elf = true;
                case "orc" -> orc = true;
                case "merfolk" -> merfolk = true;
                case "dragon" -> dragon = true;
                case "fairy" -> fairy = true;
                case "halfdead" -> halfdead = true;
                case "serpentin" -> serpentin = true;
                case "werewolf" -> werewolf = true;
                case "aracha" -> aracha = true;
                case "gargoyle" -> gargoyle = true;
                case "human" -> human = true;
                case "warlock" -> warlock = true;
                case "mechari" -> mechari = true;
                case "selenite" -> selenite = true;
                case "cyclops" -> cyclops = true;
                default -> throw new IllegalStateException("Unhandled race id: " + newRaceId);
            }
            raceId = newRaceId;
            selected = true;
			raceSelectionCompleted = true;
			raceSelectionScreenOpen = false;
        }

        public void clearRaceSelection() {
            clearRaceFlags();
            raceId = "";
            selected = false;
			raceSelectionCompleted = false;
			raceSelectionScreenOpen = false;
        }

        /**
         * Migrates legacy saves to a canonical race id. If several legacy flags are
         * set and no authoritative id exists, the selection is cleared instead of
         * silently choosing an arbitrary race.
         *
         * @return false only when ambiguous/corrupt legacy state had to be cleared
         */
        public boolean normalizeRaceSelection() {
            if (!selected) {
                boolean hadStaleSelection = isValidRaceId(raceId) || hasAnyRaceFlag();
                clearRaceSelection();
                return !hadStaleSelection;
            }
            if (isValidRaceId(raceId)) {
                selectRace(raceId);
                return true;
            }

            String detected = null;
            int count = 0;
            if (dwarf) { detected = "dwarf"; count++; }
            if (elf) { detected = "elf"; count++; }
            if (orc) { detected = "orc"; count++; }
            if (merfolk) { detected = "merfolk"; count++; }
            if (dragon) { detected = "dragon"; count++; }
            if (fairy) { detected = "fairy"; count++; }
            if (halfdead) { detected = "halfdead"; count++; }
            if (serpentin) { detected = "serpentin"; count++; }
            if (werewolf) { detected = "werewolf"; count++; }
            if (aracha) { detected = "aracha"; count++; }
            if (gargoyle) { detected = "gargoyle"; count++; }
            if (human) { detected = "human"; count++; }
            if (warlock) { detected = "warlock"; count++; }
            if (mechari) { detected = "mechari"; count++; }
            if (selenite) { detected = "selenite"; count++; }
            if (cyclops) { detected = "cyclops"; count++; }

            if (count == 1) {
                selectRace(detected);
                return true;
            }
            clearRaceSelection();
            return false;
        }

        private void clearRaceFlags() {
            dwarf = elf = orc = merfolk = dragon = fairy = halfdead = false;
            serpentin = werewolf = aracha = gargoyle = human = warlock = mechari = false;
            selenite = cyclops = false;
        }

        private boolean hasAnyRaceFlag() {
            return dwarf || elf || orc || merfolk || dragon || fairy || halfdead || serpentin
                    || werewolf || aracha || gargoyle || human || warlock || mechari || selenite || cyclops;
        }

        private static boolean isValidRaceId(String value) {
            return switch (value) {
                case "dwarf", "elf", "orc", "merfolk", "dragon", "fairy", "halfdead",
                        "serpentin", "werewolf", "aracha", "gargoyle", "human", "warlock", "mechari",
                        "selenite", "cyclops" -> true;
                default -> false;
            };
        }

    }

    public static class PlayerVariablesSyncMessage {
        private final int target;
        private final PlayerVariables data;

        public PlayerVariablesSyncMessage(FriendlyByteBuf buffer) {
            this.data = new PlayerVariables();
            this.data.readNBT(buffer.readNbt());
            this.target = buffer.readInt();

            this.data.fervorStacks = buffer.readInt();
            if (buffer.readBoolean()) {
                this.data.lastTarget = buffer.readUUID();
            } else {
                this.data.lastTarget = null;
            }

            this.data.raceCapacityInitialized = buffer.readBoolean();
            this.data.previousFoodLevel = buffer.readInt();
            this.data.forestSpirits = buffer.readInt();
            for (int i = 0; i < 3; i++) {
                this.data.spiritCooldowns[i] = buffer.readInt();
            }
        }

        public PlayerVariablesSyncMessage(PlayerVariables data, int entityid) {
            this.data = data;
            this.target = entityid;
        }

        public static void buffer(PlayerVariablesSyncMessage message, FriendlyByteBuf buffer) {
            buffer.writeNbt(message.data.writeNBT());
            buffer.writeInt(message.target);
            buffer.writeInt(message.data.fervorStacks);
            buffer.writeBoolean(message.data.lastTarget != null);
            if (message.data.lastTarget != null) {
                buffer.writeUUID(message.data.lastTarget);
            }
            buffer.writeBoolean(message.data.raceCapacityInitialized);
            buffer.writeInt(message.data.previousFoodLevel);
            buffer.writeInt(message.data.forestSpirits);
            for (int i = 0; i < 3; i++) {
                buffer.writeInt(message.data.spiritCooldowns[i]);
            }
        }

        public static void handler(PlayerVariablesSyncMessage message, Supplier<NetworkEvent.Context> contextSupplier) {
            NetworkEvent.Context context = contextSupplier.get();
            if (context.getDirection() != NetworkEvent.Direction.PLAY_TO_CLIENT) {
                context.setPacketHandled(true);
                return;
            }
            context.enqueueWork(() -> ClientPacketDispatcher.syncPlayerVariables(message.target, message.data));
            context.setPacketHandled(true);
        }
    }
}




