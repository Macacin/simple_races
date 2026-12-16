package net.simpleraces.director;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.DeathScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

/**
 * One recorded take of a scene. Driven from render frames and client ticks by {@link PreviewDirector}.
 *
 * <p>Timing model: after N client ticks the world can be rendered at any absolute game time A in [N-1, N] by
 * choosing the partial tick p = A - (N-1). The game runs slowed down ({@code /tick rate}), so every output frame
 * i is rendered exactly at A = a0 + G(i) (with a few identical "settle" frames before the capture so temporal
 * shader effects converge), independent of how fast the PC renders.</p>
 */
final class Take implements PreviewDirector.Op {
    enum Phase {STAGE1, LOAD, STAGE2, CHUNKS, CALIB, RATE, WARMUP, RECORD, FINISH, DONE}

    private final String id;
    private final Scene scene;
    private final boolean dry;
    private final boolean preview;
    private final Path outDir;
    private final int outWidth;
    private final float quality;
    private final Double forcedTickRate;
    private final Integer forcedSettle;

    private Phase phase = Phase.STAGE1;
    private CompletableFuture<?> pending;
    private long phaseStartMs = System.currentTimeMillis();
    private int phaseFrames;
    private String error;
    private final List<String> warnings = new ArrayList<>();
    private final JsonArray prepOutput = new JsonArray();

    // timing
    private double a0;
    private int nextFrame;
    private int settleCount;
    private double lastRenderedA = Double.NaN;
    private double tickRate = 20.0;
    private int settle;
    private boolean captureNow;
    private float captureP;
    private CameraPath.Pose capturePose;
    private boolean overridden;
    private float savedResidual;
    private float savedDelta;
    private long lastFrameNs;
    private double ftEmaMs = 16.0;

    // actions
    private int nextAction;
    private Look look;
    private Mine mine;

    // results
    private FrameSink sink;
    // Calibration: real captures into a discarding sink to measure the wall time of one output frame.
    private FrameSink calibSink;
    private int calibSettle;
    private int calibCaptures;
    private long calibStartNs;
    private boolean calibCaptureNow;
    private double msPerOut = -1;
    private long lastRateDropTick = -1000;
    // Variable tick rate: the rate follows the slow-motion curve one output second ahead.
    private double perOutMs = 100.0;
    private boolean recordRateSet;
    private int lastRateChangeFrame = -100;
    private final JsonArray frameInfo = new JsonArray();
    private final JsonArray focusOut = new JsonArray();
    private int lateFrames;
    private double maxLate;

    // entity references
    private final Map<String, Integer> tagIds = new HashMap<>();
    private final Map<String, Long> tagMissUntil = new HashMap<>();

    private record Look(float yaw0, float pitch0, Float yaw, Float pitch, String ref, Vec3 pos, Vec3 offset,
                        long start, int dur, String ease) {}

    private record Mine(BlockPos pos, Vec3 aim, KeyMapping key, long timeoutTick) {}

    Take(String id, Scene scene, JsonObject op) throws Exception {
        this.id = id;
        this.scene = scene;
        this.dry = op.has("dry") && op.get("dry").getAsBoolean();
        this.preview = op.has("preview") && op.get("preview").getAsBoolean();
        this.outWidth = op.has("outWidth") ? op.get("outWidth").getAsInt() : (preview ? 640 : 1280);
        this.quality = op.has("quality") ? op.get("quality").getAsFloat() : (preview ? 0.85F : 0.95F);
        this.forcedTickRate = op.has("tickRate") ? op.get("tickRate").getAsDouble() : null;
        this.forcedSettle = op.has("settle") ? op.get("settle").getAsInt() : null;
        String takeName;
        Path clipDir = DirectorIo.dir("out").resolve(scene.clip);
        if (op.has("take")) {
            takeName = (preview ? "preview_" : "take_") + op.get("take").getAsString();
        } else {
            int n = 1;
            while (Files.exists(clipDir.resolve((preview ? "preview_" : "take_") + n))) n++;
            takeName = (preview ? "preview_" : "take_") + n;
        }
        this.outDir = clipDir.resolve(takeName);
        if (Files.exists(outDir)) {
            try (var s = Files.list(outDir)) {
                for (Path p : s.toList()) Files.deleteIfExists(p);
            }
        }
        Files.createDirectories(outDir);
    }

    @Override
    public String name() {
        return "run " + scene.clip;
    }

    // ================================================================== render frames

    @Override
    public boolean frame() {
        Minecraft mc = Minecraft.getInstance();
        long now = System.nanoTime();
        if (lastFrameNs != 0) {
            double ms = (now - lastFrameNs) / 1.0e6;
            ftEmaMs = ftEmaMs * 0.9 + Math.min(ms, 250.0) * 0.1;
        }
        lastFrameNs = now;
        phaseFrames++;
        try {
            if (phase != Phase.FINISH && phase != Phase.DONE) {
                if (mc.level == null || mc.player == null) throw new IllegalStateException("left the world");
                if (mc.player.isDeadOrDying() || mc.screen instanceof DeathScreen) throw new IllegalStateException("actor died");
            }
            switch (phase) {
                case STAGE1 -> stage1();
                case LOAD -> load();
                case STAGE2 -> stage2();
                case CHUNKS -> chunks();
                case CALIB -> calib();
                case RATE -> rate();
                case WARMUP -> warmup();
                case RECORD -> record();
                case FINISH -> finish();
                case DONE -> {
                    return true;
                }
            }
        } catch (Throwable t) {
            fail(t);
        }
        return phase == Phase.DONE;
    }

