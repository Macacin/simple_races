package net.simpleraces.client.renderer;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;
import net.simpleraces.client.SyncVars;
import net.simpleraces.configuration.SimpleRPGRacesConfiguration;
import net.simpleraces.procedures.race.WarlockRaceMechanics;

/** Pixel-aligned ability meters. Only the lit parts of the sprites are clipped. */
final class RaceMeters {
    private static final ResourceLocation HEAT = texture("overheat");
    private static final ResourceLocation FLIGHT = texture("fairy_flight");
    private static final ResourceLocation SPIRITS = texture("dodge_bar");
    private static final ResourceLocation SOULS = texture("warlock_bar");
    private static final ResourceLocation STANCES = texture("garg_stances");
    private static final ResourceLocation FILIGREE = texture("ui/filigree");
    private static final int TRACK = 87;

    private RaceMeters() {}

    private static ResourceLocation texture(String name) {
        return ResourceLocation.fromNamespaceAndPath("simpleraces", "textures/screens/" + name + ".png");
    }

    private static void sprite(GuiGraphics gui, ResourceLocation texture, int x, int y, int u, int v, int w, int h) {
        gui.blit(texture, x, y, u, v, w, h, 128, 96);
    }

    enum Trim { DRAGON, FAIRY, ELF, WARLOCK, SELENITE, CYCLOPS, GARGOYLE }

    // End caps sit behind the meter. Leave its track, icons and the crosshair unobstructed.
    static void scrolls(GuiGraphics gui, Trim style, int x, int y, int width) {
        int u = 36 * style.ordinal();
        int extension = style == Trim.CYCLOPS ? 15 : 10;
        gui.blit(FILIGREE, x - extension, y, u, 144, 18, 18, 256, 256);
        gui.blit(FILIGREE, x + width + extension - 18, y, u + 18, 144, 18, 18, 256, 256);
    }

    private static void frame(GuiGraphics gui, ResourceLocation texture, Trim style, int x, int y, boolean alternate) {
        scrolls(gui, style, x, y, 99);
        sprite(gui, texture, x, y, 0, alternate ? 20 : 0, 99, 19);
    }

    private static void track(GuiGraphics gui, ResourceLocation texture, int x, int y, float value, boolean alternate) {
        int fill = Math.clamp(Math.round(TRACK * value), 0, TRACK);
        int v = alternate ? 47 : 41;
        if (fill > 0) sprite(gui, texture, x + 6, y + 13, 0, v, fill, 4);
        if (fill > 2 && fill < TRACK - 1) sprite(gui, texture, x + 3 + fill, y + 12, 90, v, 5, 5);
    }

    static void dragon(GuiGraphics gui, int x, int y) {
        boolean over = SyncVars.overheated;
        float amount = over ? SyncVars.overheatTicks / (float) SyncVars.maxOverheatTicks
                : SyncVars.heat / (float) SyncVars.maxHeat;
        gauge(gui, HEAT, Trim.DRAGON, x, y, amount, over);
    }

    static void fairy(GuiGraphics gui, int x, int y) {
        float spent = SyncVars.fairyFlightBar / (float) SyncVars.maxFairyFlight;
        boolean recovering = SyncVars.isFairyRecovering;
        gauge(gui, FLIGHT, Trim.FAIRY, x, y, recovering ? spent : 1.0F - spent, recovering);
    }

    private static void gauge(GuiGraphics gui, ResourceLocation texture, Trim style, int x, int y, float amount, boolean alternate) {
        frame(gui, texture, style, x, y, alternate);
        track(gui, texture, x, y, amount, alternate);
        int level = alternate ? 4 : amount <= 0.3F ? 0 : amount <= 0.6F ? 1 : amount <= 0.8F ? 2 : 3;
        sprite(gui, texture, x + 42, y, level * 16, 54, 15, 12);
    }

    static void elf(GuiGraphics gui, int x, int y, int[] cooldowns) {
        boolean forest = SyncVars.elfNatureEffectActive;
        frame(gui, SPIRITS, Trim.ELF, x, y, forest);
        int count = Math.min(cooldowns.length, SimpleRPGRacesConfiguration.ELF_MAX_FOREST_SPIRITS.get());
        int duration = SimpleRPGRacesConfiguration.ELF_SPIRIT_COOLDOWN_SECONDS.get() * 20;
        for (int i = 0; i < count; i++) {
            // Each leaf has a separate recharge. The outside leaves fill from the centre outwards.
            int start = i * TRACK / count;
            int end = (i + 1) * TRACK / count;
            int width = end - start;
            int ready = Math.clamp(duration - cooldowns[i], 0, duration);
            int fill = width * ready / duration;
            int direction = 2 * i + 1 - count;
            int u = start + (direction < 0 ? width - fill : direction == 0 ? (width - fill) / 2 : 0);
            if (fill > 0) sprite(gui, SPIRITS, x + 6 + u, y + 13, u, forest ? 47 : 41, fill, 4);
            if (i > 0) sprite(gui, SPIRITS, x + 6 + start, y + 12, 40, 54, 1, 6);
            int leaf = ready < duration ? 0 : forest ? 24 : 12;
            sprite(gui, SPIRITS, x + 44 + direction * 13, y + 2, leaf, 54, 11, 9);
        }
    }

    static void warlock(GuiGraphics gui, int x, int y, int souls, long remainingTicks) {
        boolean harvest = souls == WarlockRaceMechanics.MAX_SOULS;
        frame(gui, SOULS, Trim.WARLOCK, x, y, harvest);
        for (int i = 0; i < WarlockRaceMechanics.MAX_SOULS; i++) {
            int u = i >= souls ? 0 : harvest ? 24 : 12;
            sprite(gui, SOULS, x + 11 + i * 13, y + 1, u, 54, 11, 10);
        }
        // Souls expire together. At six the shorter cast window replaces their shared lifetime.
        int duration = harvest ? WarlockRaceMechanics.HARVEST_WINDOW_TICKS : WarlockRaceMechanics.SOUL_LIFETIME_TICKS;
        if (souls > 0) track(gui, SOULS, x, y, remainingTicks / (float) duration, harvest);
    }

    static void gargoyle(GuiGraphics gui) {
        // Keep the stance panel beside the hotbar unless even the offhand slot would overlap it.
        boolean compact = gui.guiWidth() < 528;
        int x = compact ? (gui.guiWidth() - 111) / 2 : 17;
        int y = gui.guiHeight() - (compact ? 94 : 37);
        int stage = Math.clamp(SyncVars.gargoylePetrification, 0, 2);
        scrolls(gui, Trim.GARGOYLE, x, y + 4, 111);
        gui.blit(STANCES, x, y, 0, stage * 30, 111, 29, 128, 132);
        int stance = Math.clamp(SyncVars.gargoyleStance, 1, 4);
        for (int i = 0; i < 4; i++) {
            gui.blit(STANCES, x + 9 + i * 24, y + 4, i * 24, i + 1 == stance ? 106 : 90, 21, 15, 128, 132);
        }
        int duration = SyncVars.gargoyleMaxStanceTime;
        int half = Math.max(1, duration / 2);
        int ticks = SyncVars.gargoyleStanceTime;
        int amber = Math.clamp(ticks * 95L / half, 0, 95);
        int red = Math.clamp((ticks - half) * 95L / Math.max(1, duration - half), 0, 95);
        if (amber > 0) gui.blit(STANCES, x + 8, y + 22, 0, 122, amber, 4, 128, 132);
        if (red > 0) gui.blit(STANCES, x + 8, y + 22, 0, 127, red, 4, 128, 132);
    }
}
