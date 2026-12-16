package net.simpleraces.mechari.station.client;

import net.minecraft.client.gui.GuiGraphics;
import net.simpleraces.client.gui.RaceCatalog;
import net.simpleraces.client.gui.RaceLettering;
import net.simpleraces.client.gui.RaceUi;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.simpleraces.mechari.item.MechariInnateItemService;
import net.simpleraces.mechari.station.MechariUpgradeStationMenu;

public final class MechariUpgradeStationScreen extends AbstractContainerScreen<MechariUpgradeStationMenu> {
    private static final int CORE_X = 204;
    private static final int CORE_Y = 3;

    private static final int[] BUTTON_X = {126, 150, 174, 198, 158};
    private static final int[] BUTTON_Y = {38, 25, 25, 38, 70};
    private static final int[] BUTTON_WIDTH = {22, 22, 22, 22, 40};
    private static final int[] BUTTON_HEIGHT = {22, 22, 22, 22, 30};

    public MechariUpgradeStationScreen(MechariUpgradeStationMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        imageWidth = 230;
        imageHeight = 220;
        inventoryLabelX = 34;
        inventoryLabelY = 123;
    }

    @Override
    protected void init() {
        super.init();
        for (int button = 0; button < MechariUpgradeStationMenu.PAW_SLOT_COUNT; button++) {
            addRenderableWidget(new PawButton(
                    leftPos + BUTTON_X[button],
                    topPos + BUTTON_Y[button],
                    BUTTON_WIDTH[button],
                    BUTTON_HEIGHT[button],
                    button
            ));
        }
    }

    private void pressPaw(int pawButton) {
        if (minecraft != null && minecraft.gameMode != null) {
            minecraft.gameMode.handleInventoryButtonClick(menu.containerId, pawButton);
        }
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        renderBackground(graphics, mouseX, mouseY, partialTick);
        super.render(graphics, mouseX, mouseY, partialTick);
        renderTooltip(graphics, mouseX, mouseY);
        if (isHoveringCore(mouseX, mouseY)) {
            ItemStack core = displayedCore();
            if (!core.isEmpty()) {
                graphics.renderTooltip(font, core, mouseX, mouseY);
            } else {
                graphics.renderTooltip(font,
                        Component.translatable("gui.simpleraces.mechari.missing_mechanism"), mouseX, mouseY);
            }
        }
    }

    @Override
    protected void renderBg(GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
        int left = leftPos;
        int top = topPos;
        RaceUi.machine(graphics, left, top, 0, 0, imageWidth, imageHeight);
        drawCoreCradle(graphics, left, top);
        if (inventoryLabelX + font.width(playerInventoryTitle) < 143) {
            graphics.fill(left + 144, top + 122, left + 179, top + 131, 0xFF201F31);
            RaceUi.miniature(graphics, RaceCatalog.get("mechari").iconIndex(),
                    left + 146, top + 122);
        }
        int progress = menu.calibrationProgress();
        for (int step = 0; step < 4; step++) {
            RaceUi.machine(graphics, left + 150 + step * 13, top + 54, step < progress ? 244 : 232, 104, 9, 9);
        }
    }

    @Override
    protected void renderLabels(GuiGraphics graphics, int mouseX, int mouseY) {
        RaceLettering.heading(graphics, font, title, 104, 6, 154);
        graphics.drawString(font, playerInventoryTitle, inventoryLabelX, inventoryLabelY, 0xFFCFC5EF, false);
        fittedLabel(graphics, Component.translatable("gui.simpleraces.mechari.ingredients"),
                63, 93, 98, 0xFFE4DFF6);
        fittedLabel(graphics, feedbackText(menu.feedback()), 115, 107, 188, feedbackColor(menu.feedback()));
    }

    private void fittedLabel(GuiGraphics graphics, Component text, int cx, int y, int available, int color) {
        float scale = Math.min(1.0F, available / (float) Math.max(1, font.width(text)));
        graphics.pose().pushPose();
        graphics.pose().translate(cx, y + (1.0F - scale) * 4, 0);
        graphics.pose().scale(scale, scale, 1.0F);
        graphics.drawCenteredString(font, text, 0, 0, color);
        graphics.pose().popPose();
    }

