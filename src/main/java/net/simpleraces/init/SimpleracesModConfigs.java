package net.simpleraces.init;

import net.neoforged.fml.ModContainer;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.fml.event.config.ModConfigEvent;
import net.simpleraces.configuration.RaceListMigration;
import net.simpleraces.configuration.SimpleRPGRacesConfiguration;
import net.simpleraces.SimpleracesMod;

public final class SimpleracesModConfigs {
	private static final String COMMON_CONFIG_FILE = "simpleraces-common.toml";

	private SimpleracesModConfigs() {
	}

	public static void onConfigLoading(ModConfigEvent.Loading event) {
		if (event.getConfig().getSpec() != SimpleRPGRacesConfiguration.SPEC) return;
		int version = SimpleRPGRacesConfiguration.RACE_LIST_VERSION.get();
		if (version >= RaceListMigration.CURRENT_VERSION) return;
		var previous = SimpleRPGRacesConfiguration.ENABLED_RACES.get();
		var upgraded = RaceListMigration.upgrade(previous, version);
		if (!upgraded.equals(previous)) {
			SimpleRPGRacesConfiguration.ENABLED_RACES.set(upgraded);
			SimpleracesMod.LOGGER.info("Updated legacy default enabled_races to v{}: {}", RaceListMigration.CURRENT_VERSION, upgraded);
		}
		// Persist even for custom lists so later deliberate exclusions stay intact.
		SimpleRPGRacesConfiguration.RACE_LIST_VERSION.set(RaceListMigration.CURRENT_VERSION);
		SimpleRPGRacesConfiguration.SPEC.save();
	}

	public static void register(ModContainer modContainer) {
		modContainer.registerConfig(
				ModConfig.Type.COMMON,
				SimpleRPGRacesConfiguration.SPEC,
				COMMON_CONFIG_FILE
		);
	}
}