    private void enter(Phase p) {
        DirectorIo.log("[" + scene.clip + "] " + phase + " -> " + p);
        phase = p;
        phaseStartMs = System.currentTimeMillis();
        phaseFrames = 0;
    }

    private long phaseMs() {
        return System.currentTimeMillis() - phaseStartMs;
    }

    private void fail(Throwable t) {
        if (error == null) {
            error = t.getClass().getSimpleName() + ": " + t.getMessage();
            DirectorIo.LOG.error("[SR-Director] take failed", t);
            DirectorIo.log("ERROR " + error);
        }
        if (phase != Phase.FINISH && phase != Phase.DONE) enter(Phase.FINISH);
    }

    @Override
    public void abort(String why) {
        if (phase == Phase.FINISH || phase == Phase.DONE) return;
        if (error == null) error = "aborted: " + why;
        enter(Phase.FINISH);
    }

    private boolean awaitPending() throws Exception {
        if (pending == null) return true;
        if (!pending.isDone()) {
            if (phaseMs() > 60_000) throw new IllegalStateException("server task timeout in " + phase);
            return false;
        }
        CompletableFuture<?> f = pending;
        pending = null;
        f.get();
        return true;
    }

    private void stage1() throws Exception {
        if (pending == null && phaseFrames == 1) {
            Vec3 pos = scene.abs(Scene.vec(scene.actor.get("pos"), Vec3.ZERO));
            float yaw = scene.actor.has("yaw") ? scene.actor.get("yaw").getAsFloat() : 0F;
            float pitch = scene.actor.has("pitch") ? scene.actor.get("pitch").getAsFloat() : 0F;
            pending = ServerBridge.submit(server -> {
                ServerPlayer p = ServerBridge.actor(server);
                server.tickRateManager().setFrozen(false);
                ServerBridge.setTickRate(server, 20.0F);
                for (String rule : new String[]{"doMobSpawning false", "doDaylightCycle false", "doWeatherCycle false",
                        "sendCommandFeedback false", "commandBlockOutput false", "doInsomnia false",
                        "doPatrolSpawning false", "doTraderSpawning false", "doWardenSpawning false",
                        "announceAdvancements false", "doFireTick false", "showDeathMessages false",
                        "doImmediateRespawn true", "logAdminCommands false"}) {
                    ServerBridge.command(server, p, "gamerule " + rule);
                }
                ServerLevel level = ServerBridge.level(server, scene.dimension);
                level.setDayTime(scene.time);
                switch (scene.weather) {
                    case "rain" -> level.setWeatherParameters(0, 120000, true, false);
                    case "thunder" -> level.setWeatherParameters(0, 120000, true, true);
                    default -> level.setWeatherParameters(120000, 0, false, false);
                }
                p.teleportTo(level, pos.x, pos.y, pos.z, yaw, pitch);
                return null;
            });
        }
        if (awaitPending()) enter(Phase.LOAD);
    }

    private void load() {
        Minecraft mc = Minecraft.getInstance();
        if (phaseFrames == 1) {
            DirectorCamera.begin(scene.hud, scene.hudLayers, scene.guiScale);
        }
        DirectorCamera.pose = scene.camera.evaluate(0, refs(), mc.getTimer().getGameTimeDeltaPartialTick(true));
        int cx = Mth.floor(scene.anchor.x) >> 4, cz = Mth.floor(scene.anchor.z) >> 4;
        boolean loaded = true;
        for (int dx = -2; dx <= 2 && loaded; dx++) {
            for (int dz = -2; dz <= 2; dz++) {
                if (!mc.level.hasChunk(cx + dx, cz + dz)) {
                    loaded = false;
                    break;
                }
            }
        }
        if ((loaded && phaseMs() > 1500) || phaseMs() > 30_000) {
            if (!loaded) warn("chunks around the anchor not loaded after 30 s");
            enter(Phase.STAGE2);
        }
    }

