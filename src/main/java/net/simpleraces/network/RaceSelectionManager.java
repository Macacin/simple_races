package net.simpleraces.network;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.simpleraces.SimpleracesMod;
import net.simpleraces.compat.AlwaysOnHubCompat;
import net.simpleraces.configuration.SimpleRPGRacesConfiguration;
import net.simpleraces.procedures.*;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** Owns the complete server-authoritative lifetime of a race selection session. */
@EventBusSubscriber(modid = SimpleracesMod.MODID)
public final class RaceSelectionManager {
    private static final int LOGIN_DELAY_TICKS = 10;
    private static final int HANDOFF_TIMEOUT_TICKS = 60;
    private static final int REOPEN_DELAY_TICKS = 100;
    private static final long MIN_SEND_INTERVAL_TICKS = 100L;
    private static final Set<String> KNOWN_RACES = Set.of("dwarf", "elf", "orc", "merfolk", "dragon", "fairy",
            "halfdead", "serpentin", "werewolf", "aracha", "gargoyle", "human", "warlock", "mechari",
            "selenite", "cyclops");
    private static final Map<UUID, Session> SESSIONS = new ConcurrentHashMap<>();
    private static final Map<UUID, Long> LAST_SENT_TICK = new ConcurrentHashMap<>();
    private static final Map<UUID, UUID> PENDING_HANDOFFS = new ConcurrentHashMap<>();

    private RaceSelectionManager() {}

    @SubscribeEvent
    public static void loggedIn(PlayerEvent.PlayerLoggedInEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        var vars = SimpleracesModVariables.getPlayerVariables(player);
        vars.raceSelectionScreenOpen = false;
        vars.raceSelectionCompleted = vars.selected;
        SimpleracesMod.queueServerWork(LOGIN_DELAY_TICKS, () -> handleLogin(player));
    }

    @SubscribeEvent
    public static void loggedOut(PlayerEvent.PlayerLoggedOutEvent event) {
        clearPlayerSessionState(event.getEntity().getUUID());
    }

    static void clearPlayerSessionState(UUID playerId) {
        SESSIONS.remove(playerId);
        LAST_SENT_TICK.remove(playerId);
        PENDING_HANDOFFS.remove(playerId);
    }

    private static void handleLogin(ServerPlayer player) {
        if (!isConnected(player)) return;

        var vars = SimpleracesModVariables.getPlayerVariables(player);
        AlwaysOnHubCompat.BackendRole hubRole = AlwaysOnHubCompat.backendRole(player);
        if (vars.selected) {
            if (hubRole == AlwaysOnHubCompat.BackendRole.HUB) {
                primeHubHandoff(player, vars.getRaceName());
            } else if (hubRole == AlwaysOnHubCompat.BackendRole.GAMEPLAY) {
                ModMessages.sendToPlayer(player, new ClearRaceHandoffMessage(player.getUUID()));
            }
            return;
        }
        if (!SimpleRPGRacesConfiguration.FORCE_PICK.get()) return;

        if (hubRole == AlwaysOnHubCompat.BackendRole.GAMEPLAY) {
            requestGameplayHandoff(player);
        } else {
            open(player, true, "login");
        }
    }

    private static void requestGameplayHandoff(ServerPlayer player) {
        if (!isConnected(player)) return;
        var vars = SimpleracesModVariables.getPlayerVariables(player);
        if (vars.selected || vars.raceSelectionCompleted || vars.raceSelectionScreenOpen) return;

        UUID requestId = UUID.randomUUID();
        PENDING_HANDOFFS.put(player.getUUID(), requestId);
        ModMessages.sendToPlayer(player, new RequestRaceHandoffMessage(player.getUUID(), requestId));
        SimpleracesMod.queueServerWork(HANDOFF_TIMEOUT_TICKS, () -> {
            if (PENDING_HANDOFFS.remove(player.getUUID(), requestId)) {
                open(player, true, "alwaysonhub_handoff_timeout");
            }
        });
    }

