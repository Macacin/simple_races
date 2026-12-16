package net.simpleraces.mechari.station.client;

import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;
import net.simpleraces.SimpleracesMod;
import net.simpleraces.mechari.station.MechariStationRegistries;

@EventBusSubscriber(modid = SimpleracesMod.MODID, bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class MechariStationClientEvents {
    private MechariStationClientEvents() {
    }

    @SubscribeEvent
    public static void registerScreens(RegisterMenuScreensEvent event) {
        event.register(
                MechariStationRegistries.MECHARI_UPGRADE_STATION_MENU.get(),
                MechariUpgradeStationScreen::new
        );
    }
}
