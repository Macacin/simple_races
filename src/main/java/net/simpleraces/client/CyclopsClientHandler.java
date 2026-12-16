package net.simpleraces.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.Input;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.ItemStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.MovementInputUpdateEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.simpleraces.SimpleracesMod;
import net.simpleraces.compat.MaledictomCombatCompat;
import net.simpleraces.compat.NtglCompat;
import net.simpleraces.network.CyclopsAimPacket;
import net.simpleraces.network.ModMessages;
import net.simpleraces.network.SimpleracesModVariables;
import net.simpleraces.procedures.race.CyclopsRaceMechanics;

/**
 * Client-side controls for Cyclops:
 * 1. Hold-RMB aiming (with smooth FOV zoom) on charged crossbows, releasing RMB to shoot.
 * 2. Slow heavy marching while aiming huge bows (overriding maledictom_combat's full root)
 *    or heavy NTGL weapons.
 */
@EventBusSubscriber(modid = SimpleracesMod.MODID, value = Dist.CLIENT)
public final class CyclopsClientHandler {
    private static boolean aimingCrossbow = false;
    private static InteractionHand aimHand = InteractionHand.MAIN_HAND;
    private static float aimZoomProgress = 0.0F;
    private static int heartbeatTicks = 0;

    private CyclopsClientHandler() {}

    public static boolean isAimingCrossbow() {
        return aimingCrossbow;
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onRightClickItem(PlayerInteractEvent.RightClickItem event) {
        if (!event.getLevel().isClientSide()) return;
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        if (player == null || event.getEntity() != player) return;
        if (!SimpleracesModVariables.getPlayerVariables(player).cyclops) return;

        ItemStack stack = event.getItemStack();
        if (CyclopsRaceMechanics.isHoldToAimInstantWeapon(player, stack)) {
            event.setCanceled(true);
            event.setCancellationResult(InteractionResult.CONSUME);
            if (!aimingCrossbow) {
                aimingCrossbow = true;
                aimHand = event.getHand();
                heartbeatTicks = 0;
                ModMessages.INSTANCE.sendToServer(new CyclopsAimPacket(true, false, aimHand));
            }
        }
    }

    @SubscribeEvent
    public static void onClientTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        if (player == null || !SimpleracesModVariables.getPlayerVariables(player).cyclops) {
            if (aimingCrossbow) {
                aimingCrossbow = false;
            }
            aimZoomProgress = 0.0F;
            return;
        }

        if (aimingCrossbow) {
            ItemStack held = player.getItemInHand(aimHand);
            boolean stillValid = mc.screen == null
                    && CyclopsRaceMechanics.isHoldToAimInstantWeapon(player, held);
            boolean useHeld = mc.options.keyUse.isDown();

            if (!stillValid) {
                aimingCrossbow = false;
                ModMessages.INSTANCE.sendToServer(new CyclopsAimPacket(false, false, aimHand));
            } else if (!useHeld) {
                aimingCrossbow = false;
                ModMessages.INSTANCE.sendToServer(new CyclopsAimPacket(false, true, aimHand));
            } else {
                heartbeatTicks++;
                if (heartbeatTicks >= 8) {
                    heartbeatTicks = 0;
                    ModMessages.INSTANCE.sendToServer(new CyclopsAimPacket(true, false, aimHand));
                }
            }
        }

        // Smooth FOV zoom while aiming crossbow or holding locked One-Eyed Focus
        float targetZoom = aimingCrossbow ? 1.0F
                : (SyncVars.cyclopsFocused ? 0.55F : (SyncVars.cyclopsFocusTicks > 10 ? 0.25F : 0.0F));
        aimZoomProgress = Mth.lerp(0.22F, aimZoomProgress, targetZoom);
        if (aimZoomProgress < 0.005F) {
            aimZoomProgress = 0.0F;
        }
    }

    @SubscribeEvent
    public static void onComputeFov(ViewportEvent.ComputeFov event) {
        if (aimZoomProgress <= 0.005F) return;
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        if (player == null || !SimpleracesModVariables.getPlayerVariables(player).cyclops) return;
        // Smooth subtle sniper zoom (up to 18% tighter FOV)
        double mult = 1.0D - (0.18D * aimZoomProgress);
        event.setFOV(event.getFOV() * mult);
    }

    /**
     * Runs AFTER maledictom_combat's ClientInput.movement (normal priority) so Cyclops can
     * slowly march forward/sideways with Huge Bows instead of being pinned in place.
     */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onMovementInput(MovementInputUpdateEvent event) {
        if (!(event.getEntity() instanceof LocalPlayer player)) return;
        if (!SimpleracesModVariables.getPlayerVariables(player).cyclops) return;

        Input input = event.getInput();
        float rawForward = (input.up ? 1.0F : 0.0F) - (input.down ? 1.0F : 0.0F);
        float rawLeft = (input.left ? 1.0F : 0.0F) - (input.right ? 1.0F : 0.0F);
        if (rawForward == 0.0F && rawLeft == 0.0F) return;

        boolean hugeBowUse = player.isUsingItem() && MaledictomCombatCompat.isHugeBow(player.getUseItem());
        boolean heavyGunAim = NtglCompat.isAiming(player)
                && (NtglCompat.isNtglWeapon(player.getMainHandItem()) || NtglCompat.isNtglWeapon(player.getOffhandItem()));

        if (hugeBowUse) {
            // maledictom_combat zeroes impulses on huge bows -> restore steady 38% march speed
            if (Math.abs(input.forwardImpulse) < 0.36F) {
                input.forwardImpulse = rawForward * 0.38F;
            }
            if (Math.abs(input.leftImpulse) < 0.36F) {
                input.leftImpulse = rawLeft * 0.38F;
            }
        } else if (heavyGunAim) {
            // Ensure heavy guns never drop Cyclops below a 45% walk while ADS
            if (Math.abs(input.forwardImpulse) < 0.42F) {
                input.forwardImpulse = rawForward * 0.45F;
            }
            if (Math.abs(input.leftImpulse) < 0.42F) {
                input.leftImpulse = rawLeft * 0.45F;
            }
        } else if (aimingCrossbow) {
            // Steady aiming stride while holding a charged crossbow
            input.forwardImpulse = rawForward * 0.48F;
            input.leftImpulse = rawLeft * 0.48F;
        }
    }
}