    public static void acceptHandoff(ServerPlayer player, RaceHandoffClaimMessage message) {
        if (player == null || !isConnected(player)) return;
        UUID expectedRequest = PENDING_HANDOFFS.get(player.getUUID());
        if (expectedRequest == null || !expectedRequest.equals(message.requestId())) {
            SimpleracesMod.LOGGER.debug(
                    "Ignored stale Always On Hub race handoff: player={} requestId={}",
                    player.getGameProfile().getName(), message.requestId()
            );
            return;
        }
        PENDING_HANDOFFS.remove(player.getUUID(), expectedRequest);

        var vars = SimpleracesModVariables.getPlayerVariables(player);
        String race = message.raceId();
        boolean valid = AlwaysOnHubCompat.backendRole(player) == AlwaysOnHubCompat.BackendRole.GAMEPLAY
                && !vars.selected && !vars.raceSelectionCompleted
                && KNOWN_RACES.contains(race)
                && SimpleRPGRacesConfiguration.ENABLED_RACES.get().contains(race);
        if (valid) {
            applyRace(player, race);
            vars = SimpleracesModVariables.getPlayerVariables(player);
            valid = vars.selected && race.equals(vars.getRaceName());
        }

        ModMessages.sendToPlayer(player, new ClearRaceHandoffMessage(player.getUUID()));
        if (valid) {
            vars.raceSelectionCompleted = true;
            vars.raceSelectionScreenOpen = false;
            vars.syncPlayerVariables(player);
            SimpleracesMod.LOGGER.info(
                    "[SR-AOH] Imported race for {} on the gameplay backend: {}",
                    player.getGameProfile().getName(), race
            );
        } else {
            SimpleracesMod.LOGGER.debug(
                    "No valid Always On Hub race handoff for {}; opening the normal selection",
                    player.getGameProfile().getName()
            );
            open(player, true, "alwaysonhub_handoff_missing");
        }
    }

    public static void requestOptional(ServerPlayer player, String reason) {
        if (player == null) return;
        var vars = SimpleracesModVariables.getPlayerVariables(player);
        boolean mustPick = SimpleRPGRacesConfiguration.FORCE_PICK.get()
                && !vars.selected && !vars.raceSelectionCompleted;
        open(player, mustPick, reason);
    }

    public static void open(ServerPlayer player, boolean mandatory, String reason) {
        if (!isConnected(player)) return;
        var vars = SimpleracesModVariables.getPlayerVariables(player);
        vars.raceSelectionCompleted = vars.selected || vars.raceSelectionCompleted;
        boolean readOnly = !mandatory && vars.raceSelectionCompleted;
        String currentRace = vars.getRaceName();
        if ((mandatory && vars.raceSelectionCompleted) || vars.raceSelectionScreenOpen) {
            SimpleracesMod.LOGGER.debug("Suppressed duplicate race selection screen: player={} completed={} screenAlreadyOpen={}",
                    player.getGameProfile().getName(), vars.raceSelectionCompleted, vars.raceSelectionScreenOpen);
            return;
        }

        long now = player.serverLevel().getGameTime();
        long lastSent = LAST_SENT_TICK.getOrDefault(player.getUUID(), Long.MIN_VALUE / 2);
        if (mandatory && now - lastSent < MIN_SEND_INTERVAL_TICKS) {
            SimpleracesMod.LOGGER.debug("Suppressed duplicate race selection screen: player={} rateLimited=true", player.getGameProfile().getName());
            return;
        }

        List<String> allowedRaceIds = new ArrayList<>(SimpleRPGRacesConfiguration.ENABLED_RACES.get().stream()
                .filter(KNOWN_RACES::contains)
                .distinct()
                .toList());
        if (readOnly && KNOWN_RACES.contains(currentRace) && !allowedRaceIds.contains(currentRace)) {
            allowedRaceIds.add(currentRace);
        }
        List<ResourceLocation> allowed = allowedRaceIds.stream()
                .map(path -> ResourceLocation.fromNamespaceAndPath(SimpleracesMod.MODID, path))
                .toList();
        if (allowed.isEmpty()) return;

        ResourceLocation initialRace = KNOWN_RACES.contains(currentRace)
                ? ResourceLocation.fromNamespaceAndPath(SimpleracesMod.MODID, currentRace)
                : null;
        UUID sessionId = UUID.randomUUID();
        Session session = new Session(sessionId, mandatory, readOnly);
        SESSIONS.put(player.getUUID(), session);
        if (mandatory) LAST_SENT_TICK.put(player.getUUID(), now);
        ModMessages.sendToPlayer(player,
                new OpenRaceSelectionMessage(sessionId, mandatory, readOnly, initialRace, allowed));
        vars.raceSelectionScreenOpen = true;
        SimpleracesMod.LOGGER.debug("Opening race selection:\nplayer={}\nsessionId={}\nreason={}\ncurrentRace={}\nreadOnly={}\nscreenAlreadyOpen={}",
                player.getGameProfile().getName(), sessionId, reason, currentRace, readOnly, false);
    }

