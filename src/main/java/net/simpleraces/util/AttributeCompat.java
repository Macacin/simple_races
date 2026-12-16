package net.simpleraces.util;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public final class AttributeCompat {
    // Race mechanics look modifiers up by these ids every tick; building them parses and validates a string.
    private static final Map<UUID, ResourceLocation> IDS = new ConcurrentHashMap<>();

    private AttributeCompat() {
    }

    public static ResourceLocation id(UUID uuid) {
        return IDS.computeIfAbsent(uuid,
                key -> ResourceLocation.fromNamespaceAndPath("simpleraces", key.toString().replace('-', '_')));
    }

    public static boolean hasModifier(AttributeInstance attribute, UUID uuid) {
        return attribute != null && attribute.getModifier(id(uuid)) != null;
    }

    public static void removeModifier(AttributeInstance attribute, UUID uuid) {
        if (attribute != null) {
            attribute.removeModifier(id(uuid));
        }
    }

    public static void addTransientModifier(AttributeInstance attribute, UUID uuid, double amount, AttributeModifier.Operation operation) {
        if (attribute != null && !hasModifier(attribute, uuid)) {
            attribute.addTransientModifier(new AttributeModifier(id(uuid), amount, operation));
        }
    }

    /**
     * Keeps a transient modifier at the given value. Unlike remove-then-add it leaves an unchanged
     * modifier alone, so the attribute is not marked dirty and re-synced to the client every tick.
     */
    public static void setTransientModifier(AttributeInstance attribute, UUID uuid, double amount, AttributeModifier.Operation operation) {
        if (attribute == null) {
            return;
        }
        ResourceLocation id = id(uuid);
        AttributeModifier current = attribute.getModifier(id);
        if (current != null) {
            if (current.amount() == amount && current.operation() == operation) {
                return;
            }
            attribute.removeModifier(id);
        }
        attribute.addTransientModifier(new AttributeModifier(id, amount, operation));
    }

    public static ResourceLocation id(String key) {
        return ResourceLocation.fromNamespaceAndPath("simpleraces", key.toLowerCase().replace(' ', '_'));
    }
}



