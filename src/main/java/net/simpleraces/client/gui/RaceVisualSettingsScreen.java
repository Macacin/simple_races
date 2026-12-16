package net.simpleraces.client.gui;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.simpleraces.client.settings.ClientVisualSettings;

public class RaceVisualSettingsScreen extends Screen {
    private static final ResourceLocation ATLAS = ResourceLocation.parse("simpleraces:textures/screens/ui/visual_settings.png");
    private final Screen lastScreen;

    public RaceVisualSettingsScreen(Screen lastScreen) {
        super(Component.translatable("options.simpleraces.visual_settings"));
        this.lastScreen = lastScreen;
    }

    @Override
    protected void init() {
        int cx = width / 2;
        int top = (height - 116) / 2;
        addRenderableWidget(new StoneButton(cx - 146, top + 44, 292, effectsLabel(), button -> {
            ClientVisualSettings.setAmbientRaceEffectsEnabled(!ClientVisualSettings.isAmbientRaceEffectsEnabled());
            button.setMessage(effectsLabel());
        }, true));
        addRenderableWidget(new StoneButton(cx - 100, top + 76, 200, CommonComponents.GUI_DONE, button -> onClose(), false));
    }

    private static Component effectsLabel() {
        return Component.translatable("options.simpleraces.ambient_race_effects").append(": ")
                .append(Component.translatable(ClientVisualSettings.isAmbientRaceEffectsEnabled() ? "options.on" : "options.off"));
    }

    @Override
    public void renderBackground(GuiGraphics gui, int mouseX, int mouseY, float partialTick) {
        renderTransparentBackground(gui);
        int top = (height - 116) / 2;
        gui.blit(ATLAS, width / 2 - 160, top, 0, 0, 320, 116, 320, 256);
        RaceUi.skyline(gui, width / 2, top + 24, true);
        RaceLettering.heading(gui, font, title, width / 2, top + 7, 274);
    }

    @Override
    public void onClose() {
        minecraft.setScreen(lastScreen);
    }

    static final class StoneButton extends Button {
        private final boolean toggle;

        StoneButton(int x, int y, int width, Component text, OnPress action, boolean toggle) {
            super(x, y, width, 20, text, action, DEFAULT_NARRATION);
            this.toggle = toggle;
        }

        @Override
        protected void renderWidget(GuiGraphics gui, int mouseX, int mouseY, float partialTick) {
            boolean enabled = toggle && ClientVisualSettings.isAmbientRaceEffectsEnabled();
            int v = toggle ? (enabled ? 162 : 118) : 208;
            if (isHoveredOrFocused()) v += 22;
            int sourceWidth = toggle ? 292 : 200;
            int half = getWidth() / 2;
            gui.blit(ATLAS, getX(), getY(), 0, v, half, 20, 320, 256);
            gui.blit(ATLAS, getX() + half, getY(), sourceWidth - half, v, half, 20, 320, 256);
            int color = isHoveredOrFocused() ? 0xFFFFD582 : enabled ? 0xFFA0FFF1 : 0xFFE4DFF6;
            renderScrollingString(gui, Minecraft.getInstance().font, 15, color);
        }
    }
}
