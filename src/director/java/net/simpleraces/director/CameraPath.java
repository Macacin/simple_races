package net.simpleraces.director;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Cinematic camera on output (video) time: C1-continuous Hermite/Catmull-Rom splines through position keys and
 * through per-key look-at points, optional orbit, hard cuts, eased segments and smooth handheld shake.
 */
final class CameraPath {
    record Pose(double x, double y, double z, float yaw, float pitch, float roll, float fov) {
        Vec3 pos() {
            return new Vec3(x, y, z);
        }
    }

    /** Resolves entity references ("actor", "tag:x", "nearest:type") at the render partial tick. */
    interface Refs {
        Vec3 position(String ref, float partial);

        double height(String ref);

        float bodyYaw(String ref, float partial);
    }

    private static final class Key {
        double t;
        Vec3 pos;            // relative to anchor, when fixed
        String posEntity;    // or follow an entity
        Vec3 posOffset = Vec3.ZERO;
        boolean posRelative; // offset rotated by the entity body yaw
        String lookRef;      // entity look target
        Vec3 lookPos;        // fixed look target (relative to anchor)
        Vec3 lookOffset;     // null -> default
        Float yaw, pitch;    // explicit orientation
        double fov = Double.NaN;
        double roll = Double.NaN;
        String ease = "linear";
        boolean cut;
    }

    private final Vec3 anchor;
    private final List<Key> keys = new ArrayList<>();
    private final boolean linear;
    private final JsonObject orbit;
    private final double shake;

    CameraPath(JsonObject json, Vec3 anchor) {
        this.anchor = anchor;
        this.linear = "linear".equals(Scene.str(json, "interp", "catmull"));
        this.orbit = json.has("orbit") && json.get("orbit").isJsonObject() ? json.getAsJsonObject("orbit") : null;
        this.shake = json.has("shake") ? json.get("shake").getAsDouble() : 0.0;
        if (json.has("keys")) {
            for (JsonElement e : json.getAsJsonArray("keys")) {
                JsonObject o = e.getAsJsonObject();
                Key k = new Key();
                k.t = o.has("t") ? o.get("t").getAsDouble() : 0.0;
                JsonElement p = o.get("pos");
                if (p != null && p.isJsonObject()) {
                    JsonObject po = p.getAsJsonObject();
                    k.posEntity = Scene.str(po, "entity", "actor");
                    k.posOffset = Scene.vec(po.get("offset"), Vec3.ZERO);
                    k.posRelative = po.has("relative") && po.get("relative").getAsBoolean();
                } else {
                    k.pos = Scene.vec(p, new Vec3(4, 2, 4));
                }
                JsonElement la = o.get("lookAt");
                if (la != null && la.isJsonPrimitive()) k.lookRef = la.getAsString();
                else if (la != null && la.isJsonArray()) k.lookPos = Scene.vec(la, Vec3.ZERO);
                if (o.has("lookOffset")) k.lookOffset = Scene.vec(o.get("lookOffset"), Vec3.ZERO);
                if (o.has("yaw")) k.yaw = o.get("yaw").getAsFloat();
                if (o.has("pitch")) k.pitch = o.get("pitch").getAsFloat();
                if (o.has("fov")) k.fov = o.get("fov").getAsDouble();
                if (o.has("roll")) k.roll = o.get("roll").getAsDouble();
                k.ease = Scene.str(o, "ease", "linear");
                k.cut = o.has("cut") && o.get("cut").getAsBoolean();
                keys.add(k);
            }
        }
        keys.sort(Comparator.comparingDouble(k -> k.t));
        // Carry fov/roll forward, then backward, so every key has values.
        double fov = Double.NaN, roll = Double.NaN;
        for (Key k : keys) {
            if (Double.isNaN(k.fov)) k.fov = fov; else fov = k.fov;
            if (Double.isNaN(k.roll)) k.roll = roll; else roll = k.roll;
        }
        fov = Double.NaN;
        roll = Double.NaN;
        for (int i = keys.size() - 1; i >= 0; i--) {
            Key k = keys.get(i);
            if (Double.isNaN(k.fov)) k.fov = fov; else fov = k.fov;
            if (Double.isNaN(k.roll)) k.roll = roll; else roll = k.roll;
        }
        for (Key k : keys) {
            if (Double.isNaN(k.fov)) k.fov = 60.0;
            if (Double.isNaN(k.roll)) k.roll = 0.0;
        }
    }

    // ---------------------------------------------------------------- evaluation

    Pose evaluate(double t, Refs refs, float partial) {
        Pose base = orbit != null ? evaluateOrbit(t, refs, partial) : evaluateKeys(t, refs, partial);
        if (shake <= 0.0) return base;
        double a = shake;
        double ox = noise(t, 0.37, 1.1) * 0.12 * a;
        double oy = noise(t, 0.53, 2.3) * 0.08 * a;
        double oz = noise(t, 0.29, 3.7) * 0.12 * a;
        float dyaw = (float) (noise(t, 0.61, 4.9) * 1.2 * a);
        float dpitch = (float) (noise(t, 0.47, 6.1) * 0.9 * a);
        float droll = (float) (noise(t, 0.33, 7.3) * 0.8 * a);
        return new Pose(base.x + ox, base.y + oy, base.z + oz, base.yaw + dyaw, base.pitch + dpitch,
                base.roll + droll, base.fov);
    }