    public static void select(ServerPlayer player, SelectRacePayload payload) {
        if (player == null) return;
        var vars = SimpleracesModVariables.getPlayerVariables(player);
        Session session = SESSIONS.get(player.getUUID());
        boolean valid = isSelectionValid(
                session,
                vars.selected,
                vars.raceSelectionCompleted,
                payload,
                SimpleRPGRacesConfiguration.ENABLED_RACES.get());
        if (!valid) {
            SimpleracesMod.LOGGER.warn("Rejected race selection: player={} sessionId={} race={}",
                    player.getGameProfile().getName(), payload.sessionId(), payload.raceId());
            ModMessages.sendToPlayer(player, new RaceSelectionResultMessage(payload.sessionId(), false));
            return;
        }
        String race = payload.raceId().getPath();

        session.processed = true;
        applyRace(player, race);
        if (!SimpleracesModVariables.getPlayerVariables(player).selected) {
            session.processed = false;
            ModMessages.sendToPlayer(player, new RaceSelectionResultMessage(payload.sessionId(), false));
            return;
        }
        vars = SimpleracesModVariables.getPlayerVariables(player);
        vars.raceSelectionCompleted = true;
        vars.raceSelectionScreenOpen = false;
        vars.syncPlayerVariables(player);
        SESSIONS.remove(player.getUUID());
        PENDING_HANDOFFS.remove(player.getUUID());
        if (AlwaysOnHubCompat.backendRole(player) == AlwaysOnHubCompat.BackendRole.HUB) {
            primeHubHandoff(player, vars.getRaceName());
        } else {
            ModMessages.sendToPlayer(player, new ClearRaceHandoffMessage(player.getUUID()));
        }
        ModMessages.sendToPlayer(player, new RaceSelectionResultMessage(payload.sessionId(), true));
    }

    public static void closed(ServerPlayer player, UUID sessionId) {
        if (player == null) return;
        var vars = SimpleracesModVariables.getPlayerVariables(player);
        Session removed = closeSessionIfMatching(player.getUUID(), sessionId);
        if (removed == null) return;
        vars.raceSelectionScreenOpen = false;
        if (removed.mandatory && !vars.raceSelectionCompleted) {
            SimpleracesMod.queueServerWork(REOPEN_DELAY_TICKS, () -> open(player, true, "closed_without_selection"));
        }
    }

    static boolean isSelectionValid(
            Session session,
            boolean varsSelected,
            boolean varsCompleted,
            SelectRacePayload payload,
            Collection<? extends String> enabledRaces) {
        if (session == null || payload == null || payload.raceId() == null || payload.sessionId() == null) {
            return false;
        }
        String race = payload.raceId().getPath();
        return !session.readOnly
                && !varsSelected && !varsCompleted
                && session.id.equals(payload.sessionId()) && !session.processed
                && SimpleracesMod.MODID.equals(payload.raceId().getNamespace())
                && KNOWN_RACES.contains(race)
                && enabledRaces != null && enabledRaces.contains(race);
    }

    static Session closeSessionIfMatching(UUID playerId, UUID sessionId) {
        if (playerId == null || sessionId == null) return null;
        Session session = SESSIONS.get(playerId);
        if (session == null || !session.id.equals(sessionId) || session.processed) return null;
        return SESSIONS.remove(playerId, session) ? session : null;
    }

    static void putSessionForTest(UUID playerId, UUID sessionId, boolean mandatory, boolean readOnly, boolean processed) {
        Session s = new Session(sessionId, mandatory, readOnly);
        s.processed = processed;
        SESSIONS.put(playerId, s);
        LAST_SENT_TICK.put(playerId, 100L);
        PENDING_HANDOFFS.put(playerId, UUID.randomUUID());
    }

    static Session getSessionForTest(UUID playerId) {
        return SESSIONS.get(playerId);
    }

    static boolean hasAnyTrackingStateForTest(UUID playerId) {
        return SESSIONS.containsKey(playerId) || LAST_SENT_TICK.containsKey(playerId) || PENDING_HANDOFFS.containsKey(playerId);
    }

    private static void applyRace(ServerPlayer player, String race) {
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
            case "aracha" -> SelectedArachaProcedure.execute(player);
            case "gargoyle" -> SelectedGargoyleProcedure.execute(player);
            case "human" -> SelectedHumanProcedure.execute(player);
            case "warlock" -> SelectedWarlockProcedure.execute(player);
            case "mechari" -> SelectedMechariProcedure.execute(player);
            case "selenite" -> SelectedSeleniteProcedure.execute(player);
            case "cyclops" -> SelectedCyclopsProcedure.execute(player);
        }
    }

    private static void primeHubHandoff(ServerPlayer player, String race) {
        if (KNOWN_RACES.contains(race)) {
            ModMessages.sendToPlayer(player, new StoreRaceHandoffMessage(player.getUUID(), race));
            SimpleracesMod.LOGGER.debug(
                    "[SR-AOH] Primed race handoff for {} on the hub backend: {}",
                    player.getGameProfile().getName(), race
            );
        }
    }

    private static boolean isConnected(ServerPlayer player) {
        return player != null && !player.isRemoved()
                && player.server.getPlayerList().getPlayer(player.getUUID()) == player;
    }

    static final class Session {
        final UUID id;
        final boolean mandatory;
        final boolean readOnly;
        boolean processed;
        Session(UUID id, boolean mandatory, boolean readOnly) {
            this.id = id;
            this.mandatory = mandatory;
            this.readOnly = readOnly;
        }
    }
}
