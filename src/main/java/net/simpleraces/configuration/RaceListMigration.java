package net.simpleraces.configuration;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Upgrades saved default lists without replacing administrator-customized lists. */
public final class RaceListMigration {
    public static final int CURRENT_VERSION = 2;

    private static final Set<String> LEGACY_DEFAULT_V0 = Set.of("dwarf", "elf", "orc", "merfolk",
            "dragon", "fairy", "halfdead", "serpentin", "werewolf", "aracha", "gargoyle", "human", "warlock");
    private static final Set<String> LEGACY_DEFAULT_V1 = Set.of("dwarf", "elf", "orc", "merfolk",
            "dragon", "fairy", "halfdead", "serpentin", "werewolf", "aracha", "gargoyle", "human", "warlock",
            "mechari");

    private RaceListMigration() {}

    public static List<String> upgrade(List<? extends String> races, int version) {
        List<String> result = new ArrayList<>(races);
        // A valid old list is never corrected by ModConfigSpec just because its
        // default gained new races. Only migrate complete previous defaults.
        if (version == 0 && result.size() == LEGACY_DEFAULT_V0.size()
                && new HashSet<>(result).equals(LEGACY_DEFAULT_V0)) {
            result.add("mechari");
        }
        if (version < 2 && result.size() == LEGACY_DEFAULT_V1.size()
                && new HashSet<>(result).equals(LEGACY_DEFAULT_V1)) {
            result.add("selenite");
            result.add("cyclops");
        }
        return List.copyOf(result);
    }
}
