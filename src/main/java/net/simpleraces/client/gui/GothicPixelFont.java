package net.simpleraces.client.gui;

import net.minecraft.client.gui.GuiGraphics;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Crisp 5px-tall Gothic pixel-art bitmap font matched pixel-for-pixel to
 * the original warlock.png headers ("ВЫБОР КЛАССА", "ЧЕРНОКНИЖНИК", "ВСЕ РАСЫ",
 * "ОСОБЕННОСТИ", "ПЛЮСЫ", "МИНУСЫ"). Supports full Cyrillic + Latin uppercase,
 * digits, and UI punctuation with 2-tone vertical gradient and dark pixel shadow.
 */
public final class GothicPixelFont {
    public static final int LINE_HEIGHT = 5;

    private static final Map<Character, String[]> GLYPHS = new HashMap<>();

    static {
        // Cyrillic uppercase (exact match to build_pixel_ui_v2.py / warlock.png)
        put('А', "01110", "10001", "11111", "10001", "10001");
        put('Б', "11111", "10000", "11110", "10001", "11110");
        put('В', "11110", "10001", "11110", "10001", "11110");
        put('Г', "11111", "10000", "10000", "10000", "10000");
        put('Д', "01110", "01010", "01010", "11111", "10001");
        put('Е', "11111", "10000", "11110", "10000", "11111");
        put('Ё', "10101", "11111", "11110", "10000", "11111");
        put('Ж', "10101", "10101", "01110", "10101", "10101");
        put('З', "11110", "00001", "01110", "00001", "11110");
        put('И', "10001", "10011", "10101", "11001", "10001");
        put('Й', "10101", "10011", "10101", "11001", "10001");
        put('К', "10001", "10010", "11100", "10010", "10001");
        put('Л', "00110", "01001", "01001", "10001", "10001");
        put('М', "10001", "11011", "10101", "10001", "10001");
        put('Н', "10001", "10001", "11111", "10001", "10001");
        put('О', "01110", "10001", "10001", "10001", "01110");
        put('П', "11111", "10001", "10001", "10001", "10001");
        put('Р', "11110", "10001", "11110", "10000", "10000");
        put('С', "01110", "10001", "10000", "10001", "01110");
        put('Т', "11111", "00100", "00100", "00100", "00100");
        put('У', "10001", "10001", "01111", "00001", "01110");
        put('Ф', "00100", "01110", "10101", "01110", "00100");
        put('Х', "10001", "01010", "00100", "01010", "10001");
        put('Ц', "10010", "10010", "10010", "11111", "00001");
        put('Ч', "10001", "10001", "01111", "00001", "00001");
        put('Ш', "10101", "10101", "10101", "10101", "11111");
        put('Щ', "10101", "10101", "10101", "11111", "00001");
        put('Ъ', "11000", "01000", "01110", "01001", "01110");
        put('Ы', "100001", "100001", "111001", "100101", "111001");
        put('Ь', "10000", "10000", "11110", "10001", "11110");
        put('Э', "11110", "00001", "01111", "00001", "11110");
        put('Ю', "10110", "10101", "11101", "10101", "10110");
        put('Я', "01111", "10001", "01111", "01001", "10001");

        // Latin uppercase
        put('A', "01110", "10001", "11111", "10001", "10001");
        put('B', "11110", "10001", "11110", "10001", "11110");
        put('C', "01110", "10001", "10000", "10001", "01110");
        put('D', "11110", "10001", "10001", "10001", "11110");
        put('E', "11111", "10000", "11110", "10000", "11111");
        put('F', "11111", "10000", "11110", "10000", "10000");
        put('G', "01110", "10000", "10111", "10001", "01110");
        put('H', "10001", "10001", "11111", "10001", "10001");
        put('I', "111",   "010",   "010",   "010",   "111");
        put('J', "00111", "00010", "00010", "10010", "01100");
        put('K', "10001", "10010", "11100", "10010", "10001");
        put('L', "10000", "10000", "10000", "10000", "11111");
        put('M', "10001", "11011", "10101", "10001", "10001");
        put('N', "10001", "11001", "10101", "10011", "10001");
        put('O', "01110", "10001", "10001", "10001", "01110");
        put('P', "11110", "10001", "11110", "10000", "10000");
        put('Q', "01110", "10001", "10101", "10010", "01101");
        put('R', "11110", "10001", "11110", "10010", "10001");
        put('S', "01111", "10000", "01110", "00001", "11110");
        put('T', "11111", "00100", "00100", "00100", "00100");
        put('U', "10001", "10001", "10001", "10001", "01110");
        put('V', "10001", "10001", "10001", "01010", "00100");
        put('W', "10001", "10001", "10101", "11011", "10001");
        put('X', "10001", "01010", "00100", "01010", "10001");
        put('Y', "10001", "10001", "01010", "00100", "00100");
        put('Z', "11111", "00010", "00100", "01000", "11111");

        // Digits (crisp 4px-wide Gothic numerals)
        put('0', "0110", "1001", "1011", "1101", "0110");
        put('1', "010",  "110",  "010",  "010",  "111");
        put('2', "1110", "0001", "0110", "1000", "1111");
        put('3', "1110", "0001", "0110", "0001", "1110");
        put('4', "1010", "1010", "1111", "0010", "0010");
        put('5', "1111", "1000", "1110", "0001", "1110");
        put('6', "0111", "1000", "1110", "1001", "0110");
        put('7', "1111", "0001", "0010", "0100", "0100");
        put('8', "0110", "1001", "0110", "1001", "0110");
        put('9', "0110", "1001", "0111", "0001", "1110");

        // Punctuation & symbols
        put(' ', "000",   "000",   "000",   "000",   "000");
        put('-', "000",   "000",   "111",   "000",   "000");
        put('–', "0000",  "0000",  "1111",  "0000",  "0000");
        put('—', "0000",  "0000",  "1111",  "0000",  "0000");
        put('−', "000",   "000",   "111",   "000",   "000");
        put('+', "000",   "010",   "111",   "010",   "000");
        put('/', "001",   "001",   "010",   "100",   "100");
        put(':', "0",     "1",     "0",     "1",     "0");
        put('.', "0",     "0",     "0",     "0",     "1");
        put(',', "00",    "00",    "00",    "01",    "10");
        put('·', "0",     "0",     "1",     "0",     "0");
        put('•', "00",    "11",    "11",    "00",    "00");
        put('!', "1",     "1",     "1",     "0",     "1");
        put('?', "111",   "001",   "010",   "000",   "010");
        put('(', "01",    "10",    "10",    "10",    "01");
        put(')', "10",    "01",    "01",    "01",    "10");
        put('[', "11",    "10",    "10",    "10",    "11");
        put(']', "11",    "01",    "01",    "01",    "11");
        put('%', "1001",  "0010",  "0100",  "1001",  "0000");
        put('×', "000",   "101",   "010",   "101",   "000");
        put('«', "0000",  "0101",  "1010",  "0101",  "0000");
        put('»', "0000",  "1010",  "0101",  "1010",  "0000");
        put('\'', "1",    "1",     "0",     "0",     "0");
        put('"', "101",   "101",   "000",   "000",   "000");
        put('…', "00000", "00000", "00000", "00000", "10101");
        put('←', "00100", "01000", "11111", "01000", "00100");
        put('→', "00100", "00010", "11111", "00010", "00100");
    }

