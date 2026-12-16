package net.simpleraces.client;

import net.minecraft.resources.ResourceLocation;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Dependency-free unit tests for RaceSelectionPreloader manifest and incremental queue behavior. */
public final class RaceSelectionPreloaderTest {
    public static void main(String[] args) {
        testManifestIntegrity();
        testDeferredIncrementalPlanAndDrain();
        testSeleniteImmediateIncludesStar();
        testReloadEpochResetsLoadedAndPending();
        System.out.println("RaceSelectionPreloaderTest: all 4 test groups passed");
    }

    private static void testManifestIntegrity() {
        List<ResourceLocation> manifest = RaceSelectionPreloader.getManifestTextures();
        check(manifest.size() == 68, "manifest has exact 68 textures, got " + manifest.size());
        Set<ResourceLocation> unique = new HashSet<>(manifest);
        check(unique.size() == 68, "manifest has 68 unique textures");
    }

    private static void testDeferredIncrementalPlanAndDrain() {
        RaceSelectionPreloader.resetForReload();
        List<ResourceLocation> immediate = RaceSelectionPreloader.planScreenPreload("eng", "arachna");
        check(immediate.size() == 13, "immediate frame-1 preload has 13 textures (11 UI + card + skin), got " + immediate.size());
        check(immediate.contains(ResourceLocation.fromNamespaceAndPath("simpleraces", "textures/screens/ui/detail_frame.png")),
                "immediate includes the shared card frame");
        check(immediate.contains(ResourceLocation.fromNamespaceAndPath("simpleraces", "textures/screens/ui/race_scenery.png")),
                "immediate includes the race scenery atlas");
        check(immediate.contains(ResourceLocation.fromNamespaceAndPath("simpleraces", "textures/screens/ui/grid_frame_eng.png")),
                "immediate includes active locale grid frame");
        check(immediate.contains(ResourceLocation.fromNamespaceAndPath("simpleraces", "textures/screens/eng/arachna.png")),
                "immediate includes initial race card");
        check(immediate.contains(ResourceLocation.fromNamespaceAndPath("simpleraces", "textures/entities/arachna.png")),
                "immediate includes initial race skin");
        check(!immediate.contains(ResourceLocation.fromNamespaceAndPath("simpleraces", "textures/screens/ru/arachna.png")),
                "immediate does not preload inactive locale");

        // Remaining active-locale cards (15) + remaining skins/star (16) = 31 pending
        int pendingAfterFirstOpen = RaceSelectionPreloader.getPendingCount();
        check(pendingAfterFirstOpen == 31, "expected 31 pending textures, got " + pendingAfterFirstOpen);

        // Drain incrementally 3 per frame
        List<ResourceLocation> drained = new ArrayList<>();
        int steps = 0;
        while (RaceSelectionPreloader.getPendingCount() > 0) {
            int batchSize = RaceSelectionPreloader.drainPending(3, drained::add);
            check(batchSize >= 1 && batchSize <= 3, "each step drains 1..3 items");
            steps++;
        }
        check(steps == 11, "31 items drained in 11 steps of max 3");
        check(drained.size() == 31, "total drained == 31");
        check(RaceSelectionPreloader.drainPending(3, drained::add) == 0, "draining empty queue returns 0");

        Set<ResourceLocation> allLoaded = new HashSet<>(immediate);
        allLoaded.addAll(drained);
        check(allLoaded.size() == 44, "no overlap between immediate (13) and queued (31)");
        check(RaceSelectionPreloader.getLoadedCount() == 44, "loaded count tracked as 44");

        // Re-opening screen in same epoch does not reload already-loaded textures
        List<ResourceLocation> reopenImmediate = RaceSelectionPreloader.planScreenPreload("eng", "elf");
        check(reopenImmediate.isEmpty(), "re-opening in same epoch after full drain requires 0 reloads");
        check(RaceSelectionPreloader.getPendingCount() == 0, "re-opening in same epoch leaves 0 pending");
    }

    private static void testSeleniteImmediateIncludesStar() {
        RaceSelectionPreloader.resetForReload();
        List<ResourceLocation> immediate = RaceSelectionPreloader.planScreenPreload("ru", "selenite");
        check(immediate.size() == 14, "selenite immediate preload includes star texture (14), got " + immediate.size());
        check(immediate.contains(ResourceLocation.fromNamespaceAndPath("simpleraces", "textures/entities/selenite_star.png")),
                "selenite immediate includes selenite_star.png");
        check(RaceSelectionPreloader.getPendingCount() == 30, "remaining pending == 30 after selenite immediate");
    }

    private static void testReloadEpochResetsLoadedAndPending() {
        long epoch1 = RaceSelectionPreloader.resetForReload();
        RaceSelectionPreloader.planScreenPreload("eng", "dwarf");
        check(RaceSelectionPreloader.getPendingCount() == 31, "pending populated before reload");

        long epoch2 = RaceSelectionPreloader.resetForReload();
        check(epoch2 == epoch1 + 1, "reload increments epoch");
        check(RaceSelectionPreloader.getPendingCount() == 0, "reload clears pending queue");
        check(RaceSelectionPreloader.getLoadedCount() == 0, "reload clears loaded set");

        List<ResourceLocation> freshImmediate = RaceSelectionPreloader.planScreenPreload("eng", "dwarf");
        check(freshImmediate.size() == 13, "new epoch preloads immediate textures cleanly");
    }

    private static void check(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
    }
}
