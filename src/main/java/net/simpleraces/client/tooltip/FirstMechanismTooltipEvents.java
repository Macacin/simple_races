package net.simpleraces.client.tooltip;

import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.world.item.ItemStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderTooltipEvent;
import net.neoforged.neoforge.event.entity.player.ItemTooltipEvent;
import net.simpleraces.SimpleracesMod;
import net.simpleraces.mechari.MechariModule;
import net.simpleraces.mechari.item.MechariInnateItemService;

import java.util.List;
import java.util.Set;

/** Brass-tinted outer tooltip treatment applied only to the First Mechanism. */
@EventBusSubscriber(modid = SimpleracesMod.MODID, value = Dist.CLIENT)
public final class FirstMechanismTooltipEvents {
    private static final Set<String> COMPACT_BASE_KEYS = Set.of(
            "tooltip.simpleraces.first_mechanism.innate",
            "tooltip.simpleraces.first_mechanism.lore",
            "tooltip.simpleraces.first_mechanism.tier"
    );

    private FirstMechanismTooltipEvents() {
    }

    /**
     * Adds the interactive text half of the instrument tooltip. Key state is
     * deliberately read only in this physical-client subscriber; the item and
     * all authoritative Mechari state remain safe for dedicated servers.
     */
    @SubscribeEvent
    public static void itemTooltip(ItemTooltipEvent event) {
        ItemStack stack = event.getItemStack();
        if (!MechariInnateItemService.isMechanism(stack)) {
            return;
        }

        boolean shift = Screen.hasShiftDown();
        boolean alt = Screen.hasAltDown();
        boolean expanded = shift || alt;
        List<Component> tooltip = event.getToolTip();

        if (expanded) {
            tooltip.removeIf(component -> component.getContents() instanceof TranslatableContents contents
                    && COMPACT_BASE_KEYS.contains(contents.getKey()));
        }

        tooltip.add(Component.empty());
        if (shift && alt) {
            addUpgradePage(tooltip, MechariInnateItemService.getTier(stack));
        } else if (shift) {
            addControlPage(tooltip);
        } else if (alt) {
            addModulePage(tooltip, stack);
        }

        // Three stateless modifier pages avoid wheel listeners and remembered
        // GUI state. Their fixed line budgets keep the instrument card usable
        // at common 720p GUI scales.
        addNavigation(tooltip);

        if (!expanded) {
            tooltip.add(Component.empty());
            String bindingTooltip = MechariInnateItemService.isPreview(stack)
                    ? "tooltip.simpleraces.first_mechanism.preview"
                    : MechariInnateItemService.hasOwner(stack)
                            ? "tooltip.simpleraces.first_mechanism.soulbound"
                            : "tooltip.simpleraces.first_mechanism.unbound";
            tooltip.add(Component.translatable(bindingTooltip)
                    .withStyle(ChatFormatting.DARK_GRAY, ChatFormatting.ITALIC));
        }
    }

    private static void addControlPage(List<Component> tooltip) {
        tooltip.add(section("controls", ChatFormatting.AQUA));
        tooltip.add(control("primary.compact", "primary", ChatFormatting.AQUA));
        tooltip.add(control("alternate.compact", "alternate", ChatFormatting.BLUE));
        tooltip.add(detail("mechanic.mouse_compact"));
        tooltip.add(detail("mechanic.swift_compact"));
        tooltip.add(detail("mechanic.shared_compact"));
    }

    private static void addUpgradePage(List<Component> tooltip, int tier) {
        tooltip.add(section("tiers", ChatFormatting.YELLOW));
        for (int unlockTier = 0; unlockTier <= 4; unlockTier++) {
            boolean unlocked = tier >= unlockTier;
            ChatFormatting color = unlocked ? ChatFormatting.GREEN : ChatFormatting.DARK_GRAY;
            tooltip.add(Component.literal(unlocked ? "  [+] " : "  [-] ")
                    .append(Component.translatable(
                            "tooltip.simpleraces.first_mechanism.detail.tier." + unlockTier))
                    .withStyle(color));
        }

        tooltip.add(section("progression", ChatFormatting.LIGHT_PURPLE));
        tooltip.add(detail("progression.rules"));
        tooltip.add(detail("progression.station_compact"));
        tooltip.add(detail("progression.bound_compact"));
    }

