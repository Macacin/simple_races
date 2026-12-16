package net.simpleraces.mechari.station;

import net.minecraft.world.item.CreativeModeTabs;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import net.neoforged.neoforge.items.wrapper.SidedInvWrapper;

/**
 * Single integration point for the Mechari station feature.
 *
 * <p>Call {@link #register(IEventBus)} once from the mod constructor. Keeping
 * this bootstrap separate prevents the station from spreading registrations
 * through the generated MCreator registry classes.</p>
 */
public final class MechariStationBootstrap {
    private MechariStationBootstrap() {
    }

    public static void register(IEventBus modEventBus) {
        MechariStationRegistries.BLOCKS.register(modEventBus);
        MechariStationRegistries.ITEMS.register(modEventBus);
        MechariStationRegistries.BLOCK_ENTITY_TYPES.register(modEventBus);
        MechariStationRegistries.MENUS.register(modEventBus);
        MechariStationRegistries.RECIPE_TYPES.register(modEventBus);
        MechariStationRegistries.RECIPE_SERIALIZERS.register(modEventBus);
        modEventBus.addListener(MechariStationBootstrap::registerCapabilities);
        modEventBus.addListener(MechariStationBootstrap::addCreativeTabContents);
    }

    private static void registerCapabilities(RegisterCapabilitiesEvent event) {
        event.registerBlockEntity(
                Capabilities.ItemHandler.BLOCK,
                MechariStationRegistries.MECHARI_UPGRADE_STATION_BLOCK_ENTITY.get(),
                SidedInvWrapper::new
        );
    }

    private static void addCreativeTabContents(BuildCreativeModeTabContentsEvent event) {
        if (CreativeModeTabs.FUNCTIONAL_BLOCKS.equals(event.getTabKey())) {
            event.accept(MechariStationRegistries.MECHARI_UPGRADE_STATION_ITEM.get());
        }
    }
}
