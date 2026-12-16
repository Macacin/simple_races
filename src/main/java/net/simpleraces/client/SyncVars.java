package net.simpleraces.client;

public class SyncVars {
    public static int heat = 0;
    public static int maxHeat = 100;
    public static boolean overheated = false;

    public static int overheatTicks = 0;
    public static int maxOverheatTicks = 1;
    public static int dragonWaterExposureTicks = 0;
    public static int maxDragonWaterExposureTicks = 1;

    public static boolean werewolf;

    public static int fairyFlightBar = 0;
    public static int maxFairyFlight = 1;
    public static boolean isFairyRecovering = false;
    public static int gargoyleStance = 1;
    public static int gargoylePetrification = 0;
    public static int gargoyleStanceTime = 0;
    public static int gargoyleMaxStanceTime = 1;
    public static boolean elfNatureEffectActive = false;
    public static boolean orcSleepEffectActive = false;

    public static boolean seleniteNearStar = false;
    public static int seleniteActiveStars = 0;
    public static int seleniteTicksToNextStar = 300;
    public static int seleniteMaxIntervalTicks = 300;

    private static int seleniteSyncTick = -1;
    private static int cyclopsSyncTick;
    private static int previousFocusTicks;
    public static int cyclopsFocusTicks = 0;
    public static int cyclopsMaxFocusTicks = 50;
    public static boolean cyclopsFocused = false;
    public static int cyclopsLockedTargetId = -1;

    public static void syncHeat(int heatIn, int maxHeatIn, boolean overheatedIn,
                                int overheatTicksIn, int maxOverheatTicksIn,
                                int waterExposureTicksIn, int maxWaterExposureTicksIn) {
        heat = heatIn;
        maxHeat = Math.max(1, maxHeatIn);
        overheated = overheatedIn;

        overheatTicks = Math.max(0, overheatTicksIn);
        maxOverheatTicks = Math.max(1, maxOverheatTicksIn);
        maxDragonWaterExposureTicks = Math.max(1, maxWaterExposureTicksIn);
        dragonWaterExposureTicks = Math.max(0,
                Math.min(waterExposureTicksIn, maxDragonWaterExposureTicks));
    }

    public static void reset() {
        heat = 0;
        maxHeat = 100;
        overheated = false;
        overheatTicks = 0;
        maxOverheatTicks = 1;
        dragonWaterExposureTicks = 0;
        maxDragonWaterExposureTicks = 1;
        werewolf = false;
        fairyFlightBar = 0;
        maxFairyFlight = 1;
        isFairyRecovering = false;
        gargoyleStance = 1;
        gargoylePetrification = 0;
        gargoyleStanceTime = 0;
        gargoyleMaxStanceTime = 1;
        elfNatureEffectActive = false;
        orcSleepEffectActive = false;
        seleniteNearStar = false;
        seleniteActiveStars = 0;
        seleniteTicksToNextStar = 300;
        seleniteMaxIntervalTicks = 300;
        seleniteSyncTick = -1;
        cyclopsSyncTick = 0;
        previousFocusTicks = 0;
        cyclopsFocusTicks = 0;
        cyclopsMaxFocusTicks = 50;
        cyclopsFocused = false;
        cyclopsLockedTargetId = -1;
    }

    public static void syncWerewolf(boolean isWerewolf) {
        werewolf = isWerewolf;
    }

    public static void syncFairyFlight(int flightBar, int maxFlight, boolean recovering) {
        maxFairyFlight = Math.max(1, maxFlight);
        fairyFlightBar = Math.max(0, Math.min(flightBar, maxFairyFlight));
        isFairyRecovering = recovering;
    }

    public static void syncGargoyle(int stance, int petrification, int stanceTime, int maxStanceTime) {
        gargoyleStance = stance;
        gargoylePetrification = petrification;
        gargoyleStanceTime = Math.max(0, stanceTime);
        gargoyleMaxStanceTime = Math.max(1, maxStanceTime);
    }

    public static void syncAmbientEffects(boolean elfNatureActive, boolean orcSleepActive) {
        elfNatureEffectActive = elfNatureActive;
        orcSleepEffectActive = orcSleepActive;
    }

    public static void syncSelenite(boolean nearStar, int activeStars, int ticksToNextStar, int maxIntervalTicks, int clientTick) {
        seleniteSyncTick = clientTick;
        seleniteNearStar = nearStar;
        seleniteActiveStars = Math.max(0, activeStars);
        seleniteMaxIntervalTicks = Math.max(1, maxIntervalTicks);
        seleniteTicksToNextStar = Math.max(0, Math.min(ticksToNextStar, seleniteMaxIntervalTicks));
    }

    /** Advance between ten-tick samples, without continuing to fill after a connection stalls. */
    public static float seleniteProgress(int tick) {
        if (seleniteSyncTick < 0) return 0.0F;
        int elapsed = Math.clamp(tick - seleniteSyncTick, 0, 9);
        int remaining = Math.max(0, seleniteTicksToNextStar - elapsed);
        return 1.0F - remaining / (float) seleniteMaxIntervalTicks;
    }

    public static void syncCyclopsFocus(int focusTicks, int maxFocusTicks, boolean focused, int lockedTargetId, int clientTick) {
        previousFocusTicks = cyclopsFocusTicks;
        cyclopsSyncTick = clientTick;
        cyclopsMaxFocusTicks = Math.max(1, maxFocusTicks);
        cyclopsFocusTicks = Math.max(0, Math.min(focusTicks, cyclopsMaxFocusTicks));
        cyclopsFocused = focused;
        cyclopsLockedTargetId = lockedTargetId;
    }

    /** Interpolate the two-tick server samples in both directions, including release. */
    public static float cyclopsProgress(int tick, float partial) {
        if (cyclopsFocused) return 1.0F;
        if (cyclopsFocusTicks == 0) return 0.0F;
        float t = Math.clamp((tick - cyclopsSyncTick + partial) / 2.0F, 0.0F, 1.0F);
        float ticks = previousFocusTicks + (cyclopsFocusTicks - previousFocusTicks) * t;
        return Math.min(1.0F, ticks / cyclopsMaxFocusTicks);
    }
}




