package net.simpleraces.mechari;

import net.simpleraces.network.SimpleracesModVariables;

import java.util.Locale;

/**
 * Permanent modules installed into a Mechari's First Mechanism.
 *
 * <p>The bit mask is canonical player progression. Keeping the catalogue here
 * gives the station, item tooltip, and construct AI one shared source of truth.</p>
 */
public enum MechariModule {
    RESONANT_LURE("module_resonant_lure", 1 << 0, 1),
    ARC_NET("module_arc_net", 1 << 1, 1),
    HUNTER_OPTICS("module_hunter_optics", 1 << 2, 2),
    GUARDIAN_GYRO("module_guardian_gyro", 1 << 3, 2),
    RAZOR_WINGS("module_razor_wings", 1 << 4, 3),
    RECOVERY_SPOOL("module_recovery_spool", 1 << 5, 4);

    public static final int ALL_MASK;

    static {
        int mask = 0;
        for (MechariModule module : values()) {
            mask |= module.bit;
        }
        ALL_MASK = mask;
    }

    private final String upgradeId;
    private final int bit;
    private final int requiredTier;

    MechariModule(String upgradeId, int bit, int requiredTier) {
        this.upgradeId = upgradeId;
        this.bit = bit;
        this.requiredTier = requiredTier;
    }

    public String upgradeId() {
        return upgradeId;
    }

    public String translationKey() {
        return "upgrade.simpleraces.mechari." + upgradeId;
    }

    public String effectTranslationKey() {
        return "tooltip.simpleraces.first_mechanism.module_effect." + upgradeId;
    }

    public int bit() {
        return bit;
    }

    public int requiredTier() {
        return requiredTier;
    }

    public boolean installed(int moduleMask) {
        return (sanitize(moduleMask) & bit) != 0;
    }

    public static int sanitize(int moduleMask) {
        return moduleMask & ALL_MASK;
    }

    public static int count(int moduleMask) {
        return Integer.bitCount(sanitize(moduleMask));
    }

    public static boolean has(SimpleracesModVariables.PlayerVariables vars, MechariModule module) {
        return vars != null && module != null && module.installed(vars.mechariInstalledModules);
    }

    public static MechariModule fromUpgradeId(String rawUpgradeId) {
        String upgradeId = rawUpgradeId == null ? "" : rawUpgradeId.trim().toLowerCase(Locale.ROOT);
        for (MechariModule module : values()) {
            if (module.upgradeId.equals(upgradeId)) {
                return module;
            }
        }

        // Data-pack compatibility with the three names used by early test builds.
        return switch (upgradeId) {
            case "module_hunter" -> HUNTER_OPTICS;
            case "module_trickster" -> ARC_NET;
            case "module_interceptor" -> RAZOR_WINGS;
            default -> null;
        };
    }

    /** Converts the old one-string specialisation to the equivalent module bit. */
    public static int migrateLegacyModule(String legacyModule) {
        if (legacyModule == null) {
            return 0;
        }
        return switch (legacyModule.trim().toLowerCase(Locale.ROOT)) {
            case "hunter" -> HUNTER_OPTICS.bit;
            case "trickster" -> ARC_NET.bit;
            case "interceptor" -> RAZOR_WINGS.bit;
            default -> 0;
        };
    }
}