    private static void put(char c, String... rows) {
        GLYPHS.put(c, rows);
    }

    private GothicPixelFont() {}

    public static boolean canRender(String text) {
        if (text == null) return true;
        String upper = text.toUpperCase(Locale.ROOT);
        for (int i = 0; i < upper.length(); i++) {
            char c = upper.charAt(i);
            if (!GLYPHS.containsKey(c) && !Character.isWhitespace(c)) {
                return false;
            }
        }
        return true;
    }

    public static int width(String text) {
        if (text == null || text.isEmpty()) return 0;
        String upper = text.toUpperCase(Locale.ROOT);
        int w = 0;
        for (int i = 0; i < upper.length(); i++) {
            String[] g = GLYPHS.getOrDefault(upper.charAt(i), GLYPHS.get(' '));
            w += g[0].length();
            if (i + 1 < upper.length()) {
                w += 1;
            }
        }
        return w;
    }

    public static String ellipsize(String text, int maxWidth) {
        if (text == null || width(text) <= maxWidth) return text == null ? "" : text;
        int ellW = width("...");
        if (maxWidth <= ellW) return "...";
        String upper = text.toUpperCase(Locale.ROOT);
        int curW = 0;
        int cut = 0;
        for (int i = 0; i < upper.length(); i++) {
            String[] g = GLYPHS.getOrDefault(upper.charAt(i), GLYPHS.get(' '));
            int nextW = curW + (i > 0 ? 1 : 0) + g[0].length();
            if (nextW + ellW > maxWidth) break;
            curW = nextW;
            cut = i + 1;
        }
        return text.substring(0, cut).trim() + "...";
    }

    public static List<String> wrap(String text, int maxWidth) {
        List<String> lines = new ArrayList<>();
        if (text == null || text.isBlank()) return lines;
        StringBuilder cur = new StringBuilder();
        for (String word : text.trim().split("\\s+")) {
            if (cur.isEmpty()) {
                cur.append(word);
            } else if (width(cur + " " + word) <= maxWidth) {
                cur.append(' ').append(word);
            } else {
                lines.add(cur.toString());
                cur.setLength(0);
                cur.append(word);
            }
        }
        if (!cur.isEmpty()) {
            lines.add(cur.toString());
        }
        return lines;
    }

