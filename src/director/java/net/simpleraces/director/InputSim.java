package net.simpleraces.director;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.neoforged.neoforge.client.settings.KeyModifier;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Simulates physical key and mouse presses through the same handlers GLFW callbacks use, so vanilla, NeoForge
 * input events and every other mod see exactly what a real player would produce.
 */
final class InputSim {
    /** mapping -> client tick (exclusive) at which it is released; Long.MAX_VALUE = until released. */
    private static final Map<KeyMapping, Long> HELD = new LinkedHashMap<>();
    private static final Map<KeyMapping, KeyModifier> STRIPPED_MODIFIERS = new HashMap<>();

    private InputSim() {}

    static KeyMapping find(String name) {
        Minecraft mc = Minecraft.getInstance();
        for (KeyMapping km : mc.options.keyMappings) {
            if (km.getName().equals(name)) return km;
        }
        return null;
    }

    /** NeoForge only reports a mapping as down when its modifier is physically held; drop modifiers for the take. */
    static void stripModifier(KeyMapping km) {
        KeyModifier mod = km.getKeyModifier();
        if (mod != null && mod != KeyModifier.NONE && !STRIPPED_MODIFIERS.containsKey(km)) {
            STRIPPED_MODIFIERS.put(km, mod);
            km.setKeyModifierAndCode(KeyModifier.NONE, km.getKey());
            KeyMapping.resetMapping();
            DirectorIo.log("stripped modifier " + mod + " from " + km.getName() + " for the take");
        }
    }

    static void restoreModifiers() {
        if (STRIPPED_MODIFIERS.isEmpty()) return;
        STRIPPED_MODIFIERS.forEach((km, mod) -> km.setKeyModifierAndCode(mod, km.getKey()));
        STRIPPED_MODIFIERS.clear();
        KeyMapping.resetMapping();
    }

    private static void physical(KeyMapping km, boolean down) {
        Minecraft mc = Minecraft.getInstance();
        InputConstants.Key key = km.getKey();
        long window = mc.getWindow().getWindow();
        int action = down ? GLFW.GLFW_PRESS : GLFW.GLFW_RELEASE;
        if (key.equals(InputConstants.UNKNOWN)) {
            km.setDown(down);
            if (down) Hacks.addClick(km);
            return;
        }
        switch (key.getType()) {
            case KEYSYM -> {
                int scancode = GLFW.glfwGetKeyScancode(key.getValue());
                mc.keyboardHandler.keyPress(window, key.getValue(), scancode, action, 0);
            }
            case SCANCODE -> mc.keyboardHandler.keyPress(window, GLFW.GLFW_KEY_UNKNOWN, key.getValue(), action, 0);
            case MOUSE -> Hacks.mousePress(key.getValue(), down);
        }
        // Fallback if a screen or another handler swallowed the event.
        if (down && !km.isDown() && mc.screen == null) {
            km.setDown(true);
        }
    }

    /** Presses {@code km} now and keeps it held until client tick {@code untilTick} (exclusive). */
    static void hold(KeyMapping km, long untilTick) {
        if (km == null) return;
        Long prev = HELD.get(km);
        if (prev == null) {
            physical(km, true);
        }
        HELD.put(km, Math.max(untilTick, prev == null ? 0 : prev));
    }

    static void release(KeyMapping km) {
        if (km == null) return;
        if (HELD.remove(km) != null) {
            physical(km, false);
        }
    }

    /** Called at the start of every client tick: releases expired keys and re-asserts held ones. */
    static void tick(long tick) {
        List<KeyMapping> expired = new ArrayList<>();
        HELD.forEach((km, until) -> {
            if (tick >= until) expired.add(km);
            else if (!km.isDown()) km.setDown(true);
        });
        for (KeyMapping km : expired) {
            release(km);
        }
    }

    static void releaseAll() {
        for (KeyMapping km : new ArrayList<>(HELD.keySet())) {
            release(km);
        }
        HELD.clear();
    }

    static boolean isHeld(KeyMapping km) {
        return HELD.containsKey(km);
    }
}
