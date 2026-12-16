package net.simpleraces.client.gui.preview;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;
import java.util.regex.Pattern;

/**
 * Metadata of one preview clip ({@code assets/simpleraces/previews/<clip>.json}), validated with safe defaults.
 * Pure Java (Gson only).
 *
 * <pre>
 * { "clip": "orc_feat", "version": 1, "fps": 30, "frames": 300, "duration": 10.0,
 *   "renditions": [ {"file": "orc_feat_720.srv", "width": 1280, "height": 720}, ... ],
 *   "keyframeInterval": 60, "stops": [32, 194, 276],
 *   "focus": [ {"stop": 0, "u": 0.52, "v": 0.40, "r": 0.12} ],
 *   "loop": {"start": 0, "end": 300}, "poster": 32, "hud": false }
 * </pre>
 * {@code hud} marks clips filmed with the in-game HUD on: overlays keep clear of the HUD band at the bottom.
 */
public final class PreviewClip {
    public static final int FORMAT_VERSION = 1;
    private static final Pattern FILE_NAME = Pattern.compile("[a-z0-9_.-]{1,120}\\.srv");
    // The focus radius range of the format; tools/previews/encode.py clamps r to the same range (FOCUS_R), so only
    // hand-made or third-party clip files are ever clamped here.
    private static final float MIN_FOCUS_RADIUS = 0.02F;
    private static final float MAX_FOCUS_RADIUS = 0.5F;

    /** One encoded rendition of the clip; {@code file} is relative to the clip folder. */
    public record Rendition(String file, int width, int height) {
    }

    /**
     * Point of interest of one stop: {@code u, v} in [0, 1] from the top-left of the 16:9 frame,
     * {@code r} is a radius as a fraction of the frame height, in 0.02..0.5.
     */
    public record Focus(float u, float v, float r) {
    }

    private final String clipId;
    private final int version;
    private final double fps;
    private final int frames;
    private final List<Rendition> renditions;
    private final int keyframeInterval;
    private final int[] stops;
    private final Focus[] focus;
    private final int loopStart;
    private final int loopEnd;
    private final int poster;
    private final boolean hud;

    private PreviewClip(String clipId, int version, double fps, int frames, List<Rendition> renditions,
                        int keyframeInterval, int[] stops, Focus[] focus, int loopStart, int loopEnd, int poster,
                        boolean hud) {
        this.clipId = clipId;
        this.version = version;
        this.fps = fps;
        this.frames = frames;
        this.renditions = renditions;
        this.keyframeInterval = keyframeInterval;
        this.stops = stops;
        this.focus = focus;
        this.loopStart = loopStart;
        this.loopEnd = loopEnd;
        this.poster = poster;
        this.hud = hud;
    }

    /**
     * Parses clip metadata. Structural problems that make the clip unusable (bad JSON, no usable rendition) throw;
     * everything else is repaired with a safe default and reported through {@code warnings}.
     */
    public static PreviewClip parse(String expectedClipId, String json, Consumer<String> warnings) throws IOException {
        Consumer<String> warn = warnings == null ? s -> { } : warnings;
        JsonObject root;
        try {
            JsonElement parsed = JsonParser.parseString(json);
            if (!parsed.isJsonObject()) {
                throw new IOException("clip metadata is not a JSON object");
            }
            root = parsed.getAsJsonObject();
        } catch (RuntimeException ex) {
            throw new IOException("invalid clip JSON: " + ex.getMessage(), ex);
        }

        String clipId = expectedClipId;
        String declared = string(root, "clip");
        if (declared != null && expectedClipId != null && !declared.equals(expectedClipId)) {
            warn.accept("clip field '" + declared + "' does not match file name '" + expectedClipId + "'");
        }
        if (clipId == null) {
            clipId = declared == null ? "unknown" : declared;
        }

        int version = integer(root, "version", FORMAT_VERSION);
        if (version != FORMAT_VERSION) {
            warn.accept("unknown clip format version " + version + ", reading it as version " + FORMAT_VERSION);
        }

        double fps = number(root, "fps", 30.0);
        if (!(fps > 0.0 && fps <= 240.0)) {
            warn.accept("invalid fps " + fps + ", using 30");
            fps = 30.0;
        }

        List<Rendition> renditions = new ArrayList<>();
        JsonArray rendArray = array(root, "renditions");
        if (rendArray != null) {
            for (JsonElement el : rendArray) {
                if (!el.isJsonObject()) {
                    continue;
                }
                JsonObject r = el.getAsJsonObject();
                String file = string(r, "file");
                int w = integer(r, "width", 0);
                int h = integer(r, "height", 0);
                if (file == null || !FILE_NAME.matcher(file).matches() || file.contains("..")) {
                    warn.accept("ignoring rendition with invalid file name '" + file + "'");
                    continue;
                }
                if (w <= 0 || h <= 0 || w > SrvStream.MAX_DIMENSION || h > SrvStream.MAX_DIMENSION) {
                    warn.accept("ignoring rendition " + file + " with invalid size " + w + "x" + h);
                    continue;
                }
                renditions.add(new Rendition(file, w, h));
            }
        }
        if (renditions.isEmpty()) {
            throw new IOException("clip '" + clipId + "' has no usable rendition");
        }
        renditions.sort(Comparator.comparingInt(Rendition::height));

        int frames = integer(root, "frames", 0);
        if (frames <= 0) {
            double duration = number(root, "duration", 0.0);
            frames = duration > 0.0 ? (int) Math.round(duration * fps) : 0;
            if (frames <= 0) {
                frames = Integer.MAX_VALUE; // unknown: reconciled with the stream later
            }
        }

        int keyframeInterval = Math.max(0, integer(root, "keyframeInterval", 0));

        int[] stops = readStops(array(root, "stops"), frames, warn);
        Focus[] focus = readFocus(array(root, "focus"), stops.length, warn);

        int loopStart = 0;
        int loopEnd = frames;
        JsonObject loop = object(root, "loop");
        if (loop != null) {
            loopStart = integer(loop, "start", 0);
            loopEnd = integer(loop, "end", frames);
        }
        int poster = integer(root, "poster", stops.length > 0 ? stops[0] : 0);
        boolean hud = bool(root, "hud", false);

        PreviewClip clip = new PreviewClip(clipId, version, fps, frames, Collections.unmodifiableList(renditions),
                keyframeInterval, stops, focus, loopStart, loopEnd, poster, hud);
        return clip.sanitized(frames, warn);
    }

