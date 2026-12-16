package net.simpleraces.client.gui;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;

/** Shared, language-independent decorations for the race cards and the First Mechanism. */
public final class RaceUi {
    private static final ResourceLocation CARD = ResourceLocation.parse("simpleraces:textures/screens/ui/detail_frame.png");
    private static final ResourceLocation MACHINE = ResourceLocation.parse("simpleraces:textures/screens/ui/mechari.png");
    private static final ResourceLocation SCENERY = ResourceLocation.parse("simpleraces:textures/screens/ui/race_scenery.png");

    private RaceUi() {}

    // Each 64 x 104 cell follows the race icon atlas, including filtered or reordered lists.
    private static void scenery(GuiGraphics gui, int icon, int x, int y, int u, int v, int w, int h) {
        if (icon < 0 || icon >= 16) return;
        gui.blit(SCENERY, x, y, (icon % 8) * 64 + u, (icon / 8) * 104 + v, w, h, 512, 256);
    }

    static void portraitScene(GuiGraphics gui, int icon, int x, int y) {
        scenery(gui, icon, x + 23, y + 49, 0, 0, 59, 80);
    }

    public static void miniature(GuiGraphics gui, int icon, int x, int y) {
        scenery(gui, icon, x, y, 0, 82, 31, 9);
    }

    static void tileMotif(GuiGraphics gui, int icon, int x, int y, boolean hovered, boolean current) {
        // The current-race badge needs eight pixels on the left.
        int inset = current ? 4 : 0;
        scenery(gui, icon, x + 2 * inset, y, inset, hovered || current ? 93 : 82, 31 - 2 * inset, 9);
    }

    static void nameOrnaments(GuiGraphics gui, int icon, int x, int y, int width) {
        miniature(gui, icon, x, y);
        scenery(gui, icon, x + width - 31, y, 32, 82, 31, 9);
    }

    static void skyline(GuiGraphics gui, int center, int y, boolean compact) {
        int width = compact ? 282 : 384;
        gui.blit(SCENERY, center - width / 2, y, 0, compact ? 228 : 208, width, 18, 512, 256);
    }

    static void cardFrame(GuiGraphics gui, int x, int y) {
        gui.blit(CARD, x, y, 0, 0, 176, 152, 176, 304);
    }

    static void portraitFrame(GuiGraphics gui, int x, int y) {
        gui.blit(CARD, x, y, 0, 152, 176, 152, 176, 304);
    }

    public static void machine(GuiGraphics gui, int x, int y, int u, int v, int width, int height) {
        gui.blit(MACHINE, x, y, u, v, width, height, 512, 256);
    }
}
