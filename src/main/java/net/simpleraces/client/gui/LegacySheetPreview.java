package net.simpleraces.client.gui;

import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;
import net.simpleraces.SimpleracesMod;
import net.simpleraces.client.gui.preview.PreviewClip;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;

/**
 * TEMPORARY fallback for clips whose video assets are missing: the old 4x4 JPG sprite sheets
 * ({@code textures/previews/<clip>.jpg}, 16 frames of 640x360 at 5 fps). Everything about the legacy previews lives
 * in this class so it can be deleted in one go once all clips are re-filmed; {@link PreviewVideoPlayer} only calls
 * {@link #exists}, {@link #clip}, {@link #draw} and {@link #clearCache}.
 */
final class LegacySheetPreview {
    static final int COLS = 4;
    static final int ROWS = 4;
    static final int FRAMES = COLS * ROWS;
    static final double FPS = 5.0;
    static final int[] STOPS = {2, 8, 13};
    private static final int MAX_CACHED_SHEETS = 4;

    private record Sheet(ResourceLocation id, int width, int height) {
    }

    private static final LinkedHashMap<String, Sheet> CACHE = new LinkedHashMap<>(8, 0.75F, true);
    private static final Map<String, Boolean> EXISTS = new HashMap<>();

    static {
        ImageIO.setUseCache(false);
    }

    private LegacySheetPreview() {
    }

    private static ResourceLocation sheetLocation(String clip) {
        return ResourceLocation.tryBuild(SimpleracesMod.MODID, "textures/previews/" + clip + ".jpg");
    }

    static boolean exists(String clip) {
        return EXISTS.computeIfAbsent(clip, c -> {
            ResourceLocation loc = sheetLocation(c);
            return loc != null && Minecraft.getInstance().getResourceManager().getResource(loc).isPresent();
        });
    }

    /** Synthetic metadata matching the old sheets: 16 frames at 5 fps, stops 2/8/13, no focus. */
    static PreviewClip clip(String clip) {
        return PreviewClip.synthetic(clip, FPS, FRAMES, STOPS, STOPS[0]);
    }

    /**
     * Draws sheet frame {@code frame}; {@code u0..v1} select a window of that frame (0..1, for Ken Burns).
     *
     * @return false if the sheet could not be loaded
     */
    static boolean draw(GuiGraphics g, String clip, int frame, float x0, float y0, float x1, float y1,
                        float u0, float v0, float u1, float v1, float alpha) {
        Sheet sheet = resolve(clip);
        if (sheet == null) {
            return false;
        }
        int clamped = Math.max(0, Math.min(FRAMES - 1, frame));
        float cellW = sheet.width() / (float) COLS;
        float cellH = sheet.height() / (float) ROWS;
        float cellX = (clamped % COLS) * cellW;
        float cellY = (clamped / COLS) * cellH;
        // Half a texel inset keeps linear filtering from bleeding in the neighbouring cells.
        float su0 = (cellX + 0.5F + u0 * (cellW - 1.0F)) / sheet.width();
        float su1 = (cellX + 0.5F + u1 * (cellW - 1.0F)) / sheet.width();
        float sv0 = (cellY + 0.5F + v0 * (cellH - 1.0F)) / sheet.height();
        float sv1 = (cellY + 0.5F + v1 * (cellH - 1.0F)) / sheet.height();
        PreviewDraw.texturedQuad(g, sheet.id(), x0, y0, x1, y1, su0, sv0, su1, sv1, alpha);
        return true;
    }

    private static Sheet resolve(String clip) {
        Sheet existing = CACHE.get(clip);
        if (existing != null) {
            return existing;
        }
        ResourceLocation location = sheetLocation(clip);
        if (location == null) {
            return null;
        }
        Minecraft mc = Minecraft.getInstance();
        Optional<Resource> resource = mc.getResourceManager().getResource(location);
        if (resource.isEmpty()) {
            return null;
        }
        try (InputStream in = resource.get().open()) {
            BufferedImage img = ImageIO.read(in);
            if (img == null) {
                return null;
            }
            int w = img.getWidth();
            int h = img.getHeight();
            int[] argb = new int[w * h];
            img.getRGB(0, 0, w, h, argb, 0, w);
            NativeImage nativeImg = new NativeImage(NativeImage.Format.RGBA, w, h, false);
            for (int y = 0; y < h; y++) {
                int rowOff = y * w;
                for (int x = 0; x < w; x++) {
                    int px = argb[rowOff + x];
                    int r = (px >> 16) & 0xFF;
                    int gr = (px >> 8) & 0xFF;
                    int b = px & 0xFF;
                    nativeImg.setPixelRGBA(x, y, 0xFF000000 | (b << 16) | (gr << 8) | r);
                }
            }
            DynamicTexture texture = new DynamicTexture(nativeImg);
            texture.setFilter(true, false);
            ResourceLocation id = ResourceLocation.fromNamespaceAndPath(SimpleracesMod.MODID, "dynamic_preview/" + clip);
            mc.getTextureManager().register(id, texture);

            while (CACHE.size() >= MAX_CACHED_SHEETS) {
                Iterator<Map.Entry<String, Sheet>> it = CACHE.entrySet().iterator();
                if (!it.hasNext()) {
                    break;
                }
                Map.Entry<String, Sheet> oldest = it.next();
                mc.getTextureManager().release(oldest.getValue().id());
                it.remove();
            }
            Sheet loaded = new Sheet(id, w, h);
            CACHE.put(clip, loaded);
            return loaded;
        } catch (IOException ex) {
            SimpleracesMod.LOGGER.error("Failed decoding preview sheet {}", location, ex);
            return null;
        }
    }

    static void clearCache() {
        Minecraft mc = Minecraft.getInstance();
        if (mc != null && mc.getTextureManager() != null) {
            for (Sheet entry : CACHE.values()) {
                mc.getTextureManager().release(entry.id());
            }
        }
        CACHE.clear();
        EXISTS.clear();
    }
}
