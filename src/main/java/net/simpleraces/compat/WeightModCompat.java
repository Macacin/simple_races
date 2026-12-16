package net.simpleraces.compat;

import net.neoforged.bus.api.Event;
import net.neoforged.neoforge.common.NeoForge;
import net.simpleraces.SimpleracesMod;
import net.simpleraces.procedures.race.ArachaRaceMechanics;

/** Optional WeightMod hook which never links its classes during normal mod loading. */
public final class WeightModCompat {
    private static final String ARMOR_WEIGHT_EVENT =
            "com.jabroni.weightmod.event.ArmorWeightCalculationEvent";

    private WeightModCompat() {
    }

    public static void register() {
        try {
            Class<?> rawEvent = Class.forName(ARMOR_WEIGHT_EVENT, false,
                    WeightModCompat.class.getClassLoader());
            if (!Event.class.isAssignableFrom(rawEvent)) {
                SimpleracesMod.LOGGER.warn(
                        "WeightMod event uses an incompatible event bus; armor-weight integration is disabled");
                return;
            }
            registerEvent(rawEvent.asSubclass(Event.class));
            SimpleracesMod.LOGGER.info("WeightMod armor-weight integration enabled");
        } catch (ClassNotFoundException ignored) {
            // WeightMod is optional.
        } catch (LinkageError error) {
            SimpleracesMod.LOGGER.warn(
                    "WeightMod classes are present but incompatible; armor-weight integration is disabled", error);
        }
    }

    private static <T extends Event> void registerEvent(Class<T> eventType) {
        NeoForge.EVENT_BUS.addListener(eventType, ArachaRaceMechanics::onArmorWeightCalculation);
    }
}