    private void stage2() throws Exception {
        if (pending == null && phaseFrames == 1) {
            JsonObject actor = scene.actor;
            Vec3 pos = scene.abs(Scene.vec(actor.get("pos"), Vec3.ZERO));
            float yaw = actor.has("yaw") ? actor.get("yaw").getAsFloat() : 0F;
            float pitch = actor.has("pitch") ? actor.get("pitch").getAsFloat() : 0F;
            Float health = actor.has("health") && !actor.get("health").isJsonNull() ? actor.get("health").getAsFloat() : null;
            boolean keepRaceSkin = !actor.has("keepRaceSkin") || actor.get("keepRaceSkin").getAsBoolean();
            List<String> equip = new ArrayList<>();
            addEquip(equip, "weapon.mainhand", actor.get("mainhand"));
            addEquip(equip, "weapon.offhand", actor.get("offhand"));
            if (actor.has("armor") && actor.get("armor").isJsonObject()) {
                JsonObject armor = actor.getAsJsonObject("armor");
                for (String slot : new String[]{"head", "chest", "legs", "feet"}) addEquip(equip, "armor." + slot, armor.get(slot));
            }
            if (actor.has("hotbar") && actor.get("hotbar").isJsonArray()) {
                JsonArray hb = actor.getAsJsonArray("hotbar");
                for (int i = 0; i < Math.min(9, hb.size()); i++) addEquip(equip, "hotbar." + i, hb.get(i));
            }
            pending = ServerBridge.submit(server -> {
                ServerPlayer p = ServerBridge.actor(server);
                ServerLevel level = ServerBridge.level(server, scene.dimension);
                int removed = ServerBridge.clearEntities(level, scene.anchor, scene.clearRadius, scene.keepHanging);
                DirectorIo.log("  cleared " + removed + " entities");
                ServerBridge.command(server, p, "effect clear @s");
                for (String note : ConfigOverrides.apply(scene.config)) {
                    DirectorIo.log("  " + note);
                    if (note.startsWith("WARN")) warnings.add(note);
                }
                if (scene.race != null) ServerBridge.applyRace(p, scene.race, keepRaceSkin);
                ServerBridge.resetActor(p, scene.gamemode, health);
                for (String c : equip) ServerBridge.command(server, p, c);
                p.teleportTo(level, pos.x, pos.y, pos.z, yaw, pitch);
                p.setYHeadRot(yaw);
                for (String c : scene.prep) {
                    String cmd = scene.expand(c);
                    List<String> out = ServerBridge.command(server, p, cmd);
                    JsonObject o = new JsonObject();
                    o.addProperty("cmd", cmd);
                    JsonArray lines = new JsonArray();
                    out.forEach(lines::add);
                    o.add("out", lines);
                    synchronized (prepOutput) {
                        prepOutput.add(o);
                    }
                }
                return null;
            });
        }
        if (!awaitPending()) return;
        // client side: start from a clean, non-interpolated pose
        Minecraft mc = Minecraft.getInstance();
        float yaw = scene.actor.has("yaw") ? scene.actor.get("yaw").getAsFloat() : 0F;
        float pitch = scene.actor.has("pitch") ? scene.actor.get("pitch").getAsFloat() : 0F;
        setActorRotation(mc.player, yaw, pitch, true);
        InputSim.releaseAll();
        for (JsonObject a : scene.actions) {
            if ("key".equals(Scene.str(a, "type", ""))) {
                KeyMapping km = InputSim.find(Scene.str(a, "key", ""));
                if (km != null) InputSim.stripModifier(km);
                else warn("unknown key mapping " + Scene.str(a, "key", ""));
            }
        }
        if (mc.screen != null) mc.setScreen(null);
        enter(Phase.CHUNKS);
    }

    private static void addEquip(List<String> cmds, String slot, JsonElement item) {
        if (item == null || item.isJsonNull()) return;
        String s = item.getAsString();
        if (s.isBlank()) return;
        cmds.add("item replace entity @s " + slot + " with " + s);
    }

    private void chunks() {
        Minecraft mc = Minecraft.getInstance();
        DirectorCamera.pose = scene.camera.evaluate(0, refs(), mc.getTimer().getGameTimeDeltaPartialTick(true));
        boolean ready = mc.levelRenderer.hasRenderedAllSections();
        long ms = phaseMs();
        if ((ready && ms > 2500 && phaseFrames > 60) || ms > 45_000) {
            if (!ready) warn("terrain not fully built after 45 s");
            enter(dry ? Phase.RATE : Phase.CALIB);
        }
    }

    /**
     * Renders the opening pose with the recording cadence (settle renders + one real capture) into a discarding
     * sink, so the tick rate accounts for read-back, resampling, JPEG encoding and encoder back-pressure.
     */
    private void calib() throws Exception {
        Minecraft mc = Minecraft.getInstance();
        DirectorCamera.pose = scene.camera.evaluate(0, refs(), mc.getTimer().getGameTimeDeltaPartialTick(true));
        if (calibSink == null) {
            calibSettle = forcedSettle != null ? forcedSettle : (preview ? 0 : scene.settle);
            calibSink = new FrameSink(outDir, outWidth, quality, true);
            calibCaptures = 0;
            calibStartNs = 0;
            return;
        }
        if (calibStartNs == 0) {
            calibStartNs = System.nanoTime();
            return;
        }
        double elapsed = (System.nanoTime() - calibStartNs) / 1.0e6;
        if ((calibCaptures >= 40 && elapsed > 2500) || elapsed > 12_000) {
            msPerOut = calibCaptures > 0 ? elapsed / calibCaptures : (calibSettle + 1) * ftEmaMs + 40.0;
            calibSink.close();
            calibSink = null;
            DirectorIo.log(String.format("[%s] calibration: %d captures, %.1f ms per output frame (settle %d)",
                    scene.clip, calibCaptures, msPerOut, calibSettle));
            enter(Phase.RATE);
            return;
        }
        calibCaptureNow = (phaseFrames % (calibSettle + 1)) == 0;
    }

    /** Tick rate that keeps up with the densest output frames (per game tick) in the next output second. */
    private double neededRate(int fromFrame) {
        if (forcedTickRate != null) return forcedTickRate;
        int to = Math.min(scene.frames - 1, fromFrame + scene.fps);
        double maxOutPerTick = 0;
        for (int k = Math.max(1, fromFrame); k <= to; k++) {
            double dt = scene.gameTicksAtFrame[k] - scene.gameTicksAtFrame[k - 1];
            maxOutPerTick = Math.max(maxOutPerTick, dt > 1e-6 ? 1.0 / dt : 60.0);
        }
        if (maxOutPerTick == 0) maxOutPerTick = scene.fps / 20.0;
        double r = 0.7 * 1000.0 / (maxOutPerTick * perOutMs);
        double cap = scene.tickRate > 0 ? scene.tickRate : 20.0;
        return Math.max(1.0, Math.min(Math.min(cap, 20.0), Math.floor(r * 4.0) / 4.0));
    }

