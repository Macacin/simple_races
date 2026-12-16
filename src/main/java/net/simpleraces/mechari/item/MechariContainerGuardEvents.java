package net.simpleraces.mechari.item;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.ItemStackedOnOtherEvent;
import net.neoforged.neoforge.event.entity.player.PlayerContainerEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.simpleraces.SimpleracesMod;
import net.simpleraces.network.SimpleracesModVariables;

/**
 * Keeps an owner-bound First Mechanism in the player's inventory when a menu
 * tries to move it into a vanilla or modded container.
 *
 * <p>The direct click hook prevents the common pickup interaction without any
 * client flicker. The menu scans are the fallback for quick-move, hotbar swap,
 * quick-craft and custom menu packets, which have no general cancellable
 * NeoForge transfer event.</p>
 */
@EventBusSubscriber(modid = SimpleracesMod.MODID)
public final class MechariContainerGuardEvents {
    private MechariContainerGuardEvents() {
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onItemStackedOnOther(ItemStackedOnOtherEvent event) {
        if (event.getSlot().container != event.getPlayer().getInventory()
                && MechariInnateItemService.isBoundTo(event.getCarriedItem(), event.getPlayer())) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onContainerOpen(PlayerContainerEvent.Open event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            recoverAndSync(player, event.getContainer());
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onContainerClose(PlayerContainerEvent.Close event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            // Logout was already reconciled before player.dat was saved. Do
            // not recreate cached race data or mutate inventory after save.
            if (player.hasDisconnected()) {
                return;
            }
            boolean recovered = MechariInnateItemService.recoverFromMenu(player, event.getContainer());
            // menu.removed() has already resolved the cursor at this point.
            // Reconcile even when no external slot changed, because vanilla may
            // have attempted to throw a carried mechanism while closing.
            MechariInnateItemService.reconcile(player);
            if (recovered) {
                syncMenus(player, event.getContainer());
            }
        }
    }

    /** Runs before hoppers and other block entities can pull from a menu. */
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onServerTick(ServerTickEvent.Pre event) {
        for (ServerPlayer player : event.getServer().getPlayerList().getPlayers()) {
            if (player.containerMenu != player.inventoryMenu
                    && SimpleracesModVariables.getPlayerVariables(player).mechari) {
                recoverAndSync(player, player.containerMenu);
            }
        }
    }

    private static void recoverAndSync(ServerPlayer player, AbstractContainerMenu menu) {
        if (!MechariInnateItemService.recoverFromMenu(player, menu)) {
            return;
        }

        MechariInnateItemService.reconcile(player);
        syncMenus(player, menu);
    }

    private static void syncMenus(ServerPlayer player, AbstractContainerMenu menu) {
        player.getInventory().setChanged();
        player.inventoryMenu.broadcastChanges();
        if (menu != player.inventoryMenu) {
            menu.broadcastChanges();
        }
    }
}
