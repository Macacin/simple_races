package net.simpleraces.director;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** A parsed scene file (see tools/previews/SCENE_FORMAT.md). */
final class Scene {
    final JsonObject json;
    final String clip;
    final int fps;
    final double duration;
    final int frames;
    final double tickRate; // <= 0 means "auto"
    final Vec3 anchor;
    final String dimension;
    final long time;
    final String weather;
    final String race;
    final String gamemode;
    final JsonObject actor;
    final List<String> prep = new ArrayList<>();
    final double warmup;
    final List<JsonObject> actions = new ArrayList<>();
    final CameraPath camera;
    final double[] gameTicksAtFrame; // game ticks since record start, per output frame (+1 entry for the end)
    final double minSpeed;
    final int[] stopFrames;
    final List<JsonObject> focus = new ArrayList<>();
    final String grade;
    final boolean hud;
    final int settle;
    final double clearRadius;
    final boolean keepHanging;
    final List<String> hudLayers = new ArrayList<>();
    final int guiScale; // 0 = keep the player's GUI scale (HUD clips)
    final JsonObject config; // mod config overrides for this take (see ConfigOverrides)

    Scene(JsonObject json) {
        this.json = json;
        this.clip = str(json, "clip", "unnamed");
        this.fps = json.has("fps") ? json.get("fps").getAsInt() : 30;
        this.duration = json.has("duration") ? json.get("duration").getAsDouble() : 8.0;
        this.frames = Math.max(1, (int) Math.round(duration * fps));
        JsonElement tr = json.get("tickRate");
        this.tickRate = tr != null && tr.isJsonPrimitive() && tr.getAsJsonPrimitive().isNumber() ? tr.getAsDouble() : 0.0;
        this.anchor = vec(json.get("anchor"), Vec3.ZERO);
        this.dimension = str(json, "dimension", "minecraft:overworld");
        this.time = json.has("time") ? json.get("time").getAsLong() : 6000L;
        this.weather = str(json, "weather", "clear");
        this.race = json.has("race") && !json.get("race").isJsonNull() ? json.get("race").getAsString() : null;
        this.gamemode = str(json, "gamemode", "survival");
        this.actor = json.has("actor") && json.get("actor").isJsonObject() ? json.getAsJsonObject("actor") : new JsonObject();
        if (json.has("prep")) {
            for (JsonElement e : json.getAsJsonArray("prep")) prep.add(e.getAsString());
        }
        this.warmup = json.has("warmup") ? json.get("warmup").getAsDouble() : 1.0;
        if (json.has("actions")) {
            for (JsonElement e : json.getAsJsonArray("actions")) {
                if (e.isJsonObject()) actions.add(e.getAsJsonObject());
            }
        }
        actions.sort(Comparator.comparingDouble(a -> a.has("t") ? a.get("t").getAsDouble() : 0.0));
        this.camera = new CameraPath(json.has("camera") ? json.getAsJsonObject("camera") : new JsonObject(), anchor);

        // --- time remap: piecewise speed with optional linear ramps, integrated per output frame ---
        List<double[]> segs = new ArrayList<>(); // {at, speed, ramp}
        if (json.has("timeRemap")) {
            for (JsonElement e : json.getAsJsonArray("timeRemap")) {
                JsonObject o = e.getAsJsonObject();
                segs.add(new double[]{o.get("at").getAsDouble(), o.get("speed").getAsDouble(),
                        o.has("ramp") ? o.get("ramp").getAsDouble() : 0.0});
            }
        }
        segs.sort(Comparator.comparingDouble(s -> s[0]));
        this.gameTicksAtFrame = new double[frames + 1];
        double g = 0.0;
        double min = 1.0;
        int sub = 32;
        for (int i = 0; i <= frames; i++) {
            gameTicksAtFrame[i] = g;
            if (i == frames) break;
            for (int k = 0; k < sub; k++) {
                double t = (i + (k + 0.5) / sub) / fps;
                double s = speedAt(segs, t);
                min = Math.min(min, s);
                g += s * 20.0 / fps / sub;
            }
        }
        this.minSpeed = Math.max(0.01, min);

        JsonArray stops = json.has("stops") ? json.getAsJsonArray("stops") : new JsonArray();
        this.stopFrames = new int[stops.size()];
        for (int i = 0; i < stops.size(); i++) {
            stopFrames[i] = Math.max(0, Math.min(frames - 1, (int) Math.round(stops.get(i).getAsDouble() * fps)));
        }
        if (json.has("focus")) {
            for (JsonElement e : json.getAsJsonArray("focus")) {
                if (e.isJsonObject()) focus.add(e.getAsJsonObject());
            }
        }
        this.grade = str(json, "grade", "neutral");
        this.hud = json.has("hud") && json.get("hud").getAsBoolean();
        this.guiScale = json.has("guiScale") ? json.get("guiScale").getAsInt() : 0;
        this.config = json.has("config") && json.get("config").isJsonObject() ? json.getAsJsonObject("config") : new JsonObject();
        this.settle = json.has("settle") ? json.get("settle").getAsInt() : 2;
        this.clearRadius = json.has("clearRadius") ? json.get("clearRadius").getAsDouble() : 48.0;
        this.keepHanging = !json.has("keepHanging") || json.get("keepHanging").getAsBoolean();
        if (json.has("hudLayers")) {
            for (JsonElement e : json.getAsJsonArray("hudLayers")) hudLayers.add(e.getAsString());
        }
    }

    private static double speedAt(List<double[]> segs, double t) {
        double speed = 1.0;
        for (double[] s : segs) {
            if (t < s[0]) break;
            double prev = speed;
            if (s[2] > 0 && t < s[0] + s[2]) {
                double u = (t - s[0]) / s[2];
                u = u * u * (3 - 2 * u);
                speed = prev + (s[1] - prev) * u;
                return Math.max(0.01, speed);
            }
            speed = s[1];
        }
        return Math.max(0.01, speed);
    }

    double gameSecondsAtFrame(int i) {
        return gameTicksAtFrame[Math.max(0, Math.min(frames, i))] / 20.0;
    }

    // ---------------- helpers ----------------

    static String str(JsonObject o, String key, String def) {
        return o.has(key) && !o.get(key).isJsonNull() ? o.get(key).getAsString() : def;
    }

    static Vec3 vec(JsonElement e, Vec3 def) {
        if (e == null || !e.isJsonArray()) return def;
        JsonArray a = e.getAsJsonArray();
        return new Vec3(a.get(0).getAsDouble(), a.get(1).getAsDouble(), a.get(2).getAsDouble());
    }

    private static final Pattern REL = Pattern.compile("@\\(\\s*(-?[0-9.]+)\\s*,\\s*(-?[0-9.]+)\\s*,\\s*(-?[0-9.]+)\\s*\\)");

    /** Replaces {@code @(dx,dy,dz)} with absolute block coordinates relative to the anchor. */
    String expand(String cmd) {
        Matcher m = REL.matcher(cmd);
        StringBuilder sb = new StringBuilder();
        while (m.find()) {
            long x = (long) Math.floor(anchor.x + Double.parseDouble(m.group(1)));
            long y = (long) Math.floor(anchor.y + Double.parseDouble(m.group(2)));
            long z = (long) Math.floor(anchor.z + Double.parseDouble(m.group(3)));
            m.appendReplacement(sb, x + " " + y + " " + z);
        }
        m.appendTail(sb);
        return sb.toString();
    }

    Vec3 abs(Vec3 rel) {
        return anchor.add(rel);
    }
}
