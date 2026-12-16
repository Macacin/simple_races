package net.simpleraces.client;

import com.google.gson.JsonParser;
import net.simpleraces.client.gui.RaceCatalog;
import org.junit.jupiter.api.Test;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Locale;

import static org.junit.jupiter.api.Assertions.*;

class RaceUiTextureTest {
    private static BufferedImage atlas(String id, int width, int height) throws IOException {
        try (var in = RaceUiTextureTest.class.getResourceAsStream("/assets/simpleraces/textures/screens/" + id + ".png")) {
            assertNotNull(in, id);
            BufferedImage image = ImageIO.read(in);
            assertEquals(width, image.getWidth(), id);
            assertEquals(height, image.getHeight(), id);
            return image;
        }
    }

    @Test
    void labelsHaveUninterruptedDarkBackgrounds() throws IOException {
        for (String locale : new String[]{"ru", "eng"}) {
            var grid = atlas("ui/grid_frame_" + locale, 416, 182);
            checkLabelArea(grid, 142, 8, 132, 8);
            checkLabelArea(atlas("ui/detail_wing_" + locale, 196, 152), 45, 8, 106, 8);
            var confirm = atlas("ui/confirm_modal_" + locale, 306, 210);
            checkLabelArea(confirm, 44, 7, 218, 9);
            checkLabelArea(confirm, 45, 55, 241, 33);
            checkLabelArea(confirm, 45, 97, 241, 33);
            checkLabelArea(confirm, 45, 139, 209, 27);
        }
        var widgets = atlas("ui/widgets", 256, 256);
        for (int row : new int[]{0, 28, 56}) checkLabelArea(widgets, 20, row + 5, 71, 8);
        checkLabelArea(atlas("ui/detail_plaque", 372, 60), 18, 25, 336, 28);
        checkLabelArea(atlas("ui/mechari", 512, 256), 21, 107, 188, 9);
        checkLabelArea(atlas("ui/visual_settings", 320, 256), 55, 8, 210, 8);
    }

    private static void checkLabelArea(BufferedImage image, int x, int y, int w, int h) {
        int color = image.getRGB(x, y);
        assertEquals(255, color >>> 24);
        assertTrue((color & 255) < 96 && ((color >> 8) & 255) < 96 && ((color >> 16) & 255) < 96);
        for (int row = y; row < y + h; row++) {
            for (int col = x; col < x + w; col++) {
                assertEquals(color, image.getRGB(col, row), "Unexpected decoration at " + col + ", " + row);
            }
        }
    }

    @Test
    void inscriptionAlignsBothAlphabetsAndFitsRaceTiles() throws IOException {
        String base = "/assets/simpleraces/";
        var advances = new HashMap<Character, Integer>();
        try (var json = RaceUiTextureTest.class.getResourceAsStream(base + "font/inscription.json");
             var png = RaceUiTextureTest.class.getResourceAsStream(base + "textures/font/inscription.png")) {
            assertNotNull(json);
            assertNotNull(png);
            var face = JsonParser.parseReader(new InputStreamReader(json, StandardCharsets.UTF_8))
                    .getAsJsonObject().getAsJsonArray("providers").get(0).getAsJsonObject();
            var rows = face.getAsJsonArray("chars");
            var texture = ImageIO.read(png);
            int height = face.get("height").getAsInt();
            assertEquals(rows.size() * height, texture.getHeight());
            int baseline = face.get("ascent").getAsInt() - 1;
            assertEquals(8, baseline);
            for (int row = 0; row < rows.size(); row++) {
                String chars = rows.get(row).getAsString();
                assertEquals(16, chars.length());
                for (int col = 0; col < chars.length(); col++) {
                    char letter = chars.charAt(col);
                    if (letter == 0) continue;
                    var pixels = texture.getRGB(col * 8, row * height, 8, height, null, 0, 8);
                    assertTrue(Arrays.stream(pixels, baseline * 8, (baseline + 1) * 8)
                            .anyMatch(pixel -> pixel >>> 24 != 0), "Off baseline " + letter);
                    // At native height Minecraft advances one pixel past the last inked column.
                    int ink = 0;
                    for (int p = 0; p < pixels.length; p++) {
                        if ((pixels[p] >>> 24) != 0) ink = Math.max(ink, p % 8 + 1);
                    }
                    assertNull(advances.put(letter, ink + 1), "Duplicate " + letter);
                }
            }
            for (char ch : "ABCDEFGHIJKLMNOPQRSTUVWXYZАБВГДЕЁЖЗИЙКЛМНОПРСТУФХЦЧШЩЪЫЬЭЮЯ".toCharArray()) {
                assertTrue(advances.containsKey(ch) && advances.containsKey(Character.toLowerCase(ch)), "Missing " + ch);
            }
        }
        for (String lang : new String[]{"ru_ru", "en_us"}) {
            try (var labels = RaceUiTextureTest.class.getResourceAsStream(base + "lang/" + lang + ".json")) {
                assertNotNull(labels);
                var translations = JsonParser.parseReader(new InputStreamReader(labels, StandardCharsets.UTF_8))
                        .getAsJsonObject();
                for (String id : RaceCatalog.RACE_ORDER) {
                    String name = translations.get(RaceCatalog.get(id).nameKey()).getAsString();
                    int width = name.chars().map(c -> advances.getOrDefault((char) c, 4)).sum();
                    assertTrue(width <= 71, name + " exceeds tile width: " + width);
                    int heading = name.toUpperCase(Locale.ROOT).chars().map(c -> advances.get((char) c)).sum();
                    // Leave 12 px of frame, a 30 px curl and a 5 px gap on each side.
                    assertTrue(heading + 2 * (12 + 30 + 5) <= 176, name + " crowds the scrollwork");
                }
                for (String tab : new String[]{"features", "pros", "cons"}) {
                    String label = translations.get("gui.simpleraces.cat." + tab).getAsString();
                    int heading = label.toUpperCase(Locale.ROOT).chars().map(c -> advances.get((char) c)).sum();
                    assertTrue(heading + 2 * (12 + 30 + 5) <= 196, label + " crowds the scrollwork");
                }
            }
        }
    }

