package net.simpleraces.client.tooltip;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.simpleraces.client.gui.RaceUi;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent;
import net.minecraft.network.chat.Component;
import net.simpleraces.mechari.MechariModule;
import net.simpleraces.mechari.item.FirstMechanismTooltip;
import net.simpleraces.mechari.item.MechariInnateItemService;

import java.util.ArrayList;
import java.util.List;

/** Pixel-built brass instrument card shown inside the First Mechanism tooltip. */
public final class FirstMechanismClientTooltip implements ClientTooltipComponent {
    public static final int CARD_WIDTH = 218;
    private static final int EXPANDED_CARD_HEIGHT = 23;

    private static final int FRAME_SHADOW = 0xFF11111D;
    private static final int FRAME_BRASS = 0xFFD09A45;
    private static final int FRAME_HIGHLIGHT = 0xFFFFD47A;
    private static final int PANEL_RAISED = 0xFF37334C;
    private static final int PANEL_RECESS = 0xFF191727;
    private static final int TEXT = 0xFFF4E8CB;
    private static final int TEXT_DIM = 0xFFC1B8D8;
    private static final int READY = 0xFF77ECD6;
    private static final int COOLDOWN = 0xFFE06C5C;
    private static final int MOUSE = 0xFFE5A957;
    private static final int SWIFT = 0xFF69C6DD;

    private final FirstMechanismTooltip data;
    private final List<MechariModule> installedModules;

    public FirstMechanismClientTooltip(FirstMechanismTooltip data) {
        this.data = data;
        this.installedModules = new ArrayList<>();
        for (MechariModule module : MechariModule.values()) {
            if (module.installed(data.moduleMask())) {
                installedModules.add(module);
            }
        }
    }

    @Override
    public int getHeight() {
        if (detailsExpanded()) {
            return EXPANDED_CARD_HEIGHT;
        }
        int moduleRows = Math.max(1, (installedModules.size() + 1) / 2);
        return 64 + moduleRows * 13;
    }

    @Override
    public int getWidth(Font font) {
        return CARD_WIDTH;
    }

    @Override
    public void renderImage(Font font, int x, int y, GuiGraphics graphics) {
        int height = getHeight();
        drawFrame(graphics, x, y, height);

        int stateColor = stateColor(data.visualState());
        drawStatusHeader(font, graphics, x, y, stateColor);
        if (detailsExpanded()) {
            return;
        }
        drawChargeMeter(font, graphics, x, y, stateColor);
        drawModuleBay(font, graphics, x, y);
    }

    private static boolean detailsExpanded() {
        return Screen.hasShiftDown() || Screen.hasAltDown();
    }

    private void drawStatusHeader(Font font, GuiGraphics graphics, int x, int y, int stateColor) {
        graphics.fill(x + 7, y + 7, x + 12, y + 12, FRAME_SHADOW);
        graphics.fill(x + 8, y + 8, x + 11, y + 11, stateColor);

        Component state = Component.translatable(stateTranslationKey(data.visualState()));
        graphics.drawString(font, state, x + 16, y + 6, stateColor, false);

        Component tier = Component.translatable(
                "tooltip.simpleraces.first_mechanism.card.tier", romanTier(data.tier()));
        int tierWidth = font.width(tier);
        int tierX = x + CARD_WIDTH - tierWidth - 8;
        graphics.fill(tierX - 4, y + 4, x + CARD_WIDTH - 5, y + 16, PANEL_RECESS);
        graphics.fill(tierX - 3, y + 5, x + CARD_WIDTH - 6, y + 15, 0xFF4C3B51);
        graphics.drawString(font, tier, tierX, y + 6,
                data.tier() >= 4 ? 0xFFE8A9FF : FRAME_HIGHLIGHT, false);

        graphics.fill(x + 6, y + 19, x + CARD_WIDTH - 6, y + 20, FRAME_SHADOW);
        graphics.fill(x + 7, y + 19, x + 88, y + 20, FRAME_BRASS);
    }

