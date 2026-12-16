package net.simpleraces.client.gui;

import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class RaceCatalogTest {

    @Test
    void catalogCoversAll16RacesAnd48UniquePreviewIds() {
        assertEquals(16, RaceCatalog.RACE_ORDER.size());
        Set<String> seenRaces = new HashSet<>();
        Set<RaceSkillPreviewRenderer.PreviewId> seenPreviews = new HashSet<>();
        Set<String> seenClips = new HashSet<>();

        for (String id : RaceCatalog.RACE_ORDER) {
            assertTrue(seenRaces.add(id), "Duplicate race in RACE_ORDER: " + id);
            RaceCatalog.RaceEntry entry = RaceCatalog.get(id);
            assertNotNull(entry, id);
            assertEquals(id, entry.id());
            assertNotNull(entry.abilities());
            assertEquals(3, entry.abilities().size(), "Expected 3 abilities for " + id);

            for (RaceCatalog.AbilityEntry ab : entry.abilities()) {
                assertNotNull(ab.kind());
                assertNotNull(ab.previewId());
                assertTrue(seenPreviews.add(ab.previewId()), "Duplicate PreviewId: " + ab.previewId());
                assertNotNull(ab.previewId().clipName());
                assertFalse(ab.previewId().clipName().isBlank());
                assertTrue(seenClips.add(ab.previewId().clipName()), "Duplicate clipName: " + ab.previewId().clipName());
                assertNotNull(ab.titleKey());
                assertFalse(ab.titleKey().isBlank());
                assertNotNull(ab.summaryKey());
                assertFalse(ab.summaryKey().isBlank());
            }
        }

        assertEquals(48, RaceSkillPreviewRenderer.PreviewId.values().length);
        assertEquals(48, seenPreviews.size());
        assertEquals(Set.of(RaceSkillPreviewRenderer.PreviewId.values()), seenPreviews);
        assertEquals("human", RaceCatalog.get("nonexistent_race").id());
    }
}
