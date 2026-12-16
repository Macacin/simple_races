package net.simpleraces.mechari;

import net.minecraft.server.level.ServerPlayer;
import net.simpleraces.network.SimpleracesModVariables;
import net.simpleraces.mechari.item.MechariInnateItemService;

import java.util.Locale;
import java.util.Map;

/** Atomic, server-side progression for the single intrinsic First Mechanism. */
public final class MechariUpgradeService {
    private static final Map<String, Integer> TIER_UPGRADES = Map.of(
            "spring_net", 1,
            "brass_wings", 2,
            "precision_autopilot", 3,
            "reinforced_core", 4
    );
    private MechariUpgradeService() {
    }

    public static Result validate(ServerPlayer player, String rawUpgradeId) {
        if (player == null) {
            return Result.WRONG_RACE;
        }
        SimpleracesModVariables.PlayerVariables vars = SimpleracesModVariables.getPlayerVariables(player);
        if (!vars.mechari || !vars.selected) {
            return Result.WRONG_RACE;
        }
        if (!MechariInnateItemService.hasBoundMechanism(player)) {
            return Result.MISSING_MECHANISM;
        }

        String upgradeId = normalize(rawUpgradeId);
        Integer targetTier = TIER_UPGRADES.get(upgradeId);
        if (targetTier != null) {
            if (vars.mechariUpgradeTier >= targetTier) {
                return Result.ALREADY_INSTALLED;
            }
            return vars.mechariUpgradeTier == targetTier - 1 ? Result.SUCCESS : Result.TIER_LOCKED;
        }

        MechariModule module = MechariModule.fromUpgradeId(upgradeId);
        if (module != null) {
            if (vars.mechariUpgradeTier < module.requiredTier()) {
                return Result.TIER_LOCKED;
            }
            return module.installed(vars.mechariInstalledModules)
                    ? Result.ALREADY_INSTALLED
                    : Result.SUCCESS;
        }
        return Result.UNKNOWN_UPGRADE;
    }

    /**
     * Applies an upgrade only after re-validating the current canonical state.
     * A station should call this before consuming its recipe inputs and consume
     * only when {@link Result#SUCCESS} is returned.
     */
    public static Result apply(ServerPlayer player, String rawUpgradeId) {
        Result validation = validate(player, rawUpgradeId);
        if (validation != Result.SUCCESS) {
            return validation;
        }

        String upgradeId = normalize(rawUpgradeId);
        SimpleracesModVariables.PlayerVariables vars = SimpleracesModVariables.getPlayerVariables(player);
        Integer targetTier = TIER_UPGRADES.get(upgradeId);
        if (targetTier != null) {
            vars.mechariUpgradeTier = targetTier;
        } else {
            MechariModule module = MechariModule.fromUpgradeId(upgradeId);
            if (module == null) {
                return Result.UNKNOWN_UPGRADE;
            }
            vars.mechariInstalledModules = MechariModule.sanitize(vars.mechariInstalledModules | module.bit());
        }
        vars.syncPlayerVariables(player);
        MechariInnateItemService.refreshBoundStack(player);
        return Result.SUCCESS;
    }

    public static int targetTier(String rawUpgradeId) {
        return TIER_UPGRADES.getOrDefault(normalize(rawUpgradeId), -1);
    }

    public static MechariModule targetModule(String rawUpgradeId) {
        return MechariModule.fromUpgradeId(normalize(rawUpgradeId));
    }

    /** Tier shown by station/JEI previews for either a tier or module upgrade. */
    public static int previewTier(String rawUpgradeId) {
        int targetTier = targetTier(rawUpgradeId);
        if (targetTier >= 0) {
            return targetTier;
        }
        MechariModule module = targetModule(rawUpgradeId);
        return module == null ? 0 : module.requiredTier();
    }

    private static String normalize(String upgradeId) {
        return upgradeId == null ? "" : upgradeId.trim().toLowerCase(Locale.ROOT);
    }

    public enum Result {
        SUCCESS("success"),
        WRONG_RACE("wrong_race"),
        MISSING_MECHANISM("missing_mechanism"),
        TIER_LOCKED("tier_locked"),
        ALREADY_INSTALLED("already_installed"),
        UNKNOWN_UPGRADE("unknown");

        private final String translationSuffix;

        Result(String translationSuffix) {
            this.translationSuffix = translationSuffix;
        }

        public String translationSuffix() {
            return translationSuffix;
        }
    }
}
