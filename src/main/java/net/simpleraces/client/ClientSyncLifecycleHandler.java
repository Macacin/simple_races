package net.simpleraces.client;

import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.simpleraces.compat.PehkuiCompat;

/** Clears connection-local HUD state before packets for a new session arrive. */
@EventBusSubscriber(modid = "simpleraces", value = Dist.CLIENT)
public final class ClientSyncLifecycleHandler {
    private ClientSyncLifecycleHandler() {
    }

    @SubscribeEvent
    public static void onLoggingIn(ClientPlayerNetworkEvent.LoggingIn event) {
        SyncVars.reset();
        PehkuiCompat.clearClientCache();
    }

    @SubscribeEvent
    public static void onLoggingOut(ClientPlayerNetworkEvent.LoggingOut event) {
        SyncVars.reset();
        PehkuiCompat.clearClientCache();
    }
}
