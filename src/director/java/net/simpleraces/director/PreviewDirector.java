package net.simpleraces.director;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.GenericMessageScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.neoforge.client.event.RenderGuiEvent;
import net.neoforged.neoforge.client.event.RenderGuiLayerEvent;
import net.neoforged.neoforge.client.event.RenderHandEvent;
import net.neoforged.neoforge.client.event.RenderNameTagEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;
import net.neoforged.neoforge.common.util.TriState;
import net.simpleraces.SimpleracesMod;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;
import java.util.concurrent.CompletableFuture;

/**
 * Dev-only Preview Director: films the race ability preview clips. Compiled in only with {@code -PpreviewDirector}.
 * Controlled through files in {@code <gameDir>/sr_director} (see tools/previews/SCENE_FORMAT.md).
 */
@EventBusSubscriber(modid = SimpleracesMod.MODID, value = Dist.CLIENT)
public final class PreviewDirector {
    /** Client ticks completed since the game started. */
    static long ticks;

    interface Op {
        String name();

        /** Called once per render frame before the world is drawn; returns true when finished. */
        boolean frame();

        default void renderPost() {}

        default void tickPre() {}

        default void tickPost() {}

        default void abort(String why) {}

        default JsonObject status() {
            return new JsonObject();
        }

        /** Ops that report through {@link DirectorIo#result} themselves. */
        default boolean writesOwnResult() {
            return false;
        }

        default JsonObject result() {
            JsonObject o = new JsonObject();
            o.addProperty("ok", true);
            return o;
        }
    }

    private static final Deque<JsonObject> QUEUE = new ArrayDeque<>();
    private static Op current;
    private static String currentId;
    private static long lastPollMs;
    private static long lastStatusMs;
    private static boolean started;
    private static long frameCount;
    private static double fps;
    private static long fpsWindowStart;
    private static int fpsFrames;
    private static String lastError;

    private PreviewDirector() {}

