package net.simpleraces.client.tooltip;

import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterClientTooltipComponentFactoriesEvent;
import net.simpleraces.SimpleracesMod;
import net.simpleraces.mechari.item.FirstMechanismTooltip;

/** Registers the client renderer without loading client classes on a server. */
@EventBusSubscriber(modid = SimpleracesMod.MODID, bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class FirstMechanismTooltipClientRegistration {
    private FirstMechanismTooltipClientRegistration() {
    }

    @SubscribeEvent
    public static void registerTooltipComponentFactories(
            RegisterClientTooltipComponentFactoriesEvent event
    ) {
        event.register(FirstMechanismTooltip.class, FirstMechanismClientTooltip::new);
    }
}