    private void changeRate(double rate, int frame) {
        tickRate = rate;
        lastRateChangeFrame = frame;
        float r = (float) rate;
        ServerBridge.submit(server -> {
            ServerBridge.setTickRate(server, r);
            return null;
        });
    }

    private void rate() throws Exception {
        if (pending == null && phaseFrames == 1) {
            settle = forcedSettle != null ? forcedSettle : (preview ? 0 : scene.settle);
            double outPerTick = scene.fps / (20.0 * scene.minSpeed);
            double ft = Math.max(4.0, ftEmaMs);
            // Wall time of one output frame: measured by CALIB (settle renders + capture), else estimated.
            double perOut = msPerOut > 0 ? msPerOut : (settle + 1) * ft + 40.0;
            if (msPerOut > 0 && settle != calibSettle) perOut += (settle - calibSettle) * ft;
            double auto = 0.6 * 1000.0 / (outPerTick * perOut);
            while (auto < 1.0 && settle > 0) {
                settle--;
                perOut -= ft;
                auto = 0.6 * 1000.0 / (outPerTick * perOut);
                warn("settle reduced to " + settle + " to keep up (" + Math.round(perOut) + " ms per output frame)");
            }
            if (auto < 1.0) warn(String.format("too slow even at 1 tick/s: %.0f ms per output frame, expect late frames", perOut));
            perOutMs = perOut;
            double first = neededRate(0);
            int warm = Math.max(1, (int) Math.round(scene.warmup * 20.0));
            // Long warm-ups run at full speed; the recording rate is set shortly before the first frame.
            recordRateSet = warm <= 12;
            tickRate = recordRateSet ? first : 20.0;
            DirectorIo.log(String.format("[%s] frame %.1f ms, %.1f ms per output, out/tick %.2f (slowest), settle %d -> "
                    + "first rate %.2f, min rate %.2f, warm-up at %.2f", scene.clip, ft, perOut, outPerTick, settle, first,
                    Math.max(1.0, Math.min(20.0, auto)), tickRate));
            float r = (float) tickRate;
            pending = ServerBridge.submit(server -> {
                ServerBridge.setTickRate(server, r);
                return null;
            });
        }
        if (!awaitPending()) return;
        Minecraft mc = Minecraft.getInstance();
        float clientRate = mc.level.tickRateManager().tickrate();
        // Citadel quantizes the tick length to whole milliseconds, so allow a small mismatch.
        if (Math.abs(clientRate - tickRate) < 0.02 * tickRate + 0.01 || phaseMs() > 3000) {
            if (phaseMs() > 3000) warn(String.format("client tick rate %.3f, wanted %.3f", clientRate, tickRate));
            else tickRate = clientRate;
            ServerBridge.submit(server -> {
                DirectorIo.log("[" + scene.clip + "] " + ServerBridge.tickRateInfo(server));
                return null;
            });
            if (!dry) sink = new FrameSink(outDir, outWidth, quality);
            int warm = Math.max(1, (int) Math.round(scene.warmup * 20.0));
            a0 = PreviewDirector.ticks + warm;
            enter(Phase.WARMUP);
        }
    }

    private void warmup() {
        Minecraft mc = Minecraft.getInstance();
        DirectorCamera.pose = scene.camera.evaluate(0, refs(), mc.getTimer().getGameTimeDeltaPartialTick(true));
        if (!recordRateSet && PreviewDirector.ticks >= a0 - 10) {
            recordRateSet = true;
            changeRate(neededRate(0), 0);
        }
        if (PreviewDirector.ticks >= a0) {
            nextFrame = 0;
            settleCount = 0;
            enter(Phase.RECORD);
            record();
        }
    }

    private void record() {
        long n = PreviewDirector.ticks;
        int i = nextFrame;
        double target = a0 + scene.gameTicksAtFrame[i];
        float natural = Hacks.residual();
        double renderA;
        CameraPath.Pose pose;
        float p;
        if (target <= n) {
            double pr = target - (n - 1);
            double late = 0;
            if (pr < 0) {
                late = -pr;
                pr = 0;
            }
            p = (float) Math.min(1.0, pr);
            renderA = (n - 1) + p;
            pose = scene.camera.evaluate(i / (double) scene.fps, refs(), p);
            settleCount++;
            double mspt = 1000.0 / Math.max(1.0, tickRate);
            boolean lastChance = natural + (ftEmaMs * 1.6) / mspt >= 1.0;
            if (settleCount > settle || lastChance || late > 0) {
                captureNow = true;
                captureP = p;
                capturePose = pose;
                if (late > 0) {
                    lateFrames++;
                    maxLate = Math.max(maxLate, late);
                    if (late > 0.3 && tickRate > 1.0 && n - lastRateDropTick > 10) {
                        lastRateDropTick = n;
                        perOutMs *= 1.35; // the calibration was optimistic: keep later rates lower too
                        changeRate(Math.max(1.0, Math.floor(tickRate * 0.7 * 4.0) / 4.0), i);
                        warn(String.format("late %.2f ticks at frame %d: tick rate lowered to %.2f", late, i, tickRate));
                    }
                } else if (forcedTickRate == null && i - lastRateChangeFrame >= 6) {
                    double want = neededRate(i + 1);
                    if (Math.abs(want - tickRate) > 0.12 * tickRate) changeRate(want, i);
                }
                JsonArray fi = new JsonArray();
                fi.add(i);
                fi.add(round(scene.gameTicksAtFrame[i], 4));
                fi.add(round(renderA - a0, 4));
                fi.add(round(p, 4));
                fi.add(round(late, 4));
                fi.add(round(pose.x(), 3));
                fi.add(round(pose.y(), 3));
                fi.add(round(pose.z(), 3));
                fi.add(round(pose.yaw(), 2));
                fi.add(round(pose.pitch(), 2));
                fi.add(round(pose.roll(), 2));
                fi.add(round(pose.fov(), 2));
                frameInfo.add(fi);
            }
        } else {
            double prev = i > 0 ? a0 + scene.gameTicksAtFrame[i - 1] : a0;
            renderA = Math.max(n - 1, Math.min(n, prev));
            p = (float) (renderA - (n - 1));
            pose = scene.camera.evaluate(Math.max(0, i - 1) / (double) scene.fps, refs(), p);
        }
        double delta = Double.isNaN(lastRenderedA) ? 0.0 : Math.max(0.0, renderA - lastRenderedA);
        if (Hacks.canOverrideTime()) {
            savedResidual = natural;
            savedDelta = Hacks.deltaTicks();
            Hacks.setResidual(p);
            Hacks.setDeltaTicks((float) delta);
            overridden = true;
        }
        Hacks.setIrisTime(600.0 + (renderA - a0) / 20.0, delta / 20.0);
        lastRenderedA = renderA;
        DirectorCamera.pose = pose;
    }

