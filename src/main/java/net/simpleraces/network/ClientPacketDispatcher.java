package net.simpleraces.network;

import java.util.Objects;
import java.util.UUID;
import java.util.List;
import net.minecraft.resources.ResourceLocation;

/**
 * Common-side endpoint for clientbound packet data.
 *
 * <p>The default handler is deliberately a no-op so dedicated servers never
 * have to load a class from {@code net.minecraft.client}. The physical client
 * installs its implementation during client setup, before play packets can be
 * received.</p>
 */
public final class ClientPacketDispatcher {
    private static final Handler NO_OP = new Handler() {
    };
    private static volatile Handler handler = NO_OP;

    private ClientPacketDispatcher() {
    }

    public static void install(Handler clientHandler) {
        handler = Objects.requireNonNull(clientHandler, "clientHandler");
    }

    public static void syncHeat(UUID playerId, int heat, int maxHeat, boolean overheated,
                                int overheatTicks, int maxOverheatTicks,
                                int waterExposureTicks, int maxWaterExposureTicks) {
        handler.syncHeat(playerId, heat, maxHeat, overheated, overheatTicks, maxOverheatTicks,
                waterExposureTicks, maxWaterExposureTicks);
    }

    public static void syncWerewolf(boolean werewolf) {
        handler.syncWerewolf(werewolf);
    }

    public static void syncFairyFlight(UUID playerId, int flightBar, int maxFlight, boolean recovering) {
        handler.syncFairyFlight(playerId, flightBar, maxFlight, recovering);
    }

    public static void syncAmbientEffects(UUID playerId, boolean elfNatureActive, boolean orcSleepActive) {
        handler.syncAmbientEffects(playerId, elfNatureActive, orcSleepActive);
    }

    public static void syncGargoyle(UUID playerId, int stance, int petrification,
                                    int stanceTime, int maxStanceTime) {
        handler.syncGargoyle(playerId, stance, petrification, stanceTime, maxStanceTime);
    }

    public static void syncSelenite(UUID playerId, boolean nearStar, int activeStars,
                                    int ticksToNextStar, int maxIntervalTicks) {
        handler.syncSelenite(playerId, nearStar, activeStars, ticksToNextStar, maxIntervalTicks);
    }

    public static void syncCyclopsFocus(UUID playerId, int focusTicks, int maxFocusTicks,
                                        boolean focused, int lockedTargetId) {
        handler.syncCyclopsFocus(playerId, focusTicks, maxFocusTicks, focused, lockedTargetId);
    }

    public static void syncPlayerVariables(int targetEntityId,
                                           SimpleracesModVariables.PlayerVariables variables) {
        handler.syncPlayerVariables(targetEntityId, variables);
    }

    public static void stopEating() {
        handler.stopEating();
    }

    public static void openRaceSelection(UUID sessionId, boolean mandatory, boolean readOnly,
                                         ResourceLocation initialRace, List<ResourceLocation> races) {
        handler.openRaceSelection(sessionId, mandatory, readOnly, initialRace, races);
    }

    public static void raceSelectionResult(UUID sessionId, boolean accepted) {
        handler.raceSelectionResult(sessionId, accepted);
    }

    public static void storeRaceHandoff(UUID playerId, String raceId) {
        handler.storeRaceHandoff(playerId, raceId);
    }

    public static void requestRaceHandoff(UUID playerId, UUID requestId) {
        handler.requestRaceHandoff(playerId, requestId);
    }

    public static void clearRaceHandoff(UUID playerId) {
        handler.clearRaceHandoff(playerId);
    }

    public interface Handler {
        default void syncHeat(UUID playerId, int heat, int maxHeat, boolean overheated,
                              int overheatTicks, int maxOverheatTicks,
                              int waterExposureTicks, int maxWaterExposureTicks) {
        }

        default void syncWerewolf(boolean werewolf) {
        }

        default void syncFairyFlight(UUID playerId, int flightBar, int maxFlight, boolean recovering) {
        }

        default void syncAmbientEffects(UUID playerId, boolean elfNatureActive, boolean orcSleepActive) {
        }

        default void syncGargoyle(UUID playerId, int stance, int petrification,
                                  int stanceTime, int maxStanceTime) {
        }

        default void syncSelenite(UUID playerId, boolean nearStar, int activeStars,
                                  int ticksToNextStar, int maxIntervalTicks) {
        }

        default void syncCyclopsFocus(UUID playerId, int focusTicks, int maxFocusTicks,
                                      boolean focused, int lockedTargetId) {
        }

        default void syncPlayerVariables(int targetEntityId,
                                         SimpleracesModVariables.PlayerVariables variables) {
        }

        default void stopEating() {
        }

        default void openRaceSelection(UUID sessionId, boolean mandatory, boolean readOnly,
                                       ResourceLocation initialRace, List<ResourceLocation> races) {
        }

        default void raceSelectionResult(UUID sessionId, boolean accepted) {
        }

        default void storeRaceHandoff(UUID playerId, String raceId) {
        }

        default void requestRaceHandoff(UUID playerId, UUID requestId) {
        }

        default void clearRaceHandoff(UUID playerId) {
        }
    }
}