    @Test
    void selectionScrollsAreMirroredAndVisible() throws IOException {
        var trim = atlas("ui/filigree", 256, 256);
        checkScrollPair(trim, 0, 164, 30, 11);
        checkScrollPair(trim, 0, 177, 58, 11);
        checkScrollPair(trim, 0, 190, 104, 15);
        checkScrollPair(trim, 216, 164, 9, 88);
    }

    private static void checkScrollPair(BufferedImage image, int x, int y, int width, int height) {
        int[] left = image.getRGB(x, y, width, height, null, 0, width);
        assertTrue(Arrays.stream(left).anyMatch(pixel -> pixel >>> 24 != 0));
        for (int dy = 0; dy < height; dy++) {
            for (int dx = 0; dx < width; dx++) {
                assertEquals(left[dy * width + dx], image.getRGB(x + 2 * width - 1 - dx, y + dy));
            }
        }
    }

    @Test
    void eachMeterHasTwoMatchingScrolls() throws IOException {
        var trim = atlas("ui/filigree", 256, 256);
        var seen = new HashSet<Integer>();
        for (int i = 0; i < 7; i++) {
            int x = i * 36;
            int[] scroll = trim.getRGB(x, 144, 18, 18, null, 0, 18);
            assertTrue(Arrays.stream(scroll).filter(pixel -> (pixel >>> 24) != 0).count() > 30);
            assertTrue(seen.add(Arrays.hashCode(scroll)));
            checkScrollPair(trim, x, 144, 18, 18);
        }
    }

    @Test
    void eachRaceHasItsOwnSceneAndTileMotif() throws IOException {
        var art = atlas("ui/race_scenery", 512, 256);
        var portraits = new HashSet<Integer>();
        var motifs = new HashSet<Integer>();
        for (String id : RaceCatalog.RACE_ORDER) {
            int index = RaceCatalog.get(id).iconIndex();
            int x = index % 8 * 64;
            int y = index / 8 * 104;
            var portrait = art.getRGB(x, y, 59, 80, null, 0, 59);
            var motif = art.getRGB(x, y + 82, 31, 9, null, 0, 31);
            var hover = art.getRGB(x, y + 93, 31, 9, null, 0, 31);
            assertTrue(portraits.add(Arrays.hashCode(portrait)), id);
            assertTrue(motifs.add(Arrays.hashCode(motif)), id);
            assertFalse(Arrays.equals(motif, hover), id);
            assertEquals(0, portrait[0] >>> 24, id);
            assertEquals(0, portrait[69 * 59 + 29] >>> 24, id);
            for (int i = 0; i < motif.length; i++) {
                assertEquals(motif[i] >>> 24, hover[i] >>> 24, id);
            }
        }
    }

    @Test
    void meterSpritesCoverTheTrackInBothStates() throws IOException {
        for (String name : new String[]{"overheat", "fairy_flight", "warlock_bar", "dodge_bar"}) {
            var meter = atlas(name, 128, 96);
            for (int x = 0; x < 87; x++) {
                assertNotEquals(0, meter.getRGB(x, 43) >>> 24, name);
                assertNotEquals(0, meter.getRGB(x, 49) >>> 24, name);
                assertNotEquals(meter.getRGB(x, 43), meter.getRGB(x, 49), name);
            }
        }
        var stances = atlas("garg_stances", 128, 132);
        for (int x = 0; x < 95; x++) {
            assertNotEquals(stances.getRGB(x, 123), stances.getRGB(x, 128));
        }
    }
}
