package net.simpleraces.network;

import net.minecraft.resources.ResourceLocation;
import net.simpleraces.SimpleracesMod;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class RaceSelectionManagerValidationTest {

    @Test
    void rejectsInvalidSessionReadOnlyAlreadySelectedBadNamespaceUnknownAndDisabledRaces() {
        UUID sid = UUID.randomUUID();
        UUID otherSid = UUID.randomUUID();
        List<String> enabled = List.of("dwarf", "elf", "human");
        ResourceLocation elf = ResourceLocation.fromNamespaceAndPath(SimpleracesMod.MODID, "elf");

        RaceSelectionManager.Session validSession = new RaceSelectionManager.Session(sid, true, false);
        assertTrue(RaceSelectionManager.isSelectionValid(
                validSession, false, false, new SelectRacePayload(elf, sid), enabled));

        // Null or mismatched sessionId
        assertFalse(RaceSelectionManager.isSelectionValid(
                null, false, false, new SelectRacePayload(elf, sid), enabled));
        assertFalse(RaceSelectionManager.isSelectionValid(
                validSession, false, false, new SelectRacePayload(elf, otherSid), enabled));

        // readOnly session
        RaceSelectionManager.Session readOnlySession = new RaceSelectionManager.Session(sid, false, true);
        assertFalse(RaceSelectionManager.isSelectionValid(
                readOnlySession, false, false, new SelectRacePayload(elf, sid), enabled));

        // Already processed session
        RaceSelectionManager.Session processedSession = new RaceSelectionManager.Session(sid, true, false);
        processedSession.processed = true;
        assertFalse(RaceSelectionManager.isSelectionValid(
                processedSession, false, false, new SelectRacePayload(elf, sid), enabled));

        // vars.selected == true or vars.raceSelectionCompleted == true
        assertFalse(RaceSelectionManager.isSelectionValid(
                validSession, true, false, new SelectRacePayload(elf, sid), enabled));
        assertFalse(RaceSelectionManager.isSelectionValid(
                validSession, false, true, new SelectRacePayload(elf, sid), enabled));

        // Non-simpleraces namespace
        ResourceLocation wrongNs = ResourceLocation.fromNamespaceAndPath("minecraft", "zombie");
        assertFalse(RaceSelectionManager.isSelectionValid(
                validSession, false, false, new SelectRacePayload(wrongNs, sid), enabled));

        // Unknown race id in simpleraces namespace
        ResourceLocation unknown = ResourceLocation.fromNamespaceAndPath(SimpleracesMod.MODID, "hacked");
        assertFalse(RaceSelectionManager.isSelectionValid(
                validSession, false, false, new SelectRacePayload(unknown, sid), List.of("hacked", "elf")));

        // Known race disabled in ENABLED_RACES
        ResourceLocation orc = ResourceLocation.fromNamespaceAndPath(SimpleracesMod.MODID, "orc");
        assertFalse(RaceSelectionManager.isSelectionValid(
                validSession, false, false, new SelectRacePayload(orc, sid), enabled));
    }

    @Test
    void closeSessionAndLogoutCleanupDoNotLeakSessions() {
        UUID playerId = UUID.randomUUID();
        UUID sid = UUID.randomUUID();
        UUID wrongSid = UUID.randomUUID();

        RaceSelectionManager.putSessionForTest(playerId, sid, true, false, false);
        assertTrue(RaceSelectionManager.hasAnyTrackingStateForTest(playerId));

        // Mismatched sessionId must not close active session
        assertNull(RaceSelectionManager.closeSessionIfMatching(playerId, wrongSid));
        assertNotNull(RaceSelectionManager.getSessionForTest(playerId));

        // Matching sessionId removes SESSIONS entry cleanly
        RaceSelectionManager.Session removed = RaceSelectionManager.closeSessionIfMatching(playerId, sid);
        assertNotNull(removed);
        assertTrue(removed.mandatory);
        assertNull(RaceSelectionManager.getSessionForTest(playerId));

        // Logout wipes all per-player tracking maps (SESSIONS, LAST_SENT_TICK, PENDING_HANDOFFS)
        RaceSelectionManager.clearPlayerSessionState(playerId);
        assertFalse(RaceSelectionManager.hasAnyTrackingStateForTest(playerId));

        // Processed sessions are not removed by closeSessionIfMatching
        RaceSelectionManager.putSessionForTest(playerId, sid, true, false, true);
        assertNull(RaceSelectionManager.closeSessionIfMatching(playerId, sid));
        RaceSelectionManager.clearPlayerSessionState(playerId);
        assertFalse(RaceSelectionManager.hasAnyTrackingStateForTest(playerId));
    }
}
