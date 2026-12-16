package net.simpleraces.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.simpleraces.SimpleracesMod;
import net.simpleraces.network.ClientPacketDispatcher;
import net.simpleraces.network.ModMessages;
import net.simpleraces.network.RaceHandoffClaimMessage;
import net.simpleraces.network.SimpleracesModVariables;

import java.util.UUID;
import java.util.List;
import net.minecraft.resources.ResourceLocation;
import net.simpleraces.client.gui.RaceSelectionScreen;

/** Applies decoded clientbound packet state without exposing client classes to common packet code. */
@EventBusSubscriber(modid = SimpleracesMod.MODID, bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class ClientPacketHandler implements ClientPacketDispatcher.Handler {
    private static final ClientPacketHandler INSTANCE = new ClientPacketHandler();
    private UUID handoffPlayerId;
    private String handoffRaceId;

    private ClientPacketHandler() {
    }

    @SubscribeEvent
    public static void onClientSetup(FMLClientSetupEvent event) {
        ClientPacketDispatcher.install(INSTANCE);
    }

    @Override
    public void syncHeat(UUID playerId, int heat, int maxHeat, boolean overheated,
                         int overheatTicks, int maxOverheatTicks,
                         int waterExposureTicks, int maxWaterExposureTicks) {
        LocalPlayer player = Minecraft.getInstance().player;
        if (isLocalPlayer(player, playerId)) {
            SyncVars.syncHeat(heat, maxHeat, overheated, overheatTicks, maxOverheatTicks,
                    waterExposureTicks, maxWaterExposureTicks);
        }
    }

    @Override
    public void syncWerewolf(boolean werewolf) {
        SyncVars.syncWerewolf(werewolf);
    }

    @Override
    public void syncFairyFlight(UUID playerId, int flightBar, int maxFlight, boolean recovering) {
        LocalPlayer player = Minecraft.getInstance().player;
        if (isLocalPlayer(player, playerId)) {
            SyncVars.syncFairyFlight(flightBar, maxFlight, recovering);
        }
    }

    @Override
    public void syncAmbientEffects(UUID playerId, boolean elfNatureActive, boolean orcSleepActive) {
        LocalPlayer player = Minecraft.getInstance().player;
        if (isLocalPlayer(player, playerId)) {
            SyncVars.syncAmbientEffects(elfNatureActive, orcSleepActive);
        }
    }

    @Override
    public void syncGargoyle(UUID playerId, int stance, int petrification,
                             int stanceTime, int maxStanceTime) {
        LocalPlayer player = Minecraft.getInstance().player;
        if (isLocalPlayer(player, playerId)) {
            SyncVars.syncGargoyle(stance, petrification, stanceTime, maxStanceTime);
        }
    }

    @Override
    public void syncSelenite(UUID playerId, boolean nearStar, int activeStars,
                             int ticksToNextStar, int maxIntervalTicks) {
        LocalPlayer player = Minecraft.getInstance().player;
        if (isLocalPlayer(player, playerId)) {
            SyncVars.syncSelenite(nearStar, activeStars, ticksToNextStar, maxIntervalTicks, player.tickCount);
        }
    }

    @Override
    public void syncCyclopsFocus(UUID playerId, int focusTicks, int maxFocusTicks,
                                 boolean focused, int lockedTargetId) {
        LocalPlayer player = Minecraft.getInstance().player;
        if (isLocalPlayer(player, playerId)) {
            SyncVars.syncCyclopsFocus(focusTicks, maxFocusTicks, focused, lockedTargetId, player.tickCount);
        }
    }

    @Override
    public void syncPlayerVariables(int targetEntityId, SimpleracesModVariables.PlayerVariables variables) {
        LocalPlayer localPlayer = Minecraft.getInstance().player;
        if (localPlayer == null) {
            return;
        }
        Entity targetEntity = localPlayer.level().getEntity(targetEntityId);
        if (targetEntity instanceof Player targetPlayer) {
            SimpleracesModVariables.getPlayerVariables(targetPlayer).copyFrom(variables);
        }
    }

    @Override
    public void stopEating() {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player != null) {
            minecraft.player.stopUsingItem();
            if (minecraft.gameMode != null) {
                minecraft.gameMode.stopDestroyBlock();
            }
        }
    }

    @Override
    public void openRaceSelection(UUID sessionId, boolean mandatory, boolean readOnly,
                                  ResourceLocation initialRace, List<ResourceLocation> races) {
        Minecraft minecraft = Minecraft.getInstance();
        RaceSelectionScreen screen = RaceSelectionScreen.create(sessionId, mandatory, readOnly, initialRace, races);
        if (screen != null) minecraft.setScreen(screen);
    }

    @Override
    public void raceSelectionResult(UUID sessionId, boolean accepted) {
        if (Minecraft.getInstance().screen instanceof RaceSelectionScreen screen) {
            screen.handleResult(sessionId, accepted);
        }
    }

    @Override
    public void storeRaceHandoff(UUID playerId, String raceId) {
        LocalPlayer player = Minecraft.getInstance().player;
        if (isLocalPlayer(player, playerId)) {
            handoffPlayerId = playerId;
            handoffRaceId = raceId;
        }
    }

    @Override
    public void requestRaceHandoff(UUID playerId, UUID requestId) {
        LocalPlayer player = Minecraft.getInstance().player;
        String raceId = isLocalPlayer(player, playerId)
                && playerId.equals(handoffPlayerId)
                && handoffRaceId != null
                ? handoffRaceId
                : "";
        ModMessages.INSTANCE.sendToServer(new RaceHandoffClaimMessage(requestId, raceId));
    }

    @Override
    public void clearRaceHandoff(UUID playerId) {
        if (playerId.equals(handoffPlayerId)) {
            handoffPlayerId = null;
            handoffRaceId = null;
        }
    }

    private static boolean isLocalPlayer(LocalPlayer player, UUID playerId) {
        return player != null && player.getUUID().equals(playerId);
    }
}