    private static double noise(double t, double f, double phase) {
        return 0.55 * Math.sin(2 * Math.PI * f * t + phase)
                + 0.30 * Math.sin(2 * Math.PI * f * 2.31 * t + phase * 1.7)
                + 0.15 * Math.sin(2 * Math.PI * f * 4.87 * t + phase * 2.9);
    }

    private Pose evaluateOrbit(double t, Refs refs, float partial) {
        Vec3 center;
        Vec3 lookOffset;
        JsonElement c = orbit.get("center");
        if (c != null && c.isJsonPrimitive()) {
            String ref = c.getAsString();
            Vec3 p = refs.position(ref, partial);
            center = p != null ? p : anchor;
            lookOffset = orbit.has("lookOffset") ? Scene.vec(orbit.get("lookOffset"), Vec3.ZERO)
                    : new Vec3(0, refs.height(ref) * 0.6, 0);
        } else {
            center = anchor.add(Scene.vec(c, Vec3.ZERO));
            lookOffset = Scene.vec(orbit.get("lookOffset"), Vec3.ZERO);
        }
        double radius = orbit.has("radius") ? orbit.get("radius").getAsDouble() : 4.0;
        double height = orbit.has("height") ? orbit.get("height").getAsDouble() : 1.6;
        double deg = (orbit.has("startDeg") ? orbit.get("startDeg").getAsDouble() : 0.0)
                + (orbit.has("degPerSec") ? orbit.get("degPerSec").getAsDouble() : 12.0) * t;
        double r = Math.toRadians(deg);
        Vec3 pos = center.add(Math.cos(r) * radius, height, Math.sin(r) * radius);
        Vec3 target = center.add(lookOffset);
        float fov = orbit.has("fov") ? orbit.get("fov").getAsFloat()
                : keys.isEmpty() ? 60.0F : (float) scalar(t, true);
        float roll = keys.isEmpty() ? 0.0F : (float) scalar(t, false);
        float[] yp = lookAngles(pos, target, 0, 0);
        return new Pose(pos.x, pos.y, pos.z, yp[0], yp[1], roll, fov);
    }

    private Pose evaluateKeys(double t, Refs refs, float partial) {
        if (keys.isEmpty()) {
            Vec3 pos = anchor.add(4, 2.2, 4);
            float[] yp = lookAngles(pos, anchor.add(0, 1, 0), 0, 0);
            return new Pose(pos.x, pos.y, pos.z, yp[0], yp[1], 0, 60);
        }
        int[] shot = shotRange(t);
        int from = shot[0], to = shot[1];
        int n = to - from;
        Vec3[] pos = new Vec3[n];
        Vec3[] look = new Vec3[n];
        double[] times = new double[n];
        double[] fovs = new double[n];
        double[] rolls = new double[n];
        for (int i = 0; i < n; i++) {
            Key k = keys.get(from + i);
            times[i] = k.t;
            pos[i] = keyPos(k, refs, partial);
            look[i] = keyLook(k, pos[i], refs, partial);
            fovs[i] = k.fov;
            rolls[i] = k.roll;
        }
        Vec3 p = interpolate(times, pos, t, from);
        Vec3 l = interpolate(times, look, t, from);
        double fov = interpolateScalar(times, fovs, t, from);
        double roll = interpolateScalar(times, rolls, t, from);
        float[] yp = lookAngles(p, l, keys.get(from).yaw != null ? keys.get(from).yaw : 0,
                keys.get(from).pitch != null ? keys.get(from).pitch : 0);
        return new Pose(p.x, p.y, p.z, yp[0], yp[1], (float) roll, (float) fov);
    }

    private double scalar(double t, boolean fov) {
        int[] shot = shotRange(t);
        int n = shot[1] - shot[0];
        double[] times = new double[n];
        double[] vals = new double[n];
        for (int i = 0; i < n; i++) {
            Key k = keys.get(shot[0] + i);
            times[i] = k.t;
            vals[i] = fov ? k.fov : k.roll;
        }
        return interpolateScalar(times, vals, t, shot[0]);
    }

    /** [from, to) key indices of the shot (keys between hard cuts) that contains time t. */
    private int[] shotRange(double t) {
        int start = 0;
        for (int i = 1; i < keys.size(); i++) {
            if (keys.get(i).cut && keys.get(i).t <= t) start = i;
        }
        int end = keys.size();
        for (int i = start + 1; i < keys.size(); i++) {
            if (keys.get(i).cut) {
                end = i;
                break;
            }
        }
        return new int[]{start, end};
    }