    @Override
    public void renderPost() {
        try {
            if (phase == Phase.CALIB && calibSink != null && calibCaptureNow) {
                calibCaptureNow = false;
                calibSink.capture("calib");
                calibCaptures++;
            }
            if (phase == Phase.RECORD && captureNow) {
                captureNow = false;
                int i = nextFrame;
                if (sink != null) sink.capture(String.format("f_%05d", i));
                recordFocus(i);
                nextFrame++;
                settleCount = 0;
                if (sink != null && sink.error.get() != null) throw new IllegalStateException(sink.error.get());
                if (nextFrame >= scene.frames) enter(Phase.FINISH);
            }
        } catch (Throwable t) {
            fail(t);
        } finally {
            if (overridden) {
                Hacks.setResidual(savedResidual);
                Hacks.setDeltaTicks(savedDelta);
                overridden = false;
            }
        }
    }

    private void finish() {
        if (phaseFrames == 1) {
            InputSim.releaseAll();
            InputSim.restoreModifiers();
            look = null;
            mine = null;
            DirectorCamera.end();
            pending = ServerBridge.submit(server -> {
                ServerBridge.setTickRate(server, 20.0F);
                ConfigOverrides.restore();
                return null;
            });
            if (sink != null) sink.close();
            if (calibSink != null) {
                calibSink.close();
                calibSink = null;
            }
            writeMeta();
            JsonObject r = new JsonObject();
            r.addProperty("ok", error == null);
            if (error != null) r.addProperty("error", error);
            r.addProperty("clip", scene.clip);
            r.addProperty("dir", DirectorIo.root().relativize(outDir).toString().replace('\\', '/'));
            r.addProperty("frames", nextFrame);
            r.addProperty("written", sink == null ? 0 : sink.written.get());
            r.addProperty("tickRate", tickRate);
            r.addProperty("settle", settle);
            r.addProperty("lateFrames", lateFrames);
            r.addProperty("maxLateTicks", round(maxLate, 4));
            r.addProperty("frameMs", round(ftEmaMs, 1));
            JsonArray w = new JsonArray();
            warnings.forEach(w::add);
            r.add("warnings", w);
            r.add("prep", prepOutput);
            DirectorIo.result(id, r);
        }
        if (pending != null && !pending.isDone() && phaseMs() < 5000) return;
        enter(Phase.DONE);
    }

    @Override
    public boolean writesOwnResult() {
        return true;
    }

    private void writeMeta() {
        JsonObject m = new JsonObject();
        m.addProperty("clip", scene.clip);
        m.addProperty("fps", scene.fps);
        m.addProperty("frames", nextFrame);
        m.addProperty("plannedFrames", scene.frames);
        m.addProperty("width", sink == null ? 0 : sink.outWidth());
        m.addProperty("height", sink == null ? 0 : sink.outHeight());
        Minecraft mc = Minecraft.getInstance();
        m.addProperty("source", mc.getMainRenderTarget().width + "x" + mc.getMainRenderTarget().height);
        m.addProperty("tickRate", tickRate);
        m.addProperty("settle", settle);
        m.addProperty("preview", preview);
        JsonArray stops = new JsonArray();
        for (int s : scene.stopFrames) stops.add(s);
        m.add("stops", stops);
        m.add("focus", focusOut);
        m.addProperty("lateFrames", lateFrames);
        m.addProperty("maxLateTicks", round(maxLate, 4));
        m.addProperty("grade", scene.grade);
        m.addProperty("hud", scene.hud);
        if (error != null) m.addProperty("error", error);
        JsonArray w = new JsonArray();
        warnings.forEach(w::add);
        m.add("warnings", w);
        m.addProperty("frameColumns", "i,gameTicks,renderedTicks,partial,lateTicks,x,y,z,yaw,pitch,roll,fov");
        m.add("frameInfo", frameInfo);
        m.add("scene", scene.json);
        DirectorIo.writeAtomic(outDir.resolve("meta.json"), DirectorIo.GSON.toJson(m));
    }

