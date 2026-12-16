package net.simpleraces.director;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import net.neoforged.neoforge.common.ModConfigSpec;
import net.simpleraces.configuration.SimpleRPGRacesConfiguration;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Per-take overrides of the mod's own config values (scene "config": {"elf_dodge_chance_per_spirit": 1.0}). Values are
 * changed in memory only (ModConfigSpec.ConfigValue#set without save), so the file on disk is never touched, and
 * {@link #restore()} puts the previous values back when the take ends.
 */
final class ConfigOverrides {
    private static final Map<ModConfigSpec.ConfigValue<Object>, Object> SAVED = new LinkedHashMap<>();

    private ConfigOverrides() {}

    static List<String> apply(JsonObject config) {
        List<String> notes = new ArrayList<>();
        for (Map.Entry<String, JsonElement> e : config.entrySet()) {
            ModConfigSpec.ConfigValue<Object> value = find(e.getKey());
            if (value == null) {
                notes.add("WARN unknown config key " + e.getKey());
                continue;
            }
            Object old = value.get();
            Object next = convert(e.getValue(), old);
            SAVED.putIfAbsent(value, old);
            value.set(next);
            notes.add("config " + e.getKey() + " = " + next + " (was " + old + ")");
        }
        return notes;
    }

    static void restore() {
        if (SAVED.isEmpty()) return;
        SAVED.forEach(ModConfigSpec.ConfigValue::set);
        DirectorIo.log("config overrides restored (" + SAVED.size() + ")");
        SAVED.clear();
    }

    @SuppressWarnings("unchecked")
    private static ModConfigSpec.ConfigValue<Object> find(String key) {
        for (Field f : SimpleRPGRacesConfiguration.class.getDeclaredFields()) {
            if (!Modifier.isStatic(f.getModifiers()) || !ModConfigSpec.ConfigValue.class.isAssignableFrom(f.getType())) continue;
            try {
                f.setAccessible(true);
                ModConfigSpec.ConfigValue<?> v = (ModConfigSpec.ConfigValue<?>) f.get(null);
                List<String> path = v.getPath();
                if (!path.isEmpty() && path.get(path.size() - 1).equals(key)) return (ModConfigSpec.ConfigValue<Object>) v;
            } catch (ReflectiveOperationException ignored) {
            }
        }
        return null;
    }

    private static Object convert(JsonElement json, Object old) {
        if (old instanceof Boolean) return json.getAsBoolean();
        if (old instanceof Integer) return json.getAsInt();
        if (old instanceof Long) return json.getAsLong();
        if (old instanceof Double) return json.getAsDouble();
        if (old instanceof Float) return json.getAsFloat();
        return json.getAsString();
    }
}
