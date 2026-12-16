package net.simpleraces.client.gui;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FastColor;

import java.util.Locale;

/** The typeface is scoped to UI labels. Body text keeps the player's normal font. */
public final class RaceLettering {
    private static final ResourceLocation FACE = ResourceLocation.parse("simpleraces:inscription");
    private static final ResourceLocation TRIM = ResourceLocation.parse("simpleraces:textures/screens/ui/filigree.png");
    private static final int GOLD = 0xFFEAC894;

    private RaceLettering() {}

    static Component label(String text) {
        return Component.literal(text).withStyle(style -> style.withFont(FACE));
    }

    static void trim(GuiGraphics gui, int x, int y, int u, int v, int width, int height) {
        gui.blit(TRIM, x, y, u, v, width, height, 256, 256);
    }

    // Measure the actual glyphs after resource-pack and localization overrides.
    static void draw(GuiGraphics gui, Font font, Component text, int x, int y, int maxWidth, int color) {
        int width = font.width(text);
        if (width <= maxWidth) {
            gui.drawString(font, text, x, y, color);
            return;
        }
        gui.pose().pushPose();
        gui.pose().translate(x, y, 0);
        gui.pose().scale(maxWidth / (float) width, 1, 1);
        gui.drawString(font, text, 0, 0, color);
        gui.pose().popPose();
    }

    public static void heading(GuiGraphics gui, Font font, Component title, int cx, int y, int width) {
        centered(gui, font, title, cx, y, width, GOLD, true);
    }

    // Keep the curls inside the margins between the outer bevel and the content.
    private static void sideScrolls(GuiGraphics gui, int x, int y, int width) {
        trim(gui, x + 6, y, 216, 164, 9, 88);
        trim(gui, x + width - 15, y, 225, 164, 9, 88);
    }

    static void gridScrolls(GuiGraphics gui, int x, int y, int width) {
        sideScrolls(gui, x, y + 58, width);
        trim(gui, x + width / 2 - 104, y + 160, 0, 190, 208, 15);
    }

    static void detailPanel(GuiGraphics gui, Font font, Component title, int x, int y, int width, int accent) {
        int cx = x + width / 2;
        sideScrolls(gui, x, y + 44, width);
        trim(gui, cx - 58, y + 134, 0, 177, 116, 11);

        // Both panels share rows 27–40. Center the seven-pixel capitals and their shadow.
        Component text = label(title.getString().toUpperCase(Locale.ROOT));
        int maxWidth = width - 32;
        int w = Math.min(maxWidth, font.width(text));
        int offset = (w + 1) / 2 + 5;
        if (offset + 30 <= width / 2 - 12) {
            trim(gui, cx - offset - 30, y + 28, 0, 164, 30, 11);
            trim(gui, cx + offset, y + 28, 30, 164, 30, 11);
        }
        int color = FastColor.ARGB32.lerp(0.43F, accent, 0xFFFFF8EE);
        draw(gui, font, text, cx - w / 2, y + 30, maxWidth, color);
    }

    static void centered(GuiGraphics gui, Font font, Component title, int cx, int y,
                         int width, int color, boolean ornate) {
        Component text = label(title.getString());
        int w = Math.min(width, font.width(text));
        if (ornate && w + 64 <= width) {
            trim(gui, cx - w / 2 - 30, y - 1, 181, 0, 24, 10);
            trim(gui, cx + (w + 1) / 2 + 6, y - 1, 207, 0, 24, 10);
        }
        draw(gui, font, text, cx - w / 2, y, w, color);
    }

    static void action(GuiGraphics gui, Font font, int[] rect, boolean back, boolean hovered, boolean waiting) {
        int v = rect[2] == 176 ? 0 : back ? 96 : 48;
        trim(gui, rect[0], rect[1], 0, v + (hovered ? 24 : 0), rect[2], rect[3]);
        int cx = rect[0] + rect[2] / 2;
        if (waiting) {
            gui.drawCenteredString(font, Component.translatable("gui.simpleraces.confirm_modal.sending"),
                    cx, rect[1] + 7, 0xFFC9C2DD);
        } else {
            Component title = Component.translatable("gui.simpleraces.confirm_modal." + (back ? "cancel" : "yes"));
            int color = hovered ? 0xFFFFE8B9 : back ? 0xFFD1CFE4 : GOLD;
            centered(gui, font, title, cx, rect[1] + 7, rect[2] == 176 ? 88 : 70, color, false);
        }
    }
}