    // ================================================================== client ticks

    @Override
    public void tickPre() {
        Minecraft mc = Minecraft.getInstance();
        long n = PreviewDirector.ticks;
        InputSim.tick(n);
        if (phase != Phase.WARMUP && phase != Phase.RECORD) return;
        if (mc.player == null) return;
        if (mc.screen != null && !(mc.screen instanceof DeathScreen)) mc.setScreen(null);
        if (!mc.isWindowActive()) Hacks.forceMouseGrabbed();
        try {
            while (nextAction < scene.actions.size()) {
                JsonObject a = scene.actions.get(nextAction);
                double t = a.has("t") ? a.get("t").getAsDouble() : 0.0;
                if (a0 + t * 20.0 >= n + 1) break;
                nextAction++;
                fire(a, n);
            }
            if (mine != null) {
                if (mc.level.getBlockState(mine.pos).isAir() || n >= mine.timeoutTick) {
                    InputSim.release(mine.key);
                    mine = null;
                } else {
                    aimAt(mine.aim, false);
                }
            }
        } catch (Throwable t) {
            fail(t);
        }
    }

    @Override
    public void tickPost() {
        Minecraft mc = Minecraft.getInstance();
        if (look == null || mc.player == null) return;
        long n = PreviewDirector.ticks;
        double u = look.dur <= 0 ? 1.0 : Math.min(1.0, (n - look.start) / (double) look.dur);
        double e = CameraPath.ease(look.ease, u);
        float ty, tp;
        if (look.yaw != null || look.pitch != null) {
            ty = look.yaw != null ? look.yaw : look.yaw0;
            tp = look.pitch != null ? look.pitch : look.pitch0;
        } else {
            Vec3 target = look.ref != null ? refs().position(look.ref, 1.0F) : look.pos;
            if (target == null) return;
            if (look.ref != null) {
                target = target.add(look.offset != null ? look.offset : new Vec3(0, refs().height(look.ref) * 0.75, 0));
            } else if (look.offset != null) {
                target = target.add(look.offset);
            }
            float[] yp = CameraPath.lookAngles(mc.player.getEyePosition(1.0F), target, mc.player.getYRot(), mc.player.getXRot());
            ty = yp[0];
            tp = yp[1];
        }
        float yaw = (float) (look.yaw0 + Mth.wrapDegrees(ty - look.yaw0) * e);
        float pitch = (float) (look.pitch0 + (tp - look.pitch0) * e);
        setActorRotation(mc.player, yaw, Mth.clamp(pitch, -90F, 90F), false);
        if (u >= 1.0 && look.ref == null && look.pos == null) look = null;
    }

    private static void setActorRotation(Entity e, float yaw, float pitch, boolean snap) {
        e.setYRot(yaw);
        e.setXRot(pitch);
        e.setYHeadRot(yaw);
        if (snap) {
            e.yRotO = yaw;
            e.xRotO = pitch;
            if (e instanceof LivingEntity le) {
                le.yHeadRotO = yaw;
                le.yBodyRot = yaw;
                le.yBodyRotO = yaw;
            }
        }
    }

