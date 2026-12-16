package net.simpleraces.director;

import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Free cinematic camera. While active, the world is rendered from a detached, never-spawned {@link ArmorStand} (so
 * the actor is drawn in third person) and the camera entity is switched back to the player for every client tick so
 * input, movement, picking and packets behave exactly like normal play. The camera entity is a LivingEntity because
 * shaders (Iris nightVision uniform) and the fog read Night Vision from the camera entity: the actor's effect is
 * mirrored onto it.
 */
final class DirectorCamera {
    static boolean active;
    static boolean hud;
    static CameraPath.Pose pose;
    private static ArmorStand marker;
    private static Level markerLevel;

    private static CameraType savedCameraType;
    private static boolean savedHideGui;
    private static int savedFramerate;
    private static boolean savedVsync;
    private static boolean savedToggleSprint;
    private static boolean savedToggleCrouch;
    private static boolean savedAutosaveIndicator;
    private static int savedGuiScale = -1;

    private static final Set<ResourceLocation> HUD_LAYERS = new HashSet<>(List.of(
            VanillaGuiLayers.HOTBAR, VanillaGuiLayers.PLAYER_HEALTH, VanillaGuiLayers.ARMOR_LEVEL,
            VanillaGuiLayers.FOOD_LEVEL, VanillaGuiLayers.AIR_LEVEL, VanillaGuiLayers.VEHICLE_HEALTH,
            VanillaGuiLayers.EXPERIENCE_BAR, VanillaGuiLayers.EXPERIENCE_LEVEL, VanillaGuiLayers.EFFECTS));
    private static final Set<ResourceLocation> EXTRA_LAYERS = new HashSet<>();

    private DirectorCamera() {}

    static void begin(boolean showHud, List<String> extraLayers, int guiScale) {
        Minecraft mc = Minecraft.getInstance();
        if (!active) {
            savedCameraType = mc.options.getCameraType();
            savedHideGui = mc.options.hideGui;
            savedFramerate = mc.options.framerateLimit().get();
            savedVsync = mc.options.enableVsync().get();
            savedToggleSprint = mc.options.toggleSprint().get();
            savedToggleCrouch = mc.options.toggleCrouch().get();
            savedAutosaveIndicator = mc.options.showAutosaveIndicator().get();
        }
        active = true;
        hud = showHud;
        EXTRA_LAYERS.clear();
        for (String s : extraLayers) {
            ResourceLocation rl = ResourceLocation.tryParse(s);
            if (rl != null) EXTRA_LAYERS.add(rl);
        }
        mc.options.setCameraType(CameraType.FIRST_PERSON);
        mc.options.hideGui = !showHud;
        mc.options.toggleSprint().set(false);
        mc.options.toggleCrouch().set(false);
        mc.options.showAutosaveIndicator().set(false);
        mc.options.pauseOnLostFocus = false;
        if (mc.options.enableVsync().get()) {
            mc.options.enableVsync().set(false);
            mc.getWindow().updateVsync(false);
        }
        mc.options.framerateLimit().set(260);
        mc.getWindow().setFramerateLimit(260);
        if (showHud) {
            // Mod overlays (FPS counters, "Dynamic FPS disabled") are not GUI layers and would end up in the shot.
            Hacks.hideModOverlays(true);
            if (guiScale > 0 && mc.options.guiScale().get() != guiScale) {
                if (savedGuiScale < 0) savedGuiScale = mc.options.guiScale().get();
                mc.options.guiScale().set(guiScale);
                mc.resizeDisplay();
            }
        }
    }

    static void end() {
        if (!active) return;
        active = false;
        Minecraft mc = Minecraft.getInstance();
        mc.cameraEntity = mc.player;
        mc.options.setCameraType(savedCameraType == null ? CameraType.FIRST_PERSON : savedCameraType);
        mc.options.hideGui = savedHideGui;
        mc.options.toggleSprint().set(savedToggleSprint);
        mc.options.toggleCrouch().set(savedToggleCrouch);
        mc.options.showAutosaveIndicator().set(savedAutosaveIndicator);
        mc.options.enableVsync().set(savedVsync);
        mc.getWindow().updateVsync(savedVsync);
        mc.options.framerateLimit().set(savedFramerate);
        mc.getWindow().setFramerateLimit(savedFramerate);
        Hacks.hideModOverlays(false);
        if (savedGuiScale >= 0) {
            mc.options.guiScale().set(savedGuiScale);
            savedGuiScale = -1;
            mc.resizeDisplay();
        }
        marker = null;
        markerLevel = null;
    }

    static ArmorStand marker() {
        Minecraft mc = Minecraft.getInstance();
        if (marker == null || markerLevel != mc.level) {
            marker = new ArmorStand(EntityType.ARMOR_STAND, mc.level);
            marker.setInvisible(true);
            marker.setNoGravity(true);
            markerLevel = mc.level;
        }
        return marker;
    }

    /** Copies the actor's Night Vision onto the camera entity (read by Iris uniforms and FogRenderer). */
    private static void mirrorNightVision(ArmorStand cam, net.minecraft.world.entity.player.Player player) {
        MobEffectInstance nv = player.getEffect(MobEffects.NIGHT_VISION);
        if (nv == null) {
            if (cam.hasEffect(MobEffects.NIGHT_VISION)) cam.removeEffectNoUpdate(MobEffects.NIGHT_VISION);
            return;
        }
        MobEffectInstance mine = cam.getEffect(MobEffects.NIGHT_VISION);
        if (mine == null || mine.getDuration() != nv.getDuration() || mine.getAmplifier() != nv.getAmplifier()) {
            cam.forceAddEffect(new MobEffectInstance(nv), null);
        }
    }

    /** Positions the marker so the next render uses {@link #pose}. Render thread, before GameRenderer.render. */
    static void applyForRender() {
        Minecraft mc = Minecraft.getInstance();
        if (!active || pose == null || mc.level == null || mc.player == null) return;
        ArmorStand m = marker();
        mirrorNightVision(m, mc.player);
        m.setPos(pose.x(), pose.y(), pose.z());
        m.xo = m.xOld = pose.x();
        m.yo = m.yOld = pose.y();
        m.zo = m.zOld = pose.z();
        m.setYRot(pose.yaw());
        m.setXRot(pose.pitch());
        m.yRotO = pose.yaw();
        m.xRotO = pose.pitch();
        mc.cameraEntity = m;
        Hacks.zeroCameraEyeHeight(mc.gameRenderer.getMainCamera());
        mc.getToasts().clear();
        if (mc.options.getCameraType() != CameraType.FIRST_PERSON) {
            mc.options.setCameraType(CameraType.FIRST_PERSON);
        }
        mc.options.hideGui = !hud;
    }

    static void onTickStart() {
        Minecraft mc = Minecraft.getInstance();
        if (active && mc.player != null) mc.cameraEntity = mc.player;
    }

    static void onTickEnd() {
        Minecraft mc = Minecraft.getInstance();
        if (active && marker != null && markerLevel == mc.level) mc.cameraEntity = marker;
    }

    static boolean isMarker(Object entity) {
        return active && entity != null && entity == marker;
    }

    static boolean hudLayerAllowed(ResourceLocation id) {
        return HUD_LAYERS.contains(id) || EXTRA_LAYERS.contains(id) || "simpleraces".equals(id.getNamespace());
    }
}