    /**
     * A clip without video assets, used by the legacy sprite-sheet fallback.
     */
    public static PreviewClip synthetic(String clipId, double fps, int frames, int[] stops, int poster) {
        int[] cleanStops = Arrays.stream(stops).filter(s -> s >= 0 && s < frames).sorted().distinct().toArray();
        return new PreviewClip(clipId, FORMAT_VERSION, fps, frames, List.of(), 0, cleanStops,
                new Focus[cleanStops.length], 0, frames, Math.max(0, Math.min(frames - 1, poster)), false);
    }

    private static int[] readStops(JsonArray arr, int frames, Consumer<String> warn) {
        if (arr == null) {
            return new int[0];
        }
        List<Integer> out = new ArrayList<>();
        int last = -1;
        for (JsonElement el : arr) {
            if (!el.isJsonPrimitive() || !el.getAsJsonPrimitive().isNumber()) {
                warn.accept("ignoring non-numeric stop " + el);
                continue;
            }
            int s = el.getAsInt();
            if (s < 0 || s >= frames) {
                warn.accept("ignoring stop " + s + " outside the clip");
                continue;
            }
            if (s <= last) {
                warn.accept("ignoring stop " + s + " (stops must be strictly ascending)");
                continue;
            }
            out.add(s);
            last = s;
        }
        return out.stream().mapToInt(Integer::intValue).toArray();
    }

    private static Focus[] readFocus(JsonArray arr, int stopCount, Consumer<String> warn) {
        Focus[] out = new Focus[stopCount];
        if (arr == null) {
            return out;
        }
        for (JsonElement el : arr) {
            if (!el.isJsonObject()) {
                continue;
            }
            JsonObject f = el.getAsJsonObject();
            int stop = integer(f, "stop", -1);
            if (stop < 0 || stop >= stopCount) {
                warn.accept("ignoring focus for unknown stop " + stop);
                continue;
            }
            double u = number(f, "u", Double.NaN);
            double v = number(f, "v", Double.NaN);
            double r = number(f, "r", 0.12);
            if (Double.isNaN(u) || Double.isNaN(v)) {
                warn.accept("ignoring focus of stop " + stop + " without u/v");
                continue;
            }
            double cu = Math.max(0.0, Math.min(1.0, u));
            double cv = Math.max(0.0, Math.min(1.0, v));
            double cr = Math.max(MIN_FOCUS_RADIUS, Math.min(MAX_FOCUS_RADIUS, Double.isNaN(r) ? 0.12 : r));
            if (cu != u || cv != v || cr != r) {
                warn.accept("clamped focus of stop " + stop + " to u, v in 0..1 and r in " + MIN_FOCUS_RADIUS + ".." + MAX_FOCUS_RADIUS);
            }
            out[stop] = new Focus((float) cu, (float) cv, (float) cr);
        }
        return out;
    }

    /**
     * Returns a copy whose stops, loop and poster are valid for a stream of {@code streamFrames} frames.
     */
    public PreviewClip reconcile(int streamFrames, Consumer<String> warnings) {
        Consumer<String> warn = warnings == null ? s -> { } : warnings;
        if (frames != Integer.MAX_VALUE && frames != streamFrames) {
            warn.accept("clip declares " + frames + " frames but the stream has " + streamFrames);
        }
        return sanitized(streamFrames, warn);
    }

