package net.simpleraces.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.ComputeFovModifierEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.simpleraces.network.ModMessages;
import net.simpleraces.network.SimpleracesModVariables;
import net.simpleraces.network.StartGargoyleGlidePacket;

@EventBusSubscriber(modid = "simpleraces", value = Dist.CLIENT)
public class GargoyleClientFlightHandler {
    private static final float FOV_TRANSITION_SPEED = 0.18f;
    private static final float MIN_FOV_MODIFIER = 0.1f;
    private static final float MAX_FOV_MODIFIER = 1.5f;
    private static boolean jumpWasDown;
    private static int clientTicks;
    private static int lastJumpPressTick = -100;
    private static boolean glideActive;
    private static float currentFovScale = 1.0f;

    private GargoyleClientFlightHandler() {
    }

    @SubscribeEvent
    public static void onClientTick(ClientTickEvent.Post event) {
        clientTicks++;

        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        if (player == null || mc.options == null) {
            jumpWasDown = false;
            glideActive = false;
            currentFovScale = 1.0f;
            return;
        }

        boolean jumpDown = mc.options.keyJump.isDown();
        boolean justPressed = jumpDown && !jumpWasDown;
        jumpWasDown = jumpDown;

        SimpleracesModVariables.PlayerVariables vars = SimpleracesModVariables.getPlayerVariables(player);
        boolean hasCreativeFlight = player.getAbilities().instabuild || player.isSpectator();

        boolean canSpirewingGlide = vars.gargoyle
                && SyncVars.gargoyleStance == 3
                && !hasCreativeFlight
                && !player.isInWater()
                && !player.isPassenger();
        float targetFovScale = getTargetFovScale(vars.gargoyle, SyncVars.gargoyleStance);
        currentFovScale = approach(currentFovScale, targetFovScale, FOV_TRANSITION_SPEED);

        if (hasCreativeFlight) {
            glideActive = false;
        } else if (!canSpirewingGlide || player.onGround()) {
            glideActive = false;
            if (player.onGround() && player.isFallFlying()) {
                player.stopFallFlying();
            }
        } else if (glideActive) {
            player.startFallFlying();
        }

        if (!justPressed) {
            return;
        }

        if (!canSpirewingGlide || player.onGround() || player.isFallFlying()) {
            lastJumpPressTick = clientTicks;
            return;
        }

        if (clientTicks - lastJumpPressTick <= 7) {
            glideActive = true;
            player.startFallFlying();
            ModMessages.INSTANCE.sendToServer(new StartGargoyleGlidePacket());
        }

        lastJumpPressTick = clientTicks;
    }

    @SubscribeEvent
    public static void onComputeFovModifier(ComputeFovModifierEvent event) {
        if (event.getPlayer() != Minecraft.getInstance().player) {
            return;
        }

        float scale = Float.isFinite(currentFovScale) ? currentFovScale : 1.0f;
        if (Math.abs(scale - 1.0f) < 0.001f) {
            return;
        }

        float baseModifier = event.getNewFovModifier();
        if (!Float.isFinite(baseModifier)) {
            baseModifier = Float.isFinite(event.getFovModifier()) ? event.getFovModifier() : 1.0f;
        }

        float scaledModifier = baseModifier * scale;
        if (!Float.isFinite(scaledModifier)) {
            scaledModifier = 1.0f;
        }

        // Keep the final angle inside the same safe range used by GameRenderer. Scaling
        // the raw angle could push a high configured FOV past 180 degrees while sprinting.
        event.setNewFovModifier(Mth.clamp(scaledModifier, MIN_FOV_MODIFIER, MAX_FOV_MODIFIER));
    }

    private static float getTargetFovScale(boolean gargoyle, int stance) {
        if (!gargoyle) {
            return 1.0f;
        }
        return switch (stance) {
            case 1 -> 0.80f;
            case 3 -> 1.18f;
            default -> 1.0f;
        };
    }

    private static float approach(float current, float target, float speed) {
        if (!Float.isFinite(current)) {
            return target;
        }
        return current + (target - current) * speed;
    }
}