    private static Component feedbackText(int feedback) {
        return switch (feedback) {
            case MechariUpgradeStationMenu.FEEDBACK_CORRECT -> Component.translatable("gui.simpleraces.mechari.correct");
            case MechariUpgradeStationMenu.FEEDBACK_WRONG -> Component.translatable("gui.simpleraces.mechari.wrong");
            case MechariUpgradeStationMenu.FEEDBACK_SUCCESS -> Component.translatable("gui.simpleraces.mechari.success");
            case MechariUpgradeStationMenu.FEEDBACK_NO_RECIPE -> Component.translatable("gui.simpleraces.mechari.no_recipe");
            case MechariUpgradeStationMenu.FEEDBACK_REJECTED -> Component.translatable("gui.simpleraces.mechari.rejected");
            case MechariUpgradeStationMenu.FEEDBACK_MISSING_MECHANISM -> Component.translatable("gui.simpleraces.mechari.missing_mechanism");
            default -> Component.translatable("gui.simpleraces.mechari.press_sequence");
        };
    }

    private static int feedbackColor(int feedback) {
        return switch (feedback) {
            case MechariUpgradeStationMenu.FEEDBACK_CORRECT -> 0xFF9DE7B7;
            case MechariUpgradeStationMenu.FEEDBACK_SUCCESS -> 0xFFFFD478;
            case MechariUpgradeStationMenu.FEEDBACK_WRONG,
                    MechariUpgradeStationMenu.FEEDBACK_NO_RECIPE,
                    MechariUpgradeStationMenu.FEEDBACK_REJECTED,
                    MechariUpgradeStationMenu.FEEDBACK_MISSING_MECHANISM -> 0xFFFF8D91;
            default -> 0xFFD8C4D8;
        };
    }

    private void drawCoreCradle(GuiGraphics graphics, int left, int top) {
        int x = left + CORE_X;
        int y = top + CORE_Y;
        ItemStack core = displayedCore();
        RaceUi.machine(graphics, x, y, core.isEmpty() ? 232 : 260, 0, 26, 24);
        if (core.isEmpty()) {
            graphics.drawCenteredString(font, "?", x + 13, y + 8, 0xFFFF8D91);
            return;
        }
        graphics.renderItem(core, x + 5, y + 4);
        graphics.renderItemDecorations(font, core, x + 5, y + 4);
        graphics.drawString(font, Integer.toString(MechariInnateItemService.getTier(core)),
                x - 7, y + 9, 0xFFFFD478, false);
    }

    private ItemStack displayedCore() {
        if (minecraft == null || minecraft.player == null) {
            return ItemStack.EMPTY;
        }
        return MechariInnateItemService.findBound(minecraft.player);
    }

    private boolean isHoveringCore(int mouseX, int mouseY) {
        int x = leftPos + CORE_X;
        int y = topPos + CORE_Y;
        return mouseX >= x && mouseX < x + 26 && mouseY >= y && mouseY < y + 24;
    }

    private final class PawButton extends AbstractButton {
        private final int pawButton;

        private PawButton(int x, int y, int width, int height, int pawButton) {
            super(x, y, width, height, Component.translatable("gui.simpleraces.mechari.paw_button", pawButton + 1));
            this.pawButton = pawButton;
        }

        @Override
        public void onPress() {
            pressPaw(pawButton);
        }

        @Override
        protected void renderWidget(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
            boolean large = pawButton == 4;
            boolean hover = isHoveredOrFocused();
            int u = hover ? (large ? 452 : 274) : 232;
            int v = large ? (hover ? 124 : 50) : 26;
            RaceUi.machine(graphics, getX(), getY(), u, v, getWidth(), getHeight());
            graphics.drawCenteredString(
                    font,
                    Integer.toString(pawButton + 1),
                    getX() + getWidth() / 2,
                    getY() + (getHeight() - 8) / 2,
                    0xFFFFE4B5
            );
        }

        @Override
        public void updateWidgetNarration(NarrationElementOutput output) {
            defaultButtonNarrationText(output);
        }
    }
}
