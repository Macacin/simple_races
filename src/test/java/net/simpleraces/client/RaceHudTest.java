package net.simpleraces.client;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class RaceHudTest {
    @AfterEach
    void disconnect() {
        SyncVars.reset();
    }

    @Test
    void focusInterpolatesBetweenSamplesAndHonorsLockImmediately() {
        SyncVars.reset();
        SyncVars.syncCyclopsFocus(2, 50, false, -1, 10);
        assertEquals(0.01F, SyncVars.cyclopsProgress(10, 0.5F), 0.0001F);
        assertEquals(0.04F, SyncVars.cyclopsProgress(15, 0), 0.0001F);
        SyncVars.syncCyclopsFocus(50, 50, true, 42, 58);
        assertEquals(1.0F, SyncVars.cyclopsProgress(58, 0));
        SyncVars.syncCyclopsFocus(42, 50, false, -1, 60);
        assertEquals(0.92F, SyncVars.cyclopsProgress(61, 0), 0.0001F);
        SyncVars.syncCyclopsFocus(0, 50, false, -1, 72);
        assertEquals(0.0F, SyncVars.cyclopsProgress(72, 0));
    }

    @Test
    void starTimerWaitsForUpdatesAndResetsOnDisconnect() {
        SyncVars.syncSelenite(true, 4, 30, 60, 100);
        assertEquals(0.5F, SyncVars.seleniteProgress(100));
        assertEquals(0.6F, SyncVars.seleniteProgress(106), 0.0001F);
        assertEquals(0.65F, SyncVars.seleniteProgress(200), 0.0001F);
        SyncVars.syncSelenite(true, 4, 0, 60, 201);
        assertEquals(1.0F, SyncVars.seleniteProgress(240));
        SyncVars.reset();
        assertEquals(0.0F, SyncVars.seleniteProgress(250));
    }
}
