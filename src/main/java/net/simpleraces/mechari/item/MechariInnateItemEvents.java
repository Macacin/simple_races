package net.simpleraces.mechari.item;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.item.ItemTossEvent;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.minecraft.world.entity.item.ItemEntity;
import net.neoforged.neoforge.event.entity.living.LivingDropsEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.simpleraces.SimpleracesMod;

/** Lifecycle guards for the physical, non-droppable Mechari mechanism. */
@EventBusSubscriber(modid = SimpleracesMod.MODID)
public final class MechariInnateItemEvents {
    private MechariInnateItemEvents() {
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            MechariInnateItemService.reconcile(player);
        }
    }

    /** Runs before PlayerList saves player.dat during logout. */
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) {
            return;
        }
        if (MechariInnateItemService.isBoundTo(player.containerMenu.getCarried(), player)) {
            player.containerMenu.setCarried(net.minecraft.world.item.ItemStack.EMPTY);
        }
        MechariInnateItemService.recoverFromMenu(player, player.containerMenu);
        MechariInnateItemService.reconcile(player);
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onRespawn(PlayerEvent.PlayerRespawnEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            MechariInnateItemService.reconcile(player);
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onDimensionChange(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            MechariInnateItemService.reconcile(player);
        }
    }

    @SubscribeEvent
    public static void onDeathDrops(LivingDropsEvent event) {
        if (event.getEntity() instanceof ServerPlayer) {
            event.getDrops().removeIf(drop -> MechariInnateItemService.isMechanism(drop.getItem()));
        }
    }

    @SubscribeEvent
    public static void onToss(ItemTossEvent event) {
        if (!MechariInnateItemService.isMechanism(event.getEntity().getItem())) {
            return;
        }
        event.setCanceled(true);
        if (event.getPlayer() instanceof ServerPlayer player) {
            boolean ownedMechanism = MechariInnateItemService.isBoundTo(event.getEntity().getItem(), player);
            // A click outside a menu fires ItemTossEvent before vanilla clears
            // the carried stack. Clear it first so reconcile does not mistake
            // the soon-to-disappear cursor copy for the canonical mechanism.
            if (MechariInnateItemService.isBoundTo(player.containerMenu.getCarried(), player)) {
                player.containerMenu.setCarried(net.minecraft.world.item.ItemStack.EMPTY);
            }
            MechariInnateItemService.reconcile(player);
            if (ownedMechanism && MechariInnateItemService.hasBoundMechanism(player)) {
                player.displayClientMessage(Component.translatable(
                        "message.simpleraces.mechari.item_refuses_drop").withStyle(ChatFormatting.GOLD), true);
            }
        }
    }

    @SubscribeEvent
    public static void onItemEntityJoin(EntityJoinLevelEvent event) {
        if (event.getEntity() instanceof ItemEntity itemEntity
                && MechariInnateItemService.isMechanism(itemEntity.getItem())) {
            if (!event.getLevel().isClientSide()) {
                itemEntity.discard();
            }
            event.setCanceled(true);
        }
    }
}