    private static void addModulePage(List<Component> tooltip, ItemStack stack) {
        int tier = MechariInnateItemService.getTier(stack);
        int moduleMask = MechariInnateItemService.getModuleMask(stack);
        tooltip.add(Component.translatable(
                        "tooltip.simpleraces.first_mechanism.detail.section.modules",
                        MechariModule.count(moduleMask), MechariModule.values().length)
                .withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD));

        for (MechariModule module : MechariModule.values()) {
            boolean installed = module.installed(moduleMask);
            boolean available = tier >= module.requiredTier();
            String state = installed ? "installed" : available ? "available" : "locked";
            ChatFormatting color = installed
                    ? ChatFormatting.GREEN
                    : available ? ChatFormatting.YELLOW : ChatFormatting.DARK_GRAY;

            Component stateLabel = Component.translatable(
                    "tooltip.simpleraces.first_mechanism.detail.module.state.short." + state);
            Component moduleName = Component.translatable(
                    "tooltip.simpleraces.first_mechanism.card.module." + module.upgradeId());
            Component effect = Component.translatable(
                    "tooltip.simpleraces.first_mechanism.detail.module.compact." + module.upgradeId());
            tooltip.add(Component.literal("  ")
                    .append(Component.translatable(
                            "tooltip.simpleraces.first_mechanism.detail.module.compact_entry",
                            stateLabel, moduleName, romanTier(module.requiredTier()), effect))
                    .withStyle(color));
        }
    }

    private static void addNavigation(List<Component> tooltip) {
        Component shiftKey = Component.literal("[SHIFT]")
                .withStyle(ChatFormatting.AQUA, ChatFormatting.BOLD);
        Component altKey = Component.literal("[ALT]")
                .withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD);
        Component bothKeys = Component.literal("[SHIFT+ALT]")
                .withStyle(ChatFormatting.LIGHT_PURPLE, ChatFormatting.BOLD);
        tooltip.add(Component.translatable(
                        "tooltip.simpleraces.first_mechanism.detail.hint.pages",
                        shiftKey, altKey, bothKeys)
                .withStyle(ChatFormatting.GRAY));
    }

    private static Component section(String suffix, ChatFormatting color) {
        return Component.translatable(
                        "tooltip.simpleraces.first_mechanism.detail.section." + suffix)
                .withStyle(color, ChatFormatting.BOLD);
    }

    private static Component control(String suffix, String keySuffix, ChatFormatting keyColor) {
        Component keyCap = Component.literal("[")
                .append(Component.translatable(
                        "tooltip.simpleraces.first_mechanism.detail.key." + keySuffix))
                .append("]")
                .withStyle(keyColor, ChatFormatting.BOLD);
        return Component.translatable(
                        "tooltip.simpleraces.first_mechanism.detail.control." + suffix, keyCap)
                .withStyle(ChatFormatting.GRAY);
    }

    private static Component detail(String suffix) {
        return Component.literal("  • ")
                .append(Component.translatable(
                        "tooltip.simpleraces.first_mechanism.detail." + suffix))
                .withStyle(ChatFormatting.GRAY);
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

    @SubscribeEvent
    public static void gatherComponents(RenderTooltipEvent.GatherComponents event) {
        if (MechariInnateItemService.isMechanism(event.getItemStack())) {
            int availableWidth = Math.max(FirstMechanismClientTooltip.CARD_WIDTH,
                    Minecraft.getInstance().getWindow().getGuiScaledWidth() - 24);
            int width = Screen.hasShiftDown() || Screen.hasAltDown()
                    ? Math.min(300, availableWidth)
                    : FirstMechanismClientTooltip.CARD_WIDTH;
            event.setMaxWidth(width);
        }
    }

    @SubscribeEvent
    public static void color(RenderTooltipEvent.Color event) {
        if (!MechariInnateItemService.isMechanism(event.getItemStack())) {
            return;
        }
        event.setBackgroundStart(0xF01F1D30);
        event.setBackgroundEnd(0xF0100F1B);
        event.setBorderStart(0xFF94849E);
        event.setBorderEnd(0xFF4C445F);
    }
}