    private void drawChargeMeter(Font font, GuiGraphics graphics, int x, int y, int stateColor) {
        int remaining = data.cooldownSeconds();
        Component label;
        float charge;
        if (remaining > 0) {
            label = Component.translatable(
                    "tooltip.simpleraces.first_mechanism.card.recharging", remaining);
            charge = 1.0F - Math.min(1.0F,
                    remaining / (float) Math.max(1, data.cooldownTotalSeconds()));
        } else if (data.visualState() == MechariInnateItemService.VisualState.READY) {
            label = Component.translatable("tooltip.simpleraces.first_mechanism.card.charged");
            charge = 1.0F;
        } else {
            label = Component.translatable("tooltip.simpleraces.first_mechanism.card.link_active");
            charge = 1.0F;
        }

        graphics.drawString(font, label, x + 7, y + 24,
                remaining > 0 ? TEXT_DIM : stateColor, false);

        int meterX = x + 7;
        int meterY = y + 35;
        int meterWidth = CARD_WIDTH - 14;
        graphics.fill(meterX, meterY, meterX + meterWidth, meterY + 7, FRAME_SHADOW);
        graphics.fill(meterX + 1, meterY + 1, meterX + meterWidth - 1, meterY + 6, PANEL_RECESS);

        int segments = 16;
        int lit = Math.round(charge * segments);
        for (int segment = 0; segment < segments; segment++) {
            int start = meterX + 2 + segment * 12;
            int color = segment < lit ? stateColor : 0xFF403B56;
            graphics.fill(start, meterY + 2, start + 10, meterY + 5, color);
            if (segment < lit) {
                graphics.fill(start, meterY + 2, start + 10, meterY + 3, lighten(stateColor));
            }
        }
    }

    private void drawModuleBay(Font font, GuiGraphics graphics, int x, int y) {
        Component heading = Component.translatable(
                "tooltip.simpleraces.first_mechanism.card.modules",
                installedModules.size(), MechariModule.values().length);
        graphics.drawString(font, heading, x + 7, y + 47, FRAME_HIGHLIGHT, false);

        int chipY = y + 59;
        if (installedModules.isEmpty()) {
            graphics.fill(x + 7, chipY, x + CARD_WIDTH - 7, chipY + 10, PANEL_RECESS);
            graphics.drawString(font,
                    Component.translatable("tooltip.simpleraces.first_mechanism.card.no_modules"),
                    x + 12, chipY + 1, TEXT_DIM, false);
            return;
        }

        int chipWidth = 99;
        for (int index = 0; index < installedModules.size(); index++) {
            MechariModule module = installedModules.get(index);
            int column = index & 1;
            int row = index / 2;
            int chipX = x + 7 + column * 105;
            int currentY = chipY + row * 13;
            int accent = moduleColor(module);

            graphics.fill(chipX, currentY, chipX + chipWidth, currentY + 10, FRAME_SHADOW);
            graphics.fill(chipX + 1, currentY + 1, chipX + chipWidth - 1, currentY + 9, PANEL_RAISED);
            graphics.fill(chipX + 3, currentY + 3, chipX + 6, currentY + 7, accent);

            Component name = Component.translatable(
                    "tooltip.simpleraces.first_mechanism.card.module." + module.upgradeId());
            graphics.drawString(font, name, chipX + 10, currentY + 1, TEXT, false);
        }
    }

    private static void drawFrame(GuiGraphics graphics, int x, int y, int height) {
        // The expanded and compact cards share the same seven-pixel bottom rim.
        RaceUi.machine(graphics, x, y, 232, 122, CARD_WIDTH, height - 7);
        RaceUi.machine(graphics, x, y + height - 7, 232, 219, CARD_WIDTH, 7);
    }

    private static String stateTranslationKey(MechariInnateItemService.VisualState state) {
        return "tooltip.simpleraces.first_mechanism.card.state." + switch (state) {
            case READY -> "ready";
            case COOLDOWN -> "cooldown";
            case MOUSE_DEPLOYED -> "mouse_deployed";
            case SWIFT_DEPLOYED -> "swift_deployed";
        };
    }

    private static int stateColor(MechariInnateItemService.VisualState state) {
        return switch (state) {
            case READY -> READY;
            case COOLDOWN -> COOLDOWN;
            case MOUSE_DEPLOYED -> MOUSE;
            case SWIFT_DEPLOYED -> SWIFT;
        };
    }

    private static int moduleColor(MechariModule module) {
        if (module.requiredTier() <= 1) {
            return MOUSE;
        }
        if (module.requiredTier() <= 2) {
            return SWIFT;
        }
        return module.requiredTier() >= 4 ? 0xFFE8A9FF : FRAME_HIGHLIGHT;
    }

    private static int lighten(int color) {
        int red = Math.min(255, ((color >> 16) & 0xFF) + 35);
        int green = Math.min(255, ((color >> 8) & 0xFF) + 35);
        int blue = Math.min(255, (color & 0xFF) + 35);
        return 0xFF000000 | red << 16 | green << 8 | blue;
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
