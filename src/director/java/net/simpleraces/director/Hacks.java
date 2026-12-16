package net.simpleraces.director;

import net.minecraft.Util;
import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.MouseHandler;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.OptionalLong;

/**
 * Reflection into vanilla/Iris internals the director needs. NeoForge 1.21.1 runs with Mojang names in
 * production, so the plain field names are valid at runtime. Everything degrades gracefully.
 */
final class Hacks {
    private static Field timerResidual;
    private static Field timerDeltaTicks;
    private static Field camEyeHeight;
    private static Field camEyeHeightOld;
    private static Method mouseOnPress;
    private static Field keyClickCount;
    private static Field mouseGrabbed;
    private static boolean init;

    private static boolean irisTried;
    private static Object irisTimer;
    private static Field irisCounter;
    private static Field irisLastStart;

    private Hacks() {}

    static void init() {
        if (init) return;
        init = true;
        try {
            timerResidual = field(DeltaTracker.Timer.class, "deltaTickResidual");
            timerDeltaTicks = field(DeltaTracker.Timer.class, "deltaTicks");
        } catch (Exception e) {
            DirectorIo.log("WARN no DeltaTracker.Timer access: " + e);
        }
        try {
            camEyeHeight = field(Camera.class, "eyeHeight");
            camEyeHeightOld = field(Camera.class, "eyeHeightOld");
        } catch (Exception e) {
            DirectorIo.log("WARN no Camera eye height access: " + e);
        }
        try {
            mouseOnPress = MouseHandler.class.getDeclaredMethod("onPress", long.class, int.class, int.class, int.class);
            mouseOnPress.setAccessible(true);
        } catch (Exception e) {
            DirectorIo.log("WARN no MouseHandler.onPress access: " + e);
        }
        try {
            keyClickCount = field(KeyMapping.class, "clickCount");
        } catch (Exception e) {
            DirectorIo.log("WARN no KeyMapping.clickCount access: " + e);
        }
        try {
            mouseGrabbed = field(MouseHandler.class, "mouseGrabbed");
        } catch (Exception e) {
            DirectorIo.log("WARN no MouseHandler.mouseGrabbed access: " + e);
        }
        try {
            mouseX = field(MouseHandler.class, "xpos");
            mouseY = field(MouseHandler.class, "ypos");
        } catch (Exception e) {
            DirectorIo.log("WARN no MouseHandler position access: " + e);
        }
    }

    private static Field mouseX;
    private static Field mouseY;

    /** Puts the game's cursor at a GUI-scaled point for UI checks; the OS cursor does not move. */
    static void mouseMoveGui(double guiX, double guiY) {
        Minecraft mc = Minecraft.getInstance();
        var w = mc.getWindow();
        try {
            mouseX.setDouble(mc.mouseHandler, guiX * w.getScreenWidth() / (double) w.getGuiScaledWidth());
            mouseY.setDouble(mc.mouseHandler, guiY * w.getScreenHeight() / (double) w.getGuiScaledHeight());
        } catch (Exception e) {
            DirectorIo.log("WARN mouse move failed: " + e);
        }
    }

    /**
     * Vanilla only keeps mining while the mouse is grabbed, which never happens while the window is unfocused.
     * The director drives input itself, so it marks the mouse as grabbed without touching the OS cursor.
     */
    static void forceMouseGrabbed() {
        Minecraft mc = Minecraft.getInstance();
        try {
            if (!mc.mouseHandler.isMouseGrabbed()) mouseGrabbed.setBoolean(mc.mouseHandler, true);
        } catch (Exception ignored) {
        }
    }

    /** Dynamic FPS throttles unfocused windows down to 1 FPS; switch it off for the filming session. */
    static void disableDynamicFps() {
        try {
            Class<?> c = Class.forName("dynamic_fps.impl.DynamicFPSMod");
            boolean disabled = (boolean) c.getMethod("disabledByUser").invoke(null);
            if (!disabled) {
                c.getMethod("toggleDisabled").invoke(null);
                DirectorIo.log("Dynamic FPS disabled for filming");
            }
        } catch (ClassNotFoundException ignored) {
        } catch (Throwable t) {
            DirectorIo.log("WARN could not disable Dynamic FPS: " + t);
        }
    }

    private static Object savedChlorideFps;
    private static boolean dynamicFpsReDisable;