    private void fire(JsonObject a, long n) {
        Minecraft mc = Minecraft.getInstance();
        String type = Scene.str(a, "type", "");
        double dur = a.has("dur") ? a.get("dur").getAsDouble() : 0.0;
        int durTicks = Math.max(1, (int) Math.round(dur * 20.0));
        DirectorIo.log("  [" + scene.clip + "] action " + type + " @" + (n - a0) / 20.0 + "s");
        switch (type) {
            case "cmd" -> {
                String cmd = scene.expand(Scene.str(a, "cmd", ""));
                ServerBridge.submit(server -> ServerBridge.command(server, ServerBridge.actor(server), cmd));
            }
            case "look" -> {
                Float yaw = a.has("yaw") ? a.get("yaw").getAsFloat() : null;
                Float pitch = a.has("pitch") ? a.get("pitch").getAsFloat() : null;
                String ref = null;
                Vec3 pos = null;
                JsonElement la = a.get("lookAt");
                if (la != null && la.isJsonPrimitive()) ref = la.getAsString();
                else if (la != null && la.isJsonArray()) pos = scene.abs(Scene.vec(la, Vec3.ZERO));
                Vec3 off = a.has("lookOffset") ? Scene.vec(a.get("lookOffset"), Vec3.ZERO) : null;
                int d = a.has("dur") ? (int) Math.round(dur * 20.0) : 10;
                look = new Look(mc.player.getYRot(), mc.player.getXRot(), yaw, pitch, ref, pos, off, n, d,
                        Scene.str(a, "ease", "inOutSine"));
            }
            case "move" -> {
                double fwd = a.has("forward") ? a.get("forward").getAsDouble() : 0;
                double strafe = a.has("strafe") ? a.get("strafe").getAsDouble() : 0;
                long until = n + durTicks;
                if (fwd > 0.1) InputSim.hold(mc.options.keyUp, until);
                if (fwd < -0.1) InputSim.hold(mc.options.keyDown, until);
                if (strafe > 0.1) InputSim.hold(mc.options.keyLeft, until);
                if (strafe < -0.1) InputSim.hold(mc.options.keyRight, until);
                if (bool(a, "sprint")) InputSim.hold(mc.options.keySprint, until);
                if (bool(a, "sneak")) InputSim.hold(mc.options.keyShift, until);
                if (bool(a, "jump")) InputSim.hold(mc.options.keyJump, until);
            }
            case "jump" -> InputSim.hold(mc.options.keyJump, n + 2);
            case "attack" -> {
                aimFromAction(a);
                InputSim.hold(mc.options.keyAttack, n + 1);
            }
            case "use" -> {
                aimFromAction(a);
                KeyMapping km = mc.options.keyUse;
                if ("off".equals(Scene.str(a, "hand", "main"))) {
                    warn("use hand=off: off-hand use happens automatically when the main hand has no use");
                }
                InputSim.hold(km, n + durTicks);
            }
            case "mine" -> {
                BlockPos bp = BlockPos.containing(scene.abs(Scene.vec(a.get("block"), Vec3.ZERO)));
                Vec3 aim = Vec3.atCenterOf(bp);
                net.minecraft.core.Direction face = net.minecraft.core.Direction.byName(Scene.str(a, "face", ""));
                if (face != null) aim = aim.add(face.getStepX() * 0.45, face.getStepY() * 0.45, face.getStepZ() * 0.45);
                aimAt(aim, true);
                double timeout = a.has("dur") ? dur : 12.0;
                mine = new Mine(bp, aim, mc.options.keyAttack, n + Math.round(timeout * 20.0));
                InputSim.hold(mc.options.keyAttack, Long.MAX_VALUE);
            }
            case "key" -> {
                KeyMapping km = InputSim.find(Scene.str(a, "key", ""));
                if (km == null) {
                    warn("unknown key mapping " + Scene.str(a, "key", ""));
                } else {
                    InputSim.hold(km, n + durTicks);
                }
            }
            case "hotbar" -> {
                int slot = a.has("slot") ? a.get("slot").getAsInt() : 0;
                InputSim.hold(mc.options.keyHotbarSlots[Mth.clamp(slot, 0, 8)], n + 1);
            }
            case "tp" -> {
                Vec3 pos = scene.abs(Scene.vec(a.get("pos"), Vec3.ZERO));
                float yaw = a.has("yaw") ? a.get("yaw").getAsFloat() : mc.player.getYRot();
                float pitch = a.has("pitch") ? a.get("pitch").getAsFloat() : mc.player.getXRot();
                ServerBridge.submit(server -> {
                    ServerPlayer p = ServerBridge.actor(server);
                    p.teleportTo(ServerBridge.level(server, scene.dimension), pos.x, pos.y, pos.z, yaw, pitch);
                    return null;
                });
                look = null;
            }
            case "give" -> {
                String item = Scene.str(a, "item", "minecraft:air");
                int count = a.has("count") ? a.get("count").getAsInt() : 1;
                int slot = a.has("slot") ? a.get("slot").getAsInt() : 0;
                String cmd = "item replace entity @s container." + slot + " with " + item + " " + count;
                ServerBridge.submit(server -> ServerBridge.command(server, ServerBridge.actor(server), cmd));
            }
            default -> warn("unknown action type '" + type + "'");
        }
    }

    private static boolean bool(JsonObject a, String key) {
        return a.has(key) && a.get(key).getAsBoolean();
    }

    private void aimFromAction(JsonObject a) {
        if (a.has("target")) {
            String ref = a.get("target").getAsString();
            Vec3 p = refs().position(ref, 1.0F);
            if (p != null) aimAt(p.add(0, refs().height(ref) * 0.6, 0), true);
            else warn("attack/use target not found: " + ref);
        } else if (a.has("block")) {
            aimAt(Vec3.atCenterOf(BlockPos.containing(scene.abs(Scene.vec(a.get("block"), Vec3.ZERO)))), true);
        }
    }

    /** Turns the actor to the point; large corrections are logged because they show as a snap on screen. */
    private void aimAt(Vec3 point, boolean logSnap) {
        Minecraft mc = Minecraft.getInstance();
        float[] yp = CameraPath.lookAngles(mc.player.getEyePosition(1.0F), point, mc.player.getYRot(), mc.player.getXRot());
        float dy = Math.abs(Mth.wrapDegrees(yp[0] - mc.player.getYRot()));
        float dp = Math.abs(yp[1] - mc.player.getXRot());
        if (logSnap && (dy > 8 || dp > 8)) {
            warn(String.format("aim snap %.0f/%.0f deg at t=%.2fs (add a look action before it)", dy, dp,
                    (PreviewDirector.ticks - a0) / 20.0));
        }
        look = null;
        mc.player.setYRot(yp[0]);
        mc.player.setXRot(yp[1]);
        mc.player.setYHeadRot(yp[0]);
    }

    private void warn(String w) {
        if (!warnings.contains(w)) {
            warnings.add(w);
            DirectorIo.log("WARN [" + scene.clip + "] " + w);
        }
    }

    // ================================================================== focus projection

    private void recordFocus(int frame) {
        for (int s = 0; s < scene.stopFrames.length; s++) {
            if (scene.stopFrames[s] != frame) continue;
            for (JsonObject f : scene.focus) {
                if (!f.has("stop") || f.get("stop").getAsInt() != s) continue;
                Vec3 world;
                double radius;
                if (f.has("entity")) {
                    String ref = f.get("entity").getAsString();
                    Vec3 p = refs().position(ref, captureP);
                    if (p == null) continue;
                    double h = refs().height(ref);
                    world = p.add(Scene.vec(f.get("offset"), new Vec3(0, h * 0.55, 0)));
                    radius = f.has("radius") ? f.get("radius").getAsDouble() : Math.max(0.5, h * 0.6);
                } else {
                    world = scene.abs(Scene.vec(f.get("pos"), Vec3.ZERO));
                    radius = f.has("radius") ? f.get("radius").getAsDouble() : 0.8;
                }
                JsonObject o = project(world, radius, capturePose);
                o.addProperty("stop", s);
                o.addProperty("frame", frame);
                focusOut.add(o);
            }
        }
    }

