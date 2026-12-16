package net.simpleraces.procedures.race;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.event.entity.living.LivingFallEvent;
import net.simpleraces.network.ModMessages;
import net.simpleraces.network.SimpleracesModVariables;
import net.simpleraces.network.SyncAmbientEffectsPacket;

import java.util.List;
import java.util.function.Predicate;

public final class RaceDelegateDispatcher {
    // Optimized: Direct switch-case lookup is faster than iterating List
    private RaceDelegateDispatcher() {
    }

    public static void handlePlayerTick(Player player, Level level, SimpleracesModVariables.PlayerVariables vars) {
        // Early return: No race selected means no mechanics to apply
        if (!vars.selected) {
            return;
        }

        RaceCarryCapacityHandler.apply(player, vars);

        // Optimized: Direct switch based on raceId is faster than predicate iteration
        switch (vars.raceId) {
            case "merfolk" -> MerfolkRaceMechanics.apply(player);
            case "dragon" -> DragonRaceMechanics.applyTick(player, level);
            case "fairy" -> FairyRaceMechanics.applyTick(player);
            case "aracha" -> ArachaRaceMechanics.applyTick(player);
            case "werewolf" -> WerewolfRaceMechanics.applyTick(player);
            case "elf" -> ElfRaceMechanics.applyTick(player, level, vars);
            case "orc" -> OrcRaceMechanics.applyTick(player, vars);
            case "serpentin" -> SerpentinRaceMechanics.applyTick(player);
            case "halfdead" -> HalfdeadRaceMechanics.applyTick(player, level);
            case "gargoyle" -> GargoyleRaceMechanics.applyTick(player);
            case "warlock" -> WarlockRaceMechanics.applyTick(player, vars);
            case "human" -> HumanRaceMechanics.applyTick(player);
            case "mechari" -> MechariRaceMechanics.applyTick(player);
            case "selenite" -> SeleniteRaceMechanics.applyTick(player, level);
            case "cyclops" -> CyclopsRaceMechanics.applyTick(player, level);
            default -> {} // No-op for unknown races
        }

        RaceStatusEffectHandler.update(player, level, vars);
        syncAmbientEffects(player, vars);
    }

    public static void handleLivingFall(LivingFallEvent event, SimpleracesModVariables.PlayerVariables vars) {
        // Optimized: Early return for no race and switch-case lookup
        if (!vars.selected) return;

        switch (vars.raceId) {
            case "fairy" -> FairyRaceMechanics.onFall(event);
            case "dragon" -> DragonRaceMechanics.onFall(event);
            case "gargoyle" -> GargoyleRaceMechanics.onFall(event);
            case "mechari" -> MechariRaceMechanics.onFall(event);
        }
    }

    public static void handleJump(Player player, SimpleracesModVariables.PlayerVariables vars) {
        // Optimized: Early return and switch-case
        if (!vars.selected) return;

        switch (vars.raceId) {
            case "dragon" -> DragonRaceMechanics.onJump(player);
            case "gargoyle" -> GargoyleRaceMechanics.onJump(player);
        }
    }

    public static void handleEntity(LevelAccessor world, double x, double y, double z, Entity entity, SimpleracesModVariables.PlayerVariables vars) {
        // Optimized: Early return and switch-case
        if (!vars.selected) return;

        switch (vars.raceId) {
            case "dwarf" -> DwarfRaceMechanics.execute(world, x, y, z, entity);
            case "dragon" -> DragonRaceMechanics.executeArmorMelt(world, x, y, z, entity);
            case "elf" -> ElfRaceMechanics.execute(entity);
        }
    }

    private static void syncAmbientEffects(Player player, SimpleracesModVariables.PlayerVariables vars) {
        if (!(player instanceof ServerPlayer serverPlayer)) {
            return;
        }

        // Optimized: Only check relevant races
        boolean elfNatureActive = vars.elf && player.getPersistentData().getInt("simpleraces.elfForestGraceTicks") > 0;
        boolean orcSleepActive = vars.orc && player.isSleeping();

        var data = player.getPersistentData();
        boolean initialized = data.getBoolean("simpleraces.ambientSyncInitialized");
        boolean unchanged = data.getBoolean("simpleraces.lastElfAmbient") == elfNatureActive
                && data.getBoolean("simpleraces.lastOrcAmbient") == orcSleepActive;

        // Optimized: Sync every 100 ticks instead of every tick when unchanged
        if (initialized && unchanged && player.tickCount % 100 != 0) {
            return;
        }

        data.putBoolean("simpleraces.ambientSyncInitialized", true);
        data.putBoolean("simpleraces.lastElfAmbient", elfNatureActive);
        data.putBoolean("simpleraces.lastOrcAmbient", orcSleepActive);
        ModMessages.sendToPlayer(serverPlayer,
                new SyncAmbientEffectsPacket(player.getUUID(), elfNatureActive, orcSleepActive));
    }
}