    /**
     * Hides overlays that mods draw outside the GUI layer system while a HUD shot is filmed: Chloride's FPS counter
     * (ChlorideConfig.fpsDisplayMode) and Dynamic FPS's "disabled" notice (shown while it is switched off; the window is
     * focused during a take, so switching it back on does not throttle). {@code false} restores both.
     */
    @SuppressWarnings({"unchecked", "rawtypes"})
    static void hideModOverlays(boolean hide) {
        try {
            Field f = Class.forName("me.srrapero720.chloride.ChlorideConfig").getField("fpsDisplayMode");
            if (hide) {
                if (savedChlorideFps == null) savedChlorideFps = f.get(null);
                f.set(null, Enum.valueOf((Class) Class.forName("me.srrapero720.chloride.impl.Overlay$FPS"), "OFF"));
            } else if (savedChlorideFps != null) {
                f.set(null, savedChlorideFps);
                savedChlorideFps = null;
            }
        } catch (ClassNotFoundException ignored) {
        } catch (Throwable t) {
            DirectorIo.log("WARN Chloride FPS overlay: " + t);
        }
        try {
            Class<?> c = Class.forName("dynamic_fps.impl.DynamicFPSMod");
            boolean disabled = (boolean) c.getMethod("disabledByUser").invoke(null);
            if (hide && disabled) {
                c.getMethod("toggleDisabled").invoke(null);
                dynamicFpsReDisable = true;
            } else if (!hide && dynamicFpsReDisable) {
                if (!disabled) c.getMethod("toggleDisabled").invoke(null);
                dynamicFpsReDisable = false;
            }
        } catch (ClassNotFoundException ignored) {
        } catch (Throwable t) {
            DirectorIo.log("WARN Dynamic FPS notice: " + t);
        }
    }

    private static Field field(Class<?> c, String name) throws NoSuchFieldException {
        Field f = c.getDeclaredField(name);
        f.setAccessible(true);
        return f;
    }

    static DeltaTracker.Timer timer() {
        return (DeltaTracker.Timer) Minecraft.getInstance().getTimer();
    }

    static float residual() {
        try {
            return timerResidual.getFloat(timer());
        } catch (Exception e) {
            return timer().getGameTimeDeltaPartialTick(true);
        }
    }

    static void setResidual(float value) {
        try {
            timerResidual.setFloat(timer(), value);
        } catch (Exception ignored) {
        }
    }

    static float deltaTicks() {
        try {
            return timerDeltaTicks.getFloat(timer());
        } catch (Exception e) {
            return timer().getGameTimeDeltaTicks();
        }
    }

    static void setDeltaTicks(float value) {
        try {
            timerDeltaTicks.setFloat(timer(), value);
        } catch (Exception ignored) {
        }
    }

    static boolean canOverrideTime() {
        return timerResidual != null && timerDeltaTicks != null;
    }

    static void zeroCameraEyeHeight(Camera camera) {
        try {
            camEyeHeight.setFloat(camera, 0.0F);
            camEyeHeightOld.setFloat(camera, 0.0F);
        } catch (Exception ignored) {
        }
    }

    static void mousePress(int button, boolean down) {
        Minecraft mc = Minecraft.getInstance();
        try {
            mouseOnPress.invoke(mc.mouseHandler, mc.getWindow().getWindow(), button, down ? 1 : 0, 0);
        } catch (Exception e) {
            DirectorIo.log("WARN mouse press failed: " + e);
        }
    }

    static void addClick(KeyMapping mapping) {
        try {
            keyClickCount.setInt(mapping, keyClickCount.getInt(mapping) + 1);
        } catch (Exception ignored) {
        }
    }

    // ---- Iris frameTimeCounter (shader animations follow game time instead of wall time) ----

    private static void initIris() {
        if (irisTried) return;
        irisTried = true;
        try {
            Class<?> uniforms = Class.forName("net.irisshaders.iris.uniforms.SystemTimeUniforms");
            irisTimer = uniforms.getField("TIMER").get(null);
            irisCounter = field(irisTimer.getClass(), "frameTimeCounter");
            irisLastStart = field(irisTimer.getClass(), "lastStartTime");
            DirectorIo.log("Iris timer hooked");
        } catch (ClassNotFoundException e) {
            irisTimer = null;
        } catch (Exception e) {
            irisTimer = null;
            DirectorIo.log("WARN Iris timer not accessible: " + e);
        }
    }

    /**
     * Makes Iris' next {@code beginFrame} produce {@code frameTimeCounter == seconds} with a frame time of
     * {@code frameDelta} seconds (Iris adds the wall time since {@code lastStartTime} to the counter).
     */
    static void setIrisTime(double seconds, double frameDelta) {
        initIris();
        if (irisTimer == null) return;
        try {
            double delta = Math.max(0.0, frameDelta);
            double start = (seconds - delta) % 3600.0;
            if (start < 0) start += 3600.0;
            irisCounter.setFloat(irisTimer, (float) start);
            irisLastStart.set(irisTimer, OptionalLong.of(Util.getNanos() - (long) (delta * 1.0e9)));
        } catch (Exception ignored) {
        }
    }

    static boolean hasIris() {
        initIris();
        return irisTimer != null;
    }
}