    private Vec3 keyPos(Key k, Refs refs, float partial) {
        if (k.posEntity != null) {
            Vec3 e = refs.position(k.posEntity, partial);
            if (e == null) e = anchor;
            Vec3 off = k.posOffset;
            if (k.posRelative) {
                double yaw = Math.toRadians(refs.bodyYaw(k.posEntity, partial));
                double cos = Math.cos(yaw), sin = Math.sin(yaw);
                // entity local frame: +z forward, +x left (Minecraft yaw convention)
                off = new Vec3(off.x * cos - off.z * sin, off.y, off.x * sin + off.z * cos);
            }
            return e.add(off);
        }
        return anchor.add(k.pos);
    }

    private Vec3 keyLook(Key k, Vec3 camPos, Refs refs, float partial) {
        if (k.lookRef != null) {
            Vec3 e = refs.position(k.lookRef, partial);
            if (e == null) e = anchor;
            Vec3 off = k.lookOffset != null ? k.lookOffset : new Vec3(0, refs.height(k.lookRef) * 0.6, 0);
            return e.add(off);
        }
        if (k.lookPos != null) {
            return anchor.add(k.lookPos).add(k.lookOffset != null ? k.lookOffset : Vec3.ZERO);
        }
        float yaw = k.yaw != null ? k.yaw : 0;
        float pitch = k.pitch != null ? k.pitch : 0;
        return camPos.add(direction(yaw, pitch).scale(10.0));
    }

    private Vec3 interpolate(double[] times, Vec3[] v, double t, int keyOffset) {
        int n = v.length;
        if (n == 1 || t <= times[0]) return v[0];
        if (t >= times[n - 1]) return v[n - 1];
        int j = 0;
        while (j < n - 2 && t >= times[j + 1]) j++;
        double dt = times[j + 1] - times[j];
        double u = dt <= 1e-9 ? 1.0 : (t - times[j]) / dt;
        u = ease(keys.get(keyOffset + j + 1).ease, u);
        if (linear) return v[j].add(v[j + 1].subtract(v[j]).scale(u));
        Vec3 m0 = tangent(times, v, j);
        Vec3 m1 = tangent(times, v, j + 1);
        double u2 = u * u, u3 = u2 * u;
        double h00 = 2 * u3 - 3 * u2 + 1, h10 = u3 - 2 * u2 + u, h01 = -2 * u3 + 3 * u2, h11 = u3 - u2;
        return v[j].scale(h00).add(m0.scale(h10 * dt)).add(v[j + 1].scale(h01)).add(m1.scale(h11 * dt));
    }

    private static Vec3 tangent(double[] times, Vec3[] v, int i) {
        int n = v.length;
        if (i == 0) return v[1].subtract(v[0]).scale(1.0 / Math.max(1e-6, times[1] - times[0]));
        if (i == n - 1) return v[n - 1].subtract(v[n - 2]).scale(1.0 / Math.max(1e-6, times[n - 1] - times[n - 2]));
        return v[i + 1].subtract(v[i - 1]).scale(1.0 / Math.max(1e-6, times[i + 1] - times[i - 1]));
    }

    private double interpolateScalar(double[] times, double[] v, double t, int keyOffset) {
        Vec3[] vv = new Vec3[v.length];
        for (int i = 0; i < v.length; i++) vv[i] = new Vec3(v[i], 0, 0);
        return interpolate(times, vv, t, keyOffset).x;
    }

    static double ease(String name, double u) {
        u = Math.max(0.0, Math.min(1.0, u));
        return switch (name == null ? "linear" : name) {
            case "inSine" -> 1 - Math.cos(u * Math.PI / 2);
            case "outSine" -> Math.sin(u * Math.PI / 2);
            case "inOutSine" -> -(Math.cos(Math.PI * u) - 1) / 2;
            case "inCubic" -> u * u * u;
            case "outCubic" -> 1 - Math.pow(1 - u, 3);
            case "inOutCubic" -> u < 0.5 ? 4 * u * u * u : 1 - Math.pow(-2 * u + 2, 3) / 2;
            case "inOutQuad" -> u < 0.5 ? 2 * u * u : 1 - Math.pow(-2 * u + 2, 2) / 2;
            case "inOutQuint" -> u < 0.5 ? 16 * Math.pow(u, 5) : 1 - Math.pow(-2 * u + 2, 5) / 2;
            default -> u;
        };
    }

    /** Minecraft view direction: yaw 0 = +Z (south), 90 = -X (west); positive pitch looks down. */
    static Vec3 direction(float yaw, float pitch) {
        double y = Math.toRadians(yaw), p = Math.toRadians(pitch);
        return new Vec3(-Math.sin(y) * Math.cos(p), -Math.sin(p), Math.cos(y) * Math.cos(p));
    }

    static float[] lookAngles(Vec3 from, Vec3 to, float fallbackYaw, float fallbackPitch) {
        Vec3 d = to.subtract(from);
        double horiz = Math.sqrt(d.x * d.x + d.z * d.z);
        if (horiz < 1e-6 && Math.abs(d.y) < 1e-6) return new float[]{fallbackYaw, fallbackPitch};
        float yaw = (float) Math.toDegrees(Math.atan2(-d.x, d.z));
        float pitch = (float) Math.toDegrees(Math.atan2(-d.y, horiz));
        return new float[]{yaw, pitch};
    }
}
