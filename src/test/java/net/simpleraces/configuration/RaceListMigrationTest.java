package net.simpleraces.configuration;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Dependency-free regression tests; run with raceListMigrationTest. */
public final class RaceListMigrationTest {
    public static void main(String[] args) {
        List<String> legacyV0 = List.of("dwarf", "elf", "orc", "merfolk", "dragon", "fairy",
                "halfdead", "serpentin", "werewolf", "aracha", "gargoyle", "human", "warlock");
        List<String> legacyV1 = new ArrayList<>(legacyV0);
        legacyV1.add("mechari");
        List<String> currentV2 = new ArrayList<>(legacyV1);
        currentV2.add("selenite");
        currentV2.add("cyclops");

        check(RaceListMigration.upgrade(legacyV0, 0).equals(currentV2), "v0 default gains Catfolk, Selenite, Cyclops");
        check(RaceListMigration.upgrade(legacyV1, 1).equals(currentV2), "v1 default gains Selenite and Cyclops");
        var reordered = new ArrayList<>(legacyV0);
        Collections.reverse(reordered);
        List<String> upgradedReordered = RaceListMigration.upgrade(reordered, 0);
        check(upgradedReordered.contains("mechari") && upgradedReordered.contains("selenite") && upgradedReordered.contains("cyclops"),
                "order independent");
        check(RaceListMigration.upgrade(currentV2, 0).equals(currentV2), "current default unchanged");
        check(RaceListMigration.upgrade(currentV2, 2).equals(currentV2), "v2 list unchanged");
        check(RaceListMigration.upgrade(legacyV0, 1).equals(legacyV0), "explicit v1 exclusion of mechari preserved");
        check(RaceListMigration.upgrade(legacyV1, 2).equals(legacyV1), "explicit v2 exclusion of new races preserved");
        check(RaceListMigration.upgrade(List.of("human"), 0).equals(List.of("human")), "custom allowlist preserved");
        check(RaceListMigration.upgrade(List.of(), 0).isEmpty(), "empty allowlist preserved");
        var duplicate = new ArrayList<>(legacyV0);
        duplicate.set(0, "elf");
        check(RaceListMigration.upgrade(duplicate, 0).equals(duplicate), "duplicate is not a default");
        check(!legacyV0.contains("mechari"), "input remains unchanged");
        System.out.println("Race list migration: 11 regression checks passed");
    }

    private static void check(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }
}