    // ================================================================== events

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onTickPre(ClientTickEvent.Pre event) {
        DirectorCamera.onTickStart();
        if (current != null) {
            try {
                current.tickPre();
            } catch (Throwable t) {
                abortCurrent("tickPre: " + t);
            }
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onTickPost(ClientTickEvent.Post event) {
        ticks++;
        if (current != null) {
            try {
                current.tickPost();
            } catch (Throwable t) {
                abortCurrent("tickPost: " + t);
            }
        }
        DirectorCamera.onTickEnd();
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onRenderPre(RenderFrameEvent.Pre event) {
        if (!started) {
            started = true;
            Hacks.init();
            DirectorIo.log("Preview Director ready (" + DirectorIo.root() + "), iris=" + Hacks.hasIris());
            Minecraft.getInstance().options.pauseOnLostFocus = false;
            Hacks.disableDynamicFps();
            org.lwjgl.glfw.GLFW.glfwFocusWindow(Minecraft.getInstance().getWindow().getWindow());
        }
        frameCount++;
        long nowMs = System.currentTimeMillis();
        fpsFrames++;
        if (nowMs - fpsWindowStart >= 1000) {
            fps = fpsFrames * 1000.0 / Math.max(1, nowMs - fpsWindowStart);
            fpsFrames = 0;
            fpsWindowStart = nowMs;
        }
        if (nowMs - lastPollMs >= 200) {
            lastPollMs = nowMs;
            for (JsonObject op : DirectorIo.pollInbox()) {
                if (!handleImmediate(op)) QUEUE.add(op);
            }
        }
        if (current == null && !QUEUE.isEmpty()) {
            start(QUEUE.poll());
        }
        if (current != null) {
            boolean done;
            try {
                done = current.frame();
            } catch (Throwable t) {
                DirectorIo.LOG.error("[SR-Director] op failed", t);
                JsonObject r = new JsonObject();
                r.addProperty("ok", false);
                r.addProperty("error", t.toString());
                if (!current.writesOwnResult()) DirectorIo.result(currentId, r);
                lastError = t.toString();
                done = true;
                if (DirectorCamera.active) DirectorCamera.end();
            }
            if (done) {
                if (!current.writesOwnResult() && lastError == null) {
                    // result() was produced by the op
                }
                current = null;
                currentId = null;
            }
        }
        DirectorCamera.applyForRender();
        if (nowMs - lastStatusMs >= 500) {
            lastStatusMs = nowMs;
            writeStatus();
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onRenderPost(RenderFrameEvent.Post event) {
        if (current != null) {
            try {
                current.renderPost();
            } catch (Throwable t) {
                abortCurrent("renderPost: " + t);
            }
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onCameraAngles(ViewportEvent.ComputeCameraAngles event) {
        if (DirectorCamera.active && DirectorCamera.pose != null && DirectorCamera.isMarker(event.getCamera().getEntity())) {
            event.setYaw(DirectorCamera.pose.yaw());
            event.setPitch(DirectorCamera.pose.pitch());
            event.setRoll(DirectorCamera.pose.roll());
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onFov(ViewportEvent.ComputeFov event) {
        if (DirectorCamera.active && DirectorCamera.pose != null && event.usedConfiguredFov()
                && DirectorCamera.isMarker(event.getCamera().getEntity())) {
            event.setFOV(DirectorCamera.pose.fov());
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onHand(RenderHandEvent event) {
        if (DirectorCamera.active) event.setCanceled(true);
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onNameTag(RenderNameTagEvent event) {
        if (DirectorCamera.active) event.setCanRender(TriState.FALSE);
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onGuiPre(RenderGuiEvent.Pre event) {
        if (!DirectorCamera.active) return;
        if (!DirectorCamera.hud) {
            event.setCanceled(true);
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.player != null) mc.cameraEntity = mc.player;
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onGuiPost(RenderGuiEvent.Post event) {
        if (DirectorCamera.active && DirectorCamera.hud) DirectorCamera.onTickEnd();
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onGuiLayer(RenderGuiLayerEvent.Pre event) {
        if (DirectorCamera.active && DirectorCamera.hud && !DirectorCamera.hudLayerAllowed(event.getName())) {
            event.setCanceled(true);
        }
    }

    // ================================================================== ops

    private static void abortCurrent(String why) {
        lastError = why;
        DirectorIo.log("ABORT " + why);
        if (current != null) current.abort(why);
    }

    private static boolean handleImmediate(JsonObject op) {
        String id = op.get("id").getAsString();
        String type = Scene.str(op, "op", "");
        switch (type) {
            case "abort" -> {
                QUEUE.clear();
                if (current != null) current.abort("requested");
                JsonObject r = new JsonObject();
                r.addProperty("ok", true);
                r.addProperty("aborted", current == null ? "nothing" : current.name());
                DirectorIo.result(id, r);
                return true;
            }
            case "ping" -> {
                JsonObject r = statusJson();
                r.addProperty("ok", true);
                DirectorIo.result(id, r);
                return true;
            }
            case "screen" -> {
                DirectorIo.result(id, screenInfo());
                return true;
            }
            case "press" -> {
                DirectorIo.result(id, press(op));
                return true;
            }
            case "mouse" -> {
                DirectorIo.result(id, mouse(op));
                return true;
            }
            default -> {
                return false;
            }
        }
    }

    private static void start(JsonObject op) {
        String id = op.get("id").getAsString();
        String type = Scene.str(op, "op", "");
        DirectorIo.log("op " + id + " " + type);
        lastError = null;
        try {
            Op o = switch (type) {
                case "run" -> new Take(id, loadScene(op), op);
                case "shot" -> new Shot(id, op);
                case "cmd" -> serverOp(id, "cmd", server -> {
                    List<String> out = ServerBridge.command(server, ServerBridge.actor(server), op.get("cmd").getAsString());
                    JsonObject r = new JsonObject();
                    JsonArray lines = new JsonArray();
                    out.forEach(lines::add);
                    r.add("output", lines);
                    return r;
                });
                case "tp" -> serverOp(id, "tp", server -> {
                    ServerPlayer p = ServerBridge.actor(server);
                    Vec3 pos = Scene.vec(op.get("pos"), p.position());
                    float yaw = op.has("yaw") ? op.get("yaw").getAsFloat() : p.getYRot();
                    float pitch = op.has("pitch") ? op.get("pitch").getAsFloat() : p.getXRot();
                    p.teleportTo(ServerBridge.level(server, Scene.str(op, "dimension", null)), pos.x, pos.y, pos.z, yaw, pitch);
                    return new JsonObject();
                });
                case "heightmap" -> serverOp(id, "heightmap", server -> ServerBridge.heightmap(server,
                        Scene.str(op, "dimension", null), op.get("x").getAsInt(), op.get("z").getAsInt(),
                        op.has("r") ? op.get("r").getAsInt() : 16, op.has("step") ? op.get("step").getAsInt() : 1));
                case "scout" -> serverOp(id, "scout", server -> Scout.run(server, op));
                case "blocks" -> serverOp(id, "blocks", server -> ServerBridge.blocks(server,
                        Scene.str(op, "dimension", null), BlockPos.containing(Scene.vec(op.get("from"), Vec3.ZERO)),
                        BlockPos.containing(Scene.vec(op.get("to"), Vec3.ZERO)),
                        op.has("limit") ? op.get("limit").getAsInt() : 4000));
                case "openWorld" -> new OpenWorld(id, Scene.str(op, "name", "New World"));
                case "leaveWorld" -> new LeaveWorld(id, false);
                case "quit" -> new LeaveWorld(id, true);
                case "iris" -> new Instant(id, "iris", () -> iris(op));
                case "window" -> new Instant(id, "window", () -> window(op));
                case "options" -> new Instant(id, "options", () -> options(op));
                case "key" -> new KeyTap(id, op);
                case "wait" -> new Wait(id, op.has("frames") ? op.get("frames").getAsInt() : 60);
                default -> throw new IllegalArgumentException("unknown op '" + type + "'");
            };
            current = o;
            currentId = id;
        } catch (Throwable t) {
            JsonObject r = new JsonObject();
            r.addProperty("ok", false);
            r.addProperty("error", t.toString());
            DirectorIo.result(id, r);
            lastError = t.toString();
        }
    }

    private static Scene loadScene(JsonObject op) throws Exception {
        JsonElement s = op.get("scene");
        if (s == null) throw new IllegalArgumentException("run needs 'scene'");
        if (s.isJsonObject()) return new Scene(s.getAsJsonObject());
        Path file = DirectorIo.dir("scenes").resolve(s.getAsString().endsWith(".json") ? s.getAsString() : s.getAsString() + ".json");
        JsonObject json = JsonParser.parseString(Files.readString(file, StandardCharsets.UTF_8)).getAsJsonObject();
        if (op.has("anchor")) json.add("anchor", op.get("anchor"));
        return new Scene(json);
    }

    // ---- simple op implementations ----

    private static Op serverOp(String id, String name, java.util.function.Function<net.minecraft.server.MinecraftServer, JsonObject> fn) {
        CompletableFuture<JsonObject> f = ServerBridge.submit(fn);
        return new Op() {
            @Override
            public String name() {
                return name;
            }

            @Override
            public boolean frame() {
                if (!f.isDone()) return false;
                JsonObject r;
                try {
                    r = f.get();
                    r.addProperty("ok", true);
                } catch (Exception e) {
                    r = new JsonObject();
                    r.addProperty("ok", false);
                    r.addProperty("error", String.valueOf(e.getCause() != null ? e.getCause() : e));
                }
                DirectorIo.result(id, r);
                return true;
            }

            @Override
            public boolean writesOwnResult() {
                return true;
            }
        };
    }

    private record Instant(String id, String name, java.util.function.Supplier<JsonObject> fn) implements Op {
        @Override
        public boolean frame() {
            JsonObject r;
            try {
                r = fn.get();
                if (!r.has("ok")) r.addProperty("ok", true);
            } catch (Throwable t) {
                r = new JsonObject();
                r.addProperty("ok", false);
                r.addProperty("error", t.toString());
            }
            DirectorIo.result(id, r);
            return true;
        }

        @Override
        public boolean writesOwnResult() {
            return true;
        }
    }

    private static final class Wait implements Op {
        private final String id;
        private int left;

        Wait(String id, int frames) {
            this.id = id;
            this.left = frames;
        }

        @Override
        public String name() {
            return "wait";
        }

        @Override
        public boolean frame() {
            if (--left > 0) return false;
            JsonObject r = new JsonObject();
            r.addProperty("ok", true);
            DirectorIo.result(id, r);
            return true;
        }

        @Override
        public boolean writesOwnResult() {
            return true;
        }
    }

    private static final class OpenWorld implements Op {
        private final String id;
        private final String world;
        private long startMs;
        private boolean requested;
        private boolean failed;
        private int inWorldFrames;
        private long receivingSince;
        private long lastContinue;
        private String aborted;

        OpenWorld(String id, String world) {
            this.id = id;
            this.world = world;
        }

        @Override
        public String name() {
            return "openWorld " + world;
        }

        @Override
        public void abort(String why) {
            aborted = why;
        }

        @Override
        public boolean frame() {
            Minecraft mc = Minecraft.getInstance();
            if (startMs == 0) startMs = System.currentTimeMillis();
            // A screen the world opens on join (race selection, death screen) keeps mc.screen set, so the in-world
            // check below never passes: without this the op blocks the queue until its 5-minute timeout.
            if (aborted != null) return done(false, "aborted: " + aborted);
            if (!requested) {
                if (mc.level != null) {
                    return done(true, "already in a world");
                }
                if (mc.getOverlay() != null) return false; // still loading resources
                requested = true;
                mc.createWorldOpenFlows().openWorld(world, () -> failed = true);
                return false;
            }
            if (failed) return done(false, "world could not be opened (see screen op)");
            // The "loading-screens" mod keeps ReceivingLevelScreen open in singleplayer until its Continue key
            // (Space by default) is pressed; press it for the director.
            if (mc.level != null && mc.player != null
                    && mc.screen instanceof net.minecraft.client.gui.screens.ReceivingLevelScreen) {
                long now = System.currentTimeMillis();
                if (receivingSince == 0) receivingSince = now;
                if (now - receivingSince > 4000 && now - lastContinue > 2500) {
                    lastContinue = now;
                    long window = mc.getWindow().getWindow();
                    int key = org.lwjgl.glfw.GLFW.GLFW_KEY_SPACE;
                    int scan = org.lwjgl.glfw.GLFW.glfwGetKeyScancode(key);
                    mc.keyboardHandler.keyPress(window, key, scan, org.lwjgl.glfw.GLFW.GLFW_PRESS, 0);
                    mc.keyboardHandler.keyPress(window, key, scan, org.lwjgl.glfw.GLFW.GLFW_RELEASE, 0);
                    DirectorIo.log("pressed Continue on the loading screen");
                }
            }
            if (mc.level != null && mc.player != null && mc.screen == null) {
                if (++inWorldFrames > 40) return done(true, null);
            }
            if (System.currentTimeMillis() - startMs > 300_000) return done(false, "timeout");
            return false;
        }

        private boolean done(boolean ok, String msg) {
            JsonObject r = new JsonObject();
            r.addProperty("ok", ok);
            if (msg != null) r.addProperty(ok ? "note" : "error", msg);
            DirectorIo.result(id, r);
            return true;
        }

        @Override
        public boolean writesOwnResult() {
            return true;
        }

        @Override
        public JsonObject status() {
            JsonObject s = new JsonObject();
            s.addProperty("world", world);
            return s;
        }
    }

    private static final class LeaveWorld implements Op {
        private final String id;
        private final boolean quit;
        private int frames;

        LeaveWorld(String id, boolean quit) {
            this.id = id;
            this.quit = quit;
        }

        @Override
        public String name() {
            return quit ? "quit" : "leaveWorld";
        }

        @Override
        public boolean frame() {
            Minecraft mc = Minecraft.getInstance();
            frames++;
            if (frames == 1) {
                if (DirectorCamera.active) DirectorCamera.end();
                if (mc.level != null) {
                    boolean local = mc.isLocalServer();
                    mc.level.disconnect();
                    if (local) mc.disconnect(new GenericMessageScreen(Component.translatable("menu.savingLevel")));
                    else mc.disconnect();
                    mc.setScreen(new TitleScreen());
                }
                return false;
            }
            if (mc.level != null && frames < 600) return false;
            JsonObject r = new JsonObject();
            r.addProperty("ok", mc.level == null);
            DirectorIo.result(id, r);
            if (quit) mc.stop();
            return true;
        }

        @Override
        public boolean writesOwnResult() {
            return true;
        }
    }

    /** Renders one still from an arbitrary camera pose (location scouting / framing checks). */
    private static final class Shot implements Op {
        private final String id;
        private final JsonObject op;
        private final String name;
        private final int outWidth;
        private int frames;
        private long startMs;
        private FrameSink sink;
        private boolean captured;

        Shot(String id, JsonObject op) {
            this.id = id;
            this.op = op;
            this.name = Scene.str(op, "name", id);
            this.outWidth = op.has("outWidth") ? op.get("outWidth").getAsInt() : 1280;
        }

        @Override
        public String name() {
            return "shot " + name;
        }

        @Override
        public boolean frame() {
            Minecraft mc = Minecraft.getInstance();
            if (mc.level == null || mc.player == null) throw new IllegalStateException("not in a world");
            frames++;
            if (frames == 1) {
                startMs = System.currentTimeMillis();
                DirectorCamera.begin(op.has("hud") && op.get("hud").getAsBoolean(), List.of(), op.has("guiScale") ? op.get("guiScale").getAsInt() : 0);
                Vec3 pos = Scene.vec(op.get("pos"), mc.player.getEyePosition());
                float yaw = op.has("yaw") ? op.get("yaw").getAsFloat() : mc.player.getYRot();
                float pitch = op.has("pitch") ? op.get("pitch").getAsFloat() : mc.player.getXRot();
                if (op.has("lookAt")) {
                    float[] yp = CameraPath.lookAngles(pos, Scene.vec(op.get("lookAt"), pos), yaw, pitch);
                    yaw = yp[0];
                    pitch = yp[1];
                }
                float roll = op.has("roll") ? op.get("roll").getAsFloat() : 0F;
                float fov = op.has("fov") ? op.get("fov").getAsFloat() : 60F;
                DirectorCamera.pose = new CameraPath.Pose(pos.x, pos.y, pos.z, yaw, pitch, roll, fov);
                try {
                    sink = new FrameSink(DirectorIo.dir("shots"), outWidth, 0.92F);
                } catch (Exception e) {
                    throw new IllegalStateException(e);
                }
            }
            long waited = System.currentTimeMillis() - startMs;
            int minFrames = op.has("waitFrames") ? op.get("waitFrames").getAsInt() : 30;
            boolean ready = mc.levelRenderer.hasRenderedAllSections() && frames > minFrames && waited > 800;
            if (captured) {
                sink.close();
                DirectorCamera.end();
                JsonObject r = new JsonObject();
                r.addProperty("ok", sink.error.get() == null);
                r.addProperty("file", "shots/" + name + ".jpg");
                if (sink.error.get() != null) r.addProperty("error", sink.error.get());
                DirectorIo.result(id, r);
                return true;
            }
            if (!ready && waited < 15_000) return false;
            captureNext = true;
            return false;
        }

        private boolean captureNext;

        @Override
        public void renderPost() {
            if (captureNext && !captured) {
                sink.capture(name);
                captured = true;
            }
        }

        @Override
        public void abort(String why) {
            if (DirectorCamera.active) DirectorCamera.end();
        }

        @Override
        public boolean writesOwnResult() {
            return true;
        }
    }

    /** Presses a physical key for a few frames, e.g. {"key":"key.keyboard.f1","frames":2}. */
    private static final class KeyTap implements Op {
        private final String id;
        private final com.mojang.blaze3d.platform.InputConstants.Key key;
        private int frames;
        private final int hold;

        KeyTap(String id, JsonObject op) {
            this.id = id;
            this.key = com.mojang.blaze3d.platform.InputConstants.getKey(op.get("key").getAsString());
            this.hold = op.has("frames") ? op.get("frames").getAsInt() : 2;
        }

        @Override
        public String name() {
            return "key " + key.getName();
        }

        @Override
        public boolean frame() {
            Minecraft mc = Minecraft.getInstance();
            long window = mc.getWindow().getWindow();
            frames++;
            if (frames == 1) send(window, org.lwjgl.glfw.GLFW.GLFW_PRESS);
            if (frames <= hold) return false;
            send(window, org.lwjgl.glfw.GLFW.GLFW_RELEASE);
            JsonObject r = new JsonObject();
            r.addProperty("ok", true);
            DirectorIo.result(id, r);
            return true;
        }

        private void send(long window, int action) {
            Minecraft mc = Minecraft.getInstance();
            switch (key.getType()) {
                case KEYSYM -> mc.keyboardHandler.keyPress(window, key.getValue(),
                        org.lwjgl.glfw.GLFW.glfwGetKeyScancode(key.getValue()), action, 0);
                case SCANCODE -> mc.keyboardHandler.keyPress(window, -1, key.getValue(), action, 0);
                case MOUSE -> Hacks.mousePress(key.getValue(), action == org.lwjgl.glfw.GLFW.GLFW_PRESS);
            }
        }

        @Override
        public boolean writesOwnResult() {
            return true;
        }
    }

    private static JsonObject window(JsonObject op) {
        Minecraft mc = Minecraft.getInstance();
        var w = mc.getWindow();
        if (op.has("fullscreen")) {
            boolean want = op.get("fullscreen").getAsBoolean();
            if (w.isFullscreen() != want) w.toggleFullScreen();
            mc.options.fullscreen().set(w.isFullscreen());
        }
        if (op.has("width") && op.has("height") && !w.isFullscreen()) {
            org.lwjgl.glfw.GLFW.glfwSetWindowSize(w.getWindow(), op.get("width").getAsInt(), op.get("height").getAsInt());
        }
        if (op.has("focus") && op.get("focus").getAsBoolean()) {
            org.lwjgl.glfw.GLFW.glfwFocusWindow(w.getWindow());
        }
        JsonObject r = new JsonObject();
        r.addProperty("ok", true);
        r.addProperty("fullscreen", w.isFullscreen());
        r.addProperty("size", w.getWidth() + "x" + w.getHeight());
        r.addProperty("monitor", w.getScreenWidth() + "x" + w.getScreenHeight());
        return r;
    }

    private static JsonObject options(JsonObject op) {
        Minecraft mc = Minecraft.getInstance();
        var o = mc.options;
        if (op.has("renderDistance")) o.renderDistance().set(op.get("renderDistance").getAsInt());
        if (op.has("simulationDistance")) o.simulationDistance().set(op.get("simulationDistance").getAsInt());
        if (op.has("gamma")) o.gamma().set(op.get("gamma").getAsDouble());
        if (op.has("fov")) o.fov().set(op.get("fov").getAsInt());
        if (op.has("entityDistanceScaling")) o.entityDistanceScaling().set(op.get("entityDistanceScaling").getAsDouble());
        if (op.has("guiScale")) {
            o.guiScale().set(op.get("guiScale").getAsInt());
            mc.resizeDisplay();
        }
        if (op.has("particles")) {
            o.particles().set(net.minecraft.client.ParticleStatus.valueOf(op.get("particles").getAsString().toUpperCase(java.util.Locale.ROOT)));
        }
        if (op.has("save") && op.get("save").getAsBoolean()) o.save();
        JsonObject r = new JsonObject();
        r.addProperty("ok", true);
        r.addProperty("renderDistance", o.renderDistance().get());
        r.addProperty("simulationDistance", o.simulationDistance().get());
        r.addProperty("guiScale", o.guiScale().get());
        return r;
    }

    // ---- immediate helpers ----

    private static JsonObject screenInfo() {
        Minecraft mc = Minecraft.getInstance();
        JsonObject r = new JsonObject();
        r.addProperty("ok", true);
        r.addProperty("screen", mc.screen == null ? "none" : mc.screen.getClass().getName());
        r.addProperty("title", mc.screen == null ? "" : mc.screen.getTitle().getString());
        r.addProperty("gui", mc.getWindow().getGuiScaledWidth() + "x" + mc.getWindow().getGuiScaledHeight());
        JsonArray widgets = new JsonArray();
        if (mc.screen != null) {
            int i = 0;
            for (GuiEventListener l : mc.screen.children()) {
                if (l instanceof AbstractWidget w) {
                    JsonObject o = new JsonObject();
                    o.addProperty("i", i);
                    o.addProperty("type", w.getClass().getSimpleName());
                    o.addProperty("text", w.getMessage().getString());
                    o.addProperty("active", w.active);
                    widgets.add(o);
                }
                i++;
            }
        }
        r.add("widgets", widgets);
        return r;
    }

    /** UI checks: {"op":"mouse","x":..,"y":..} moves the game's cursor to a GUI-scaled point, "click":0 also clicks. */
    private static JsonObject mouse(JsonObject op) {
        Minecraft mc = Minecraft.getInstance();
        double x = op.get("x").getAsDouble();
        double y = op.get("y").getAsDouble();
        Hacks.mouseMoveGui(x, y);
        if (mc.screen != null) mc.screen.mouseMoved(x, y);
        if (op.has("click")) {
            int button = op.get("click").getAsInt();
            Hacks.mousePress(button, true);
            Hacks.mousePress(button, false);
        }
        JsonObject r = new JsonObject();
        r.addProperty("ok", true);
        r.addProperty("gui", mc.getWindow().getGuiScaledWidth() + "x" + mc.getWindow().getGuiScaledHeight());
        r.addProperty("screen", mc.screen == null ? "none" : mc.screen.getClass().getSimpleName());
        return r;
    }

    private static JsonObject press(JsonObject op) {
        Minecraft mc = Minecraft.getInstance();
        JsonObject r = new JsonObject();
        if (mc.screen == null) {
            r.addProperty("ok", false);
            r.addProperty("error", "no screen");
            return r;
        }
        int i = 0;
        for (GuiEventListener l : mc.screen.children()) {
            if (l instanceof AbstractWidget w) {
                boolean match = op.has("i") ? op.get("i").getAsInt() == i
                        : op.has("text") && w.getMessage().getString().equalsIgnoreCase(op.get("text").getAsString());
                if (match) {
                    boolean clicked = w.mouseClicked(w.getX() + w.getWidth() / 2.0, w.getY() + w.getHeight() / 2.0, 0);
                    r.addProperty("ok", clicked);
                    r.addProperty("pressed", w.getMessage().getString());
                    return r;
                }
            }
            i++;
        }
        r.addProperty("ok", false);
        r.addProperty("error", "widget not found");
        return r;
    }

    private static JsonObject iris(JsonObject op) {
        JsonObject r = new JsonObject();
        try {
            Class<?> iris = Class.forName("net.irisshaders.iris.Iris");
            Object config = iris.getMethod("getIrisConfig").invoke(null);
            if (op.has("pack")) {
                config.getClass().getMethod("setShaderPackName", String.class).invoke(config, op.get("pack").getAsString());
            }
            if (op.has("enabled")) {
                config.getClass().getMethod("setShadersEnabled", boolean.class).invoke(config, op.get("enabled").getAsBoolean());
            }
            config.getClass().getMethod("save").invoke(config);
            iris.getMethod("reload").invoke(null);
            r.addProperty("ok", true);
            r.addProperty("pack", String.valueOf(iris.getMethod("getCurrentPackName").invoke(null)));
        } catch (Throwable t) {
            r.addProperty("ok", false);
            r.addProperty("error", t.toString());
        }
        return r;
    }

    // ---- status ----

    private static JsonObject statusJson() {
        Minecraft mc = Minecraft.getInstance();
        JsonObject s = new JsonObject();
        s.addProperty("time", System.currentTimeMillis());
        s.addProperty("fps", Math.round(fps * 10) / 10.0);
        s.addProperty("frames", frameCount);
        s.addProperty("ticks", ticks);
        s.addProperty("op", current == null ? "idle" : current.name());
        s.addProperty("opId", currentId == null ? "" : currentId);
        s.addProperty("queued", QUEUE.size());
        s.addProperty("inWorld", mc.level != null && mc.player != null);
        s.addProperty("screen", mc.screen == null ? "none" : mc.screen.getClass().getSimpleName());
        s.addProperty("window", mc.getWindow().getWidth() + "x" + mc.getWindow().getHeight());
        s.addProperty("focused", mc.isWindowActive());
        if (mc.player != null) {
            s.addProperty("pos", String.format("%.2f %.2f %.2f", mc.player.getX(), mc.player.getY(), mc.player.getZ()));
            s.addProperty("rot", String.format("%.1f %.1f", mc.player.getYRot(), mc.player.getXRot()));
            s.addProperty("dimension", mc.level.dimension().location().toString());
            s.addProperty("tickRate", mc.level.tickRateManager().tickrate());
        }
        if (lastError != null) s.addProperty("lastError", lastError);
        if (current != null) s.add("detail", current.status());
        return s;
    }

    private static void writeStatus() {
        try {
            DirectorIo.status(statusJson());
        } catch (Throwable ignored) {
        }
    }
}
