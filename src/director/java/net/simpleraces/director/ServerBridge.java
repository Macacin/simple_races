package net.simpleraces.director;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import net.minecraft.client.Minecraft;
import net.minecraft.commands.CommandSource;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.decoration.HangingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.simpleraces.network.SimpleracesModVariables;
import net.simpleraces.procedures.*;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.function.Function;

/** Everything that must run on the integrated server thread. */
final class ServerBridge {
    private ServerBridge() {}

    static MinecraftServer server() {
        return Minecraft.getInstance().getSingleplayerServer();
    }

    static <T> CompletableFuture<T> submit(Function<MinecraftServer, T> task) {
        MinecraftServer server = server();
        if (server == null) {
            return CompletableFuture.failedFuture(new IllegalStateException("no integrated server (open a singleplayer world)"));
        }
        return server.submit(() -> task.apply(server));
    }

    static ServerPlayer actor(MinecraftServer server) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) throw new IllegalStateException("no local player");
        ServerPlayer sp = server.getPlayerList().getPlayer(mc.player.getUUID());
        if (sp == null) throw new IllegalStateException("local player not on the server yet");
        return sp;
    }

    /** Collects command feedback so scouting commands (/locate ...) can report back. */
    static final class Capture implements CommandSource {
        final List<String> lines = new ArrayList<>();

        @Override
        public void sendSystemMessage(Component component) {
            lines.add(component.getString());
        }

        @Override
        public boolean acceptsSuccess() {
            return true;
        }

        @Override
        public boolean acceptsFailure() {
            return true;
        }

        @Override
        public boolean shouldInformAdmins() {
            return false;
        }
    }

    /** Runs a command as the actor with op level 4; returns the feedback lines. Server thread only. */
    static List<String> command(MinecraftServer server, ServerPlayer actor, String cmd) {
        Capture cap = new Capture();
        CommandSourceStack src = actor.createCommandSourceStack().withSource(cap).withPermission(4);
        String c = cmd.startsWith("/") ? cmd.substring(1) : cmd;
        server.getCommands().performPrefixedCommand(src, c);
        if (!cap.lines.isEmpty()) {
            DirectorIo.log("  /" + c + " -> " + String.join(" | ", cap.lines));
        }
        return cap.lines;
    }

    /**
     * Sets the game tick rate. Citadel (Alex's Mobs/Caves library) rewrites the vanilla tick rate every server tick:
     * without Citadel modifiers it "restores" the rate stored in its MinecraftServer mixin fields
     * (originalTickRate/hasStoredOriginalTickRate), so the director writes the wanted rate there as well.
     * Server thread only.
     */
    static void setTickRate(MinecraftServer server, float rate) {
        server.tickRateManager().setTickRate(rate);
        try {
            java.lang.reflect.Field orig = MinecraftServer.class.getDeclaredField("originalTickRate");
            java.lang.reflect.Field stored = MinecraftServer.class.getDeclaredField("hasStoredOriginalTickRate");
            orig.setAccessible(true);
            stored.setAccessible(true);
            boolean normal = rate >= 19.99F;
            orig.setFloat(server, normal ? 20.0F : rate);
            stored.setBoolean(server, !normal);
        } catch (NoSuchFieldException ignored) {
            // no Citadel mixin: the vanilla tick rate is enough
        } catch (Throwable t) {
            DirectorIo.log("WARN Citadel tick rate: " + t);
        }
    }

    /** One line about the server's tick rate state, for the log. Server thread only. */
    static String tickRateInfo(MinecraftServer server) {
        StringBuilder sb = new StringBuilder("server tick rate " + server.tickRateManager().tickrate());
        try {
            java.lang.reflect.Field orig = MinecraftServer.class.getDeclaredField("originalTickRate");
            java.lang.reflect.Field stored = MinecraftServer.class.getDeclaredField("hasStoredOriginalTickRate");
            orig.setAccessible(true);
            stored.setAccessible(true);
            sb.append(", citadel original ").append(orig.getFloat(server)).append(" stored ").append(stored.getBoolean(server));
        } catch (Throwable t) {
            sb.append(", no citadel fields (").append(t.getClass().getSimpleName()).append(')');
        }
        return sb.toString();
    }

    static ServerLevel level(MinecraftServer server, String dimension) {
        if (dimension == null || dimension.isEmpty()) return server.overworld();
        ResourceKey<Level> key = ResourceKey.create(Registries.DIMENSION, ResourceLocation.parse(dimension));
        ServerLevel level = server.getLevel(key);
        if (level == null) throw new IllegalArgumentException("unknown dimension " + dimension);
        return level;
    }

    static void applyRace(ServerPlayer player, String race, boolean keepRaceSkin) {
        DeselectProcedure.execute(player, true);
        switch (race) {
            case "dwarf" -> SelectedDwarfProcedure.execute(player);
            case "elf" -> SelectedElfProcedure.execute(player);
            case "orc" -> SelectedOrcProcedure.execute(player);
            case "merfolk" -> SelectedMerfolkProcedure.execute(player);
            case "dragon" -> SelectedDragonProcedure.execute(player);
            case "fairy" -> SelectedFairyProcedure.execute(player);
            case "halfdead" -> SelectedHalfdeadProcedure.execute(player);
            case "serpentin" -> SelectedSerpentinProcedure.execute(player);
            case "werewolf" -> SelectedWerewolfProcedure.execute(player);
            case "aracha", "arachna" -> SelectedArachaProcedure.execute(player);
            case "gargoyle" -> SelectedGargoyleProcedure.execute(player);
            case "human" -> SelectedHumanProcedure.execute(player);
            case "warlock" -> SelectedWarlockProcedure.execute(player);
            case "mechari" -> SelectedMechariProcedure.execute(player);
            case "selenite" -> SelectedSeleniteProcedure.execute(player);
            case "cyclops" -> SelectedCyclopsProcedure.execute(player);
            default -> throw new IllegalArgumentException("unknown race " + race);
        }
        var vars = SimpleracesModVariables.getPlayerVariables(player);
        vars.raceSelectionCompleted = true;
        vars.raceSelectionScreenOpen = false;
        // Show the race's own skin (the "keep race skin in game" option) instead of the account skin.
        vars.keepRaceSkin = keepRaceSkin;
        vars.syncPlayerVariables(player);
    }

    /** Removes every non-player entity around the set without drops or death animations. */
    static int clearEntities(ServerLevel level, Vec3 center, double radius, boolean keepHanging) {
        AABB box = new AABB(center, center).inflate(radius);
        int n = 0;
        for (Entity e : level.getEntities((Entity) null, box, e -> !(e instanceof Player))) {
            if (keepHanging && e instanceof HangingEntity) continue;
            e.discard();
            n++;
        }
        return n;
    }

    static void resetActor(ServerPlayer p, String gamemode, Float health) {
        GameType type = GameType.byName(gamemode == null ? "survival" : gamemode, GameType.SURVIVAL);
        if (type == GameType.SPECTATOR) type = GameType.CREATIVE;
        p.setGameMode(type);
        p.stopUsingItem();
        p.getInventory().clearContent();
        p.removeAllEffects();
        p.clearFire();
        p.setTicksFrozen(0);
        p.setAirSupply(p.getMaxAirSupply());
        p.getFoodData().setFoodLevel(20);
        p.getFoodData().setSaturation(5.0F);
        p.fallDistance = 0.0F;
        p.setDeltaMovement(Vec3.ZERO);
        p.setHealth(health != null ? Math.min(health, p.getMaxHealth()) : p.getMaxHealth());
        p.inventoryMenu.broadcastChanges();
    }

    static JsonObject heightmap(MinecraftServer server, String dimension, int cx, int cz, int radius, int step) {
        ServerLevel level = level(server, dimension);
        JsonObject out = new JsonObject();
        JsonArray rows = new JsonArray();
        for (int z = cz - radius; z <= cz + radius; z += step) {
            StringBuilder sb = new StringBuilder();
            for (int x = cx - radius; x <= cx + radius; x += step) {
                level.getChunk(x >> 4, z >> 4);
                int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
                BlockState top = level.getBlockState(new BlockPos(x, y - 1, z));
                String id = BuiltInRegistries.BLOCK.getKey(top.getBlock()).getPath();
                if (sb.length() > 0) sb.append(' ');
                sb.append(y).append(':').append(id.length() > 10 ? id.substring(0, 10) : id);
            }
            rows.add(sb.toString());
        }
        out.addProperty("origin", (cx - radius) + "," + (cz - radius));
        out.addProperty("step", step);
        out.add("rows_north_to_south", rows);
        return out;
    }

    static JsonObject blocks(MinecraftServer server, String dimension, BlockPos a, BlockPos b, int limit) {
        ServerLevel level = level(server, dimension);
        JsonArray list = new JsonArray();
        int n = 0;
        int minX = Math.min(a.getX(), b.getX()), maxX = Math.max(a.getX(), b.getX());
        int minY = Math.min(a.getY(), b.getY()), maxY = Math.max(a.getY(), b.getY());
        int minZ = Math.min(a.getZ(), b.getZ()), maxZ = Math.max(a.getZ(), b.getZ());
        outer:
        for (int y = maxY; y >= minY; y--) {
            for (int z = minZ; z <= maxZ; z++) {
                for (int x = minX; x <= maxX; x++) {
                    BlockState st = level.getBlockState(new BlockPos(x, y, z));
                    if (st.isAir()) continue;
                    list.add(x + "," + y + "," + z + " " + BuiltInRegistries.BLOCK.getKey(st.getBlock()).getPath());
                    if (++n >= limit) break outer;
                }
            }
        }
        JsonObject out = new JsonObject();
        out.add("blocks", list);
        out.addProperty("truncated", n >= limit);
        return out;
    }
}
