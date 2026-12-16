package net.simpleraces.mechari.item;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.inventory.tooltip.TooltipComponent;
import net.minecraft.world.level.Level;
import net.simpleraces.mechari.MechariAbilityController;
import net.simpleraces.network.SimpleracesModVariables;

import java.util.List;
import java.util.Optional;

/** The physical, owner-bound interface for every Mechari construct command. */
public final class FirstMechanismItem extends Item {
    public FirstMechanismItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (level.isClientSide()) {
            return InteractionResultHolder.success(stack);
        }
        if (!(player instanceof ServerPlayer serverPlayer)) {
            return InteractionResultHolder.pass(stack);
        }

        SimpleracesModVariables.PlayerVariables vars = SimpleracesModVariables.getPlayerVariables(serverPlayer);
        if (!vars.selected || !vars.mechari) {
            serverPlayer.displayClientMessage(Component.translatable(
                    "message.simpleraces.mechari.item_wrong_race").withStyle(ChatFormatting.RED), true);
            return InteractionResultHolder.fail(stack);
        }
        if (!MechariInnateItemService.isBoundTo(stack, serverPlayer)) {
            serverPlayer.displayClientMessage(Component.translatable(
                    "message.simpleraces.mechari.item_foreign").withStyle(ChatFormatting.RED), true);
            return InteractionResultHolder.fail(stack);
        }

        MechariAbilityController.handle(serverPlayer, stack, serverPlayer.isShiftKeyDown());
        return InteractionResultHolder.success(stack);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        int tier = MechariInnateItemService.getTier(stack);
        tooltip.add(Component.translatable("tooltip.simpleraces.first_mechanism.innate")
                .withStyle(ChatFormatting.GOLD));
        tooltip.add(Component.translatable("tooltip.simpleraces.first_mechanism.lore")
                .withStyle(ChatFormatting.DARK_AQUA, ChatFormatting.ITALIC));
        tooltip.add(Component.translatable(
                        "tooltip.simpleraces.first_mechanism.tier",
                        romanTier(tier),
                        Component.translatable("tooltip.simpleraces.first_mechanism.tier_name." + tier))
                .withStyle(tier >= 4 ? ChatFormatting.LIGHT_PURPLE : ChatFormatting.YELLOW));
        // Key-sensitive details and the binding footer are appended by the
        // client-only tooltip event. Keeping client key APIs out of this item
        // class makes dedicated-server class loading safe.
    }

    @Override
    public Optional<TooltipComponent> getTooltipImage(ItemStack stack) {
        return Optional.of(new FirstMechanismTooltip(
                MechariInnateItemService.getTier(stack),
                MechariInnateItemService.getModuleMask(stack),
                MechariInnateItemService.getVisualState(stack),
                MechariInnateItemService.getCooldownSeconds(stack),
                MechariInnateItemService.getCooldownTotalSeconds(stack),
                MechariInnateItemService.isPreview(stack),
                MechariInnateItemService.hasOwner(stack)
        ));
    }

    @Override
    public boolean onDroppedByPlayer(ItemStack item, Player player) {
        // Returning false prevents the server-side removal, but the client has
        // already predicted the Q-drop. Since the server slot itself did not
        // change, no correction packet is emitted and the item appears to vanish.
        // Let the toss reach our event instead: it cancels the entity and restores
        // a fresh mirror from the authoritative player state, forcing a slot sync.
        return true;
    }

    @Override
    public boolean onEntityItemUpdate(ItemStack stack, ItemEntity entity) {
        if (!entity.level().isClientSide()) {
            entity.discard();
        }
        return true;
    }

    @Override
    public boolean canFitInsideContainerItems() {
        return false;
    }

    @Override
    public boolean canFitInsideContainerItems(ItemStack stack) {
        return false;
    }

    @Override
    public boolean isFoil(ItemStack stack) {
        return super.isFoil(stack) || MechariInnateItemService.getTier(stack) >= 4;
    }

    private static String romanTier(int tier) {
        return switch (tier) {
            case 1 -> "I";
            case 2 -> "II";
            case 3 -> "III";
            case 4 -> "IV";
            default -> "0";
        };
    }

}
