package net.simpleraces.compat;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class PehkuiCompatScaleTest {
    @Test
    void computesExpectedScaleDeltasAndAspectRatiosForAllRaces() {
        // Uniform / default races
        assertEquals(0.0D, PehkuiCompat.computeScaleDelta(1.0F), 1.0E-6D);
        assertEquals(1.0F, PehkuiCompat.horizontalAspectRatio(1.0F, 1.0F), 1.0E-5F);
        assertEquals(-0.2D, PehkuiCompat.computeScaleDelta(0.8F), 1.0E-5D);
        assertEquals(1.0F, PehkuiCompat.horizontalAspectRatio(0.8F, 0.8F), 1.0E-5F);
        assertEquals(-0.5D, PehkuiCompat.computeScaleDelta(0.5F), 1.0E-5D);
        assertEquals(1.0F, PehkuiCompat.horizontalAspectRatio(0.5F, 0.5F), 1.0E-5F);

        // Non-uniform width/height races preserve visual aspect ratio cleanly
        assertEquals(0.2D, PehkuiCompat.computeScaleDelta(1.2F), 1.0E-5D);
        assertEquals(1.1F / 1.2F, PehkuiCompat.horizontalAspectRatio(1.2F, 1.1F), 1.0E-5F); // orc
        assertEquals(0.9F, PehkuiCompat.horizontalAspectRatio(1.0F, 0.9F), 1.0E-5F);         // elf
        assertEquals(1.12F / 1.10F, PehkuiCompat.horizontalAspectRatio(1.10F, 1.12F), 1.0E-5F); // cyclops
        assertEquals(1.2F / 1.25F, PehkuiCompat.horizontalAspectRatio(1.25F, 1.2F), 1.0E-5F); // werewolf beast
    }

    @Test
    void clampsInvalidAndOutOfRangeScalesSafely() {
        assertEquals(1.0F, PehkuiCompat.clampScale(Float.NaN));
        assertEquals(1.0F, PehkuiCompat.clampScale(Float.POSITIVE_INFINITY));
        assertEquals(1.0F, PehkuiCompat.clampScale(-2.0F));
        assertEquals(0.25F, PehkuiCompat.clampScale(0.01F));
        assertEquals(4.0F, PehkuiCompat.clampScale(25.0F));
    }
}
