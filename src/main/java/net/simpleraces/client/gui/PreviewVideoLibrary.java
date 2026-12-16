package net.simpleraces.client.gui;

import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import net.simpleraces.SimpleracesMod;
import net.simpleraces.client.gui.preview.FramePipeline;
import net.simpleraces.client.gui.preview.PreviewClip;
import net.simpleraces.client.gui.preview.SrvDecodeSession;
import net.simpleraces.client.gui.preview.SrvStream;

import java.io.FileNotFoundException;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Loads preview clip metadata ({@code assets/simpleraces/previews/<clip>.json}) and {@code .srv} streams through
 * the client resource manager, with a memory-bounded LRU of stream bytes. Everything is dropped on resource reload
 * ({@link #clear()}, called from {@link RaceSkillPreviewRenderer#clearCache()}).
 *
 * <p>Missing assets are not an error: the clip is reported once in the log and the caller falls back to the legacy
 * sprite sheet or a placeholder.
 */
public final class PreviewVideoLibrary {
    public static final String FOLDER = "previews/";
    public static final long SRV_CACHE_LIMIT_BYTES = 64L * 1024L * 1024L;

    private static final Map<String, Optional<PreviewClip>> CLIPS = new HashMap<>();
    private static final LinkedHashMap<String, byte[]> SRV_CACHE = new LinkedHashMap<>(16, 0.75F, true);
    private static final Set<String> LOGGED = new HashSet<>();
    private static final AtomicInteger EPOCH = new AtomicInteger();
    private static long srvCacheBytes;
    private static boolean poolWarningLogged;

    private PreviewVideoLibrary() {
    }

    /** Clip metadata, or empty if the clip has no (valid) video assets. Cached until the next resource reload. */
    public static Optional<PreviewClip> clip(String clipId) {
        synchronized (CLIPS) {
            Optional<PreviewClip> cached = CLIPS.get(clipId);
            if (cached != null) {
                return cached;
            }
        }
        Optional<PreviewClip> loaded = loadClip(clipId);
        synchronized (CLIPS) {
            CLIPS.put(clipId, loaded);
        }
        return loaded;
    }

    private static Optional<PreviewClip> loadClip(String clipId) {
        ResourceLocation location = ResourceLocation.tryBuild(SimpleracesMod.MODID, FOLDER + clipId + ".json");
        if (location == null) {
            logOnce("badid:" + clipId, "Invalid preview clip id '" + clipId + "'");
            return Optional.empty();
        }
        Minecraft mc = Minecraft.getInstance();
        Optional<Resource> resource = mc.getResourceManager().getResource(location);
        if (resource.isEmpty()) {
            infoOnce("missing:" + clipId, "No video preview for clip '" + clipId + "' (" + location
                    + "), using the fallback preview");
            return Optional.empty();
        }
        try (InputStream in = resource.get().open()) {
            String json = new String(in.readAllBytes(), StandardCharsets.UTF_8);
            PreviewClip clip = PreviewClip.parse(clipId, json,
                    warning -> logOnce("warn:" + clipId + ":" + warning, "Preview clip '" + clipId + "': " + warning));
            return Optional.of(clip);
        } catch (IOException | RuntimeException ex) {
            logOnce("invalid:" + clipId, "Unusable preview metadata " + location + ": " + ex.getMessage());
            return Optional.empty();
        }
    }

    /**
     * A loader for the pipeline: tries the renditions in order (the first that loads wins). Runs on a decoder thread,
     * against the resource manager captured now on the render thread.
     */
    public static FramePipeline.StreamLoader loader(PreviewClip clip, List<PreviewClip.Rendition> preference) {
        ResourceManager resourceManager = Minecraft.getInstance().getResourceManager();
        int epoch = EPOCH.get();
        if (!SrvDecodeSession.canShutDownDecoderPools() && !poolWarningLogged) {
            poolWarningLogged = true;
            SimpleracesMod.LOGGER.debug("[SR-PREVIEW] cannot reach JCodec's internal decoder pool; relying on single-slice streams");
        }
        return () -> {
            IOException last = null;
            for (PreviewClip.Rendition rendition : preference) {
                try {
                    SrvStream stream = loadStream(resourceManager, rendition.file(), epoch);
                    if (stream.width() != rendition.width() || stream.height() != rendition.height()) {
                        logOnce("dims:" + rendition.file(), "Preview " + rendition.file() + " is " + stream.width() + "x"
                                + stream.height() + " but the clip metadata says " + rendition.width() + "x" + rendition.height());
                    }
                    return stream;
                } catch (IOException ex) {
                    last = ex;
                    logOnce("srv:" + rendition.file(), "Preview stream " + rendition.file() + " of clip '" + clip.clipId()
                            + "' is unusable: " + ex.getMessage());
                }
            }
            throw last != null ? last : new FileNotFoundException("no renditions for clip " + clip.clipId());
        };
    }

    private static SrvStream loadStream(ResourceManager resourceManager, String file, int epoch) throws IOException {
        byte[] bytes;
        synchronized (SRV_CACHE) {
            bytes = SRV_CACHE.get(file);
        }
        if (bytes == null) {
            ResourceLocation location = ResourceLocation.tryBuild(SimpleracesMod.MODID, FOLDER + file);
            if (location == null) {
                throw new FileNotFoundException("invalid stream name " + file);
            }
            Optional<Resource> resource = resourceManager.getResource(location);
            if (resource.isEmpty()) {
                throw new FileNotFoundException(location.toString());
            }
            try (InputStream in = resource.get().open()) {
                bytes = in.readAllBytes();
            }
            cache(file, bytes, epoch);
        }
        SrvStream stream = SrvStream.parse(bytes);
        if (FramePipeline.hungBefore(stream)) {
            throw new IOException("it hung the H.264 decoder earlier in this session");
        }
        return stream;
    }

    private static void cache(String file, byte[] bytes, int epoch) {
        if (bytes.length > SRV_CACHE_LIMIT_BYTES / 2) {
            return; // never let one stream flush the whole cache
        }
        synchronized (SRV_CACHE) {
            if (epoch != EPOCH.get()) {
                return; // loaded from a resource manager that has since been reloaded
            }
            byte[] previous = SRV_CACHE.put(file, bytes);
            if (previous != null) {
                srvCacheBytes -= previous.length;
            }
            srvCacheBytes += bytes.length;
            Iterator<Map.Entry<String, byte[]>> it = SRV_CACHE.entrySet().iterator();
            while (srvCacheBytes > SRV_CACHE_LIMIT_BYTES && it.hasNext()) {
                Map.Entry<String, byte[]> eldest = it.next();
                if (eldest.getKey().equals(file)) {
                    continue;
                }
                srvCacheBytes -= eldest.getValue().length;
                it.remove();
            }
        }
    }

    /** Drops all cached metadata and stream bytes (resource reload). */
    public static void clear() {
        EPOCH.incrementAndGet();
        synchronized (CLIPS) {
            CLIPS.clear();
        }
        synchronized (SRV_CACHE) {
            SRV_CACHE.clear();
            srvCacheBytes = 0L;
        }
        synchronized (LOGGED) {
            LOGGED.clear();
        }
    }

    static void logOnce(String key, String message) {
        synchronized (LOGGED) {
            if (!LOGGED.add(key)) {
                return;
            }
        }
        SimpleracesMod.LOGGER.warn("[SR-PREVIEW] {}", message);
    }

    static void infoOnce(String key, String message) {
        synchronized (LOGGED) {
            if (!LOGGED.add(key)) {
                return;
            }
        }
        SimpleracesMod.LOGGER.info("[SR-PREVIEW] {}", message);
    }
}