    private PreviewClip sanitized(int frameCount, Consumer<String> warn) {
        int n = Math.max(1, frameCount);
        List<Integer> keptStops = new ArrayList<>();
        List<Focus> keptFocus = new ArrayList<>();
        for (int i = 0; i < stops.length; i++) {
            if (stops[i] < n) {
                keptStops.add(stops[i]);
                keptFocus.add(focus[i]);
            } else {
                warn.accept("dropping stop " + stops[i] + " beyond the last frame " + (n - 1));
            }
        }
        int[] newStops = keptStops.stream().mapToInt(Integer::intValue).toArray();
        Focus[] newFocus = keptFocus.toArray(new Focus[0]);

        int ls = loopStart;
        int le = loopEnd;
        if (le > n && ls >= 0 && ls < n) {
            if (le != Integer.MAX_VALUE) {
                warn.accept("loop end " + le + " clamped to " + n);
            }
            le = n;
        }
        if (ls < 0 || ls >= n || le <= ls) {
            warn.accept("invalid loop [" + ls + ", " + le + "), using the whole clip");
            ls = 0;
            le = n;
        }
        int p = poster;
        if (p < 0 || p >= n) {
            warn.accept("poster " + p + " outside the clip, using " + (newStops.length > 0 ? newStops[0] : 0));
            p = newStops.length > 0 ? newStops[0] : 0;
        }
        return new PreviewClip(clipId, version, fps, n, renditions, keyframeInterval, newStops, newFocus, ls, le, p, hud);
    }

    /**
     * Picks the rendition for a preview that is {@code screenPixelHeight} real pixels tall: the smallest one that
     * is at most ~11% upscaled (360p up to 400 px, 720p up to 800 px), otherwise the largest one.
     */
    public Rendition chooseRendition(double screenPixelHeight) {
        if (renditions.isEmpty()) {
            return null;
        }
        for (Rendition r : renditions) {
            if (r.height() * (400.0 / 360.0) >= screenPixelHeight) {
                return r;
            }
        }
        return renditions.get(renditions.size() - 1);
    }

    /** Renditions ordered by preference for {@code screenPixelHeight}: the chosen one, then larger, then smaller. */
    public List<Rendition> renditionPreference(double screenPixelHeight) {
        Rendition first = chooseRendition(screenPixelHeight);
        List<Rendition> out = new ArrayList<>();
        if (first == null) {
            return out;
        }
        out.add(first);
        int idx = renditions.indexOf(first);
        for (int i = idx + 1; i < renditions.size(); i++) {
            out.add(renditions.get(i));
        }
        for (int i = idx - 1; i >= 0; i--) {
            out.add(renditions.get(i));
        }
        return out;
    }

    public String clipId() {
        return clipId;
    }

    public int version() {
        return version;
    }

    public double fps() {
        return fps;
    }

    public int frames() {
        return frames;
    }

    public List<Rendition> renditions() {
        return renditions;
    }

    public int keyframeInterval() {
        return keyframeInterval;
    }

    public int stopCount() {
        return stops.length;
    }

    public int stop(int index) {
        return stops[index];
    }

    public int[] stops() {
        return stops.clone();
    }

    /** Focus of stop {@code index}, or {@code null} when that stop has none. */
    public Focus focus(int index) {
        return index >= 0 && index < focus.length ? focus[index] : null;
    }

    public int loopStart() {
        return loopStart;
    }

    public int loopEnd() {
        return loopEnd;
    }

    public int poster() {
        return poster;
    }

    /** True when the clip shows the in-game HUD (hearts, hotbar) along the bottom of the frame. */
    public boolean hud() {
        return hud;
    }

    @Override
    public String toString() {
        return String.format(Locale.ROOT, "PreviewClip[%s, %.3f fps, %d frames, stops=%s, loop=[%d,%d), poster=%d, hud=%b, renditions=%s]",
                clipId, fps, frames, Arrays.toString(stops), loopStart, loopEnd, poster, hud, renditions);
    }

    private static String string(JsonObject o, String key) {
        JsonElement e = o.get(key);
        return e != null && e.isJsonPrimitive() && e.getAsJsonPrimitive().isString() ? e.getAsString() : null;
    }

    private static int integer(JsonObject o, String key, int fallback) {
        JsonElement e = o.get(key);
        if (e == null || !e.isJsonPrimitive() || !e.getAsJsonPrimitive().isNumber()) {
            return fallback;
        }
        double d = e.getAsDouble();
        if (Double.isNaN(d) || d < Integer.MIN_VALUE || d > Integer.MAX_VALUE) {
            return fallback;
        }
        return (int) Math.round(d);
    }

    private static boolean bool(JsonObject o, String key, boolean fallback) {
        JsonElement e = o.get(key);
        return e != null && e.isJsonPrimitive() && e.getAsJsonPrimitive().isBoolean() ? e.getAsBoolean() : fallback;
    }

    private static double number(JsonObject o, String key, double fallback) {
        JsonElement e = o.get(key);
        if (e == null || !e.isJsonPrimitive() || !e.getAsJsonPrimitive().isNumber()) {
            return fallback;
        }
        return e.getAsDouble();
    }

    private static JsonArray array(JsonObject o, String key) {
        JsonElement e = o.get(key);
        return e != null && e.isJsonArray() ? e.getAsJsonArray() : null;
    }

    private static JsonObject object(JsonObject o, String key) {
        JsonElement e = o.get(key);
        return e != null && e.isJsonObject() ? e.getAsJsonObject() : null;
    }
}