    private static JsonObject project(Vec3 world, double radius, CameraPath.Pose pose) {
        Quaternionf q = new Quaternionf().rotationYXZ((float) Math.PI - pose.yaw() * Mth.DEG_TO_RAD,
                -pose.pitch() * Mth.DEG_TO_RAD, -pose.roll() * Mth.DEG_TO_RAD);
        Vector3f rel = new Vector3f((float) (world.x - pose.x()), (float) (world.y - pose.y()), (float) (world.z - pose.z()));
        q.conjugate().transform(rel);
        double tanHalf = Math.tan(Math.toRadians(pose.fov()) / 2.0);
        double aspect = 16.0 / 9.0;
        double depth = -rel.z;
        JsonObject o = new JsonObject();
        if (depth <= 0.05) {
            o.addProperty("visible", false);
            return o;
        }
        double nx = rel.x / depth / (tanHalf * aspect);
        double ny = rel.y / depth / tanHalf;
        o.addProperty("u", round(0.5 + nx / 2.0, 4));
        o.addProperty("v", round(0.5 - ny / 2.0, 4));
        o.addProperty("r", round(radius / depth / tanHalf / 2.0, 4));
        o.addProperty("visible", Math.abs(nx) <= 1.0 && Math.abs(ny) <= 1.0);
        return o;
    }

    // ================================================================== entity references

    private CameraPath.Refs refs;

    CameraPath.Refs refs() {
        if (refs == null) {
            refs = new CameraPath.Refs() {
                @Override
                public Vec3 position(String ref, float partial) {
                    Entity e = resolve(ref);
                    return e == null ? null : e.getPosition(partial);
                }

                @Override
                public double height(String ref) {
                    Entity e = resolve(ref);
                    return e == null ? 1.0 : e.getBbHeight();
                }

                @Override
                public float bodyYaw(String ref, float partial) {
                    Entity e = resolve(ref);
                    if (e instanceof LivingEntity le) return Mth.rotLerp(partial, le.yBodyRotO, le.yBodyRot);
                    return e == null ? 0F : e.getViewYRot(partial);
                }
            };
        }
        return refs;
    }

    private Entity resolve(String ref) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || ref == null) return null;
        if (ref.equals("actor")) return mc.player;
        if (ref.startsWith("id:")) return mc.level.getEntity(Integer.parseInt(ref.substring(3)));
        if (ref.startsWith("nearest:")) {
            ResourceLocation type = ResourceLocation.tryParse(ref.substring(8));
            Entity best = null;
            double bestD = Double.MAX_VALUE;
            Vec3 c = mc.player.position();
            for (Entity e : mc.level.getEntities((Entity) null, new AABB(c, c).inflate(64), x -> x != mc.player)) {
                ResourceLocation key = net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(e.getType());
                if (!key.equals(type)) continue;
                double d = e.distanceToSqr(c);
                if (d < bestD) {
                    bestD = d;
                    best = e;
                }
            }
            return best;
        }
        if (ref.startsWith("tag:")) {
            String tag = ref.substring(4);
            Integer cached = tagIds.get(tag);
            if (cached != null) {
                Entity e = mc.level.getEntity(cached);
                if (e != null && e.isAlive()) return e;
                tagIds.remove(tag);
            }
            Long missUntil = tagMissUntil.get(tag);
            if (missUntil != null && System.currentTimeMillis() < missUntil) return null;
            try {
                Integer found = ServerBridge.submit(server -> {
                    ServerLevel level = ServerBridge.level(server, scene.dimension);
                    Entity best = null;
                    double bestD = Double.MAX_VALUE;
                    for (Entity e : level.getEntities((Entity) null, new AABB(scene.anchor, scene.anchor).inflate(96),
                            x -> x.getTags().contains(tag))) {
                        double d = e.distanceToSqr(scene.anchor);
                        if (d < bestD) {
                            bestD = d;
                            best = e;
                        }
                    }
                    return best == null ? null : best.getId();
                }).get(250, TimeUnit.MILLISECONDS);
                if (found != null) {
                    tagIds.put(tag, found);
                    return mc.level.getEntity(found);
                }
            } catch (Exception ignored) {
            }
            tagMissUntil.put(tag, System.currentTimeMillis() + 500);
            return null;
        }
        return null;
    }

    // ================================================================== status

    @Override
    public JsonObject status() {
        JsonObject s = new JsonObject();
        s.addProperty("clip", scene.clip);
        s.addProperty("phase", phase.name());
        s.addProperty("frame", nextFrame);
        s.addProperty("frames", scene.frames);
        s.addProperty("tickRate", tickRate);
        s.addProperty("settle", settle);
        s.addProperty("frameMs", round(ftEmaMs, 1));
        s.addProperty("late", lateFrames);
        s.addProperty("written", sink == null ? 0 : sink.written.get());
        if (error != null) s.addProperty("error", error);
        return s;
    }

    private static double round(double v, int digits) {
        double f = Math.pow(10, digits);
        return Math.round(v * f) / f;
    }
}