    /** Draws left-aligned 2-tone Gothic pixel-art text with crisp shadow (or full 1px outline). */
    public static void draw(GuiGraphics g, String text, int x, int y, int hiRgb, int loRgb,
                            float alpha, boolean fullOutline) {
        if (text == null || text.isEmpty() || alpha <= 0.01F) return;
        int a = Math.max(4, Math.min(255, Math.round(alpha * 255.0F)));
        int shA = Math.max(4, Math.min(255, Math.round(alpha * 235.0F)));
        int hi = (a << 24) | (hiRgb & 0xFFFFFF);
        int lo = (a << 24) | (loRgb & 0xFFFFFF);
        int shadow = (shA << 24) | 0x100E1B;

        String upper = text.toUpperCase(Locale.ROOT);
        int cx = x;
        for (int i = 0; i < upper.length(); i++) {
            String[] glyph = GLYPHS.getOrDefault(upper.charAt(i), GLYPHS.get(' '));
            int gw = glyph[0].length();
            // Pass 1: dark shadow / outline
            for (int ry = 0; ry < glyph.length; ry++) {
                String row = glyph[ry];
                for (int rx = 0; rx < gw; rx++) {
                    if (row.charAt(rx) == '1') {
                        int px = cx + rx;
                        int py = y + ry;
                        g.fill(px, py + 1, px + 1, py + 2, shadow);
                        if (fullOutline) {
                            g.fill(px + 1, py, px + 2, py + 1, shadow);
                            g.fill(px - 1, py, px, py + 1, shadow);
                            g.fill(px, py - 1, px + 1, py, shadow);
                        }
                    }
                }
            }
            // Pass 2: 2-tone gradient foreground (rows 0..2 = hi, rows 3..4 = lo)
            for (int ry = 0; ry < glyph.length; ry++) {
                String row = glyph[ry];
                int col = ry <= 2 ? hi : lo;
                for (int rx = 0; rx < gw; rx++) {
                    if (row.charAt(rx) == '1') {
                        g.fill(cx + rx, y + ry, cx + rx + 1, y + ry + 1, col);
                    }
                }
            }
            cx += gw + 1;
        }
    }

    public static void drawCentered(GuiGraphics g, String text, int centerX, int y, int hiRgb, int loRgb,
                                    float alpha, boolean fullOutline) {
        draw(g, text, centerX - width(text) / 2, y, hiRgb, loRgb, alpha, fullOutline);
    }

    /** Draws integer-scaled bold Gothic pixel-art text with 3-band specular gradient and crisp 1px dark outline. */
    public static void drawScaled(GuiGraphics g, String text, int x, int y, int hiRgb, int loRgb,
                                  float alpha, boolean fullOutline, int scale) {
        if (scale <= 1) {
            draw(g, text, x, y, hiRgb, loRgb, alpha, fullOutline);
            return;
        }
        if (text == null || text.isEmpty() || alpha <= 0.01F) return;
        int a = Math.max(4, Math.min(255, Math.round(alpha * 255.0F)));
        int shA = Math.max(4, Math.min(255, Math.round(alpha * 245.0F)));
        int specR = Math.min(255, ((hiRgb >> 16) & 0xFF) + 26);
        int specG = Math.min(255, ((hiRgb >> 8) & 0xFF) + 24);
        int specB = Math.min(255, (hiRgb & 0xFF) + 20);
        int spec = (a << 24) | (specR << 16) | (specG << 8) | specB;
        int hi = (a << 24) | (hiRgb & 0xFFFFFF);
        int lo = (a << 24) | (loRgb & 0xFFFFFF);
        int shadow = (shA << 24) | 0x100E1B;

        String upper = text.toUpperCase(Locale.ROOT);
        int cx = x;
        for (int i = 0; i < upper.length(); i++) {
            String[] glyph = GLYPHS.getOrDefault(upper.charAt(i), GLYPHS.get(' '));
            int gw = glyph[0].length();
            // Pass 1: crisp 1px dark outline + 2px drop shadow
            for (int ry = 0; ry < glyph.length; ry++) {
                String row = glyph[ry];
                for (int rx = 0; rx < gw; rx++) {
                    if (row.charAt(rx) == '1') {
                        int px = cx + rx * scale;
                        int py = y + ry * scale;
                        g.fill(px, py + scale, px + scale, py + scale + 2, shadow);
                        if (fullOutline) {
                            g.fill(px - 1, py, px + scale + 1, py + scale + 1, shadow);
                            g.fill(px, py - 1, px + scale, py + scale + 1, shadow);
                        }
                    }
                }
            }
            // Pass 2: 3-band metallic gradient (top highlight -> mid hi -> bottom lo)
            for (int ry = 0; ry < glyph.length; ry++) {
                String row = glyph[ry];
                int col = ry == 0 ? spec : (ry <= 2 ? hi : lo);
                for (int rx = 0; rx < gw; rx++) {
                    if (row.charAt(rx) == '1') {
                        int px = cx + rx * scale;
                        int py = y + ry * scale;
                        g.fill(px, py, px + scale, py + scale, col);
                    }
                }
            }
            cx += (gw + 1) * scale;
        }
    }

    public static void drawCenteredScaled(GuiGraphics g, String text, int centerX, int y, int hiRgb, int loRgb,
                                          float alpha, boolean fullOutline, int scale) {
        int scaledW = width(text) * Math.max(1, scale);
        drawScaled(g, text, centerX - scaledW / 2, y, hiRgb, loRgb, alpha, fullOutline, scale);
    }
}
