package net.simpleraces.client.gui;

import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;
import net.simpleraces.SimpleracesMod;
import net.simpleraces.world.inventory.StartMenu;

import net.minecraft.world.level.Level;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.network.chat.Component;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.GuiGraphics;

import java.util.HashMap;

import com.mojang.blaze3d.systems.RenderSystem;

@OnlyIn(Dist.CLIENT)
public class StartScreen extends AbstractContainerScreen<StartMenu> {
	private final static HashMap<String, Object> guistate = StartMenu.guistate;
	private final Level world;
	private final int x, y, z;
	private final Player entity;
	private boolean loggedFirstRender;

	public StartScreen(StartMenu container, Inventory inventory, Component text) {
		super(container, inventory, text);
		this.world = container.world;
		this.x = container.x;
		this.y = container.y;
		this.z = container.z;
		this.entity = container.entity;
		this.imageWidth = 0;
		this.imageHeight = 0;
		SimpleracesMod.LOGGER.info("[SR-RACE-LOAD] client StartScreen ctor player={}", entity.getName().getString());
	}

	private static final ResourceLocation texture = ResourceLocation.parse("simpleraces:textures/screens/start.png");

	@Override
	public void renderBackground(GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTicks) {
		this.renderTransparentBackground(guiGraphics);
	}

	@Override
	public void render(GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTicks) {
		if (!loggedFirstRender) {
			loggedFirstRender = true;
			SimpleracesMod.LOGGER.info("[SR-RACE-LOAD] client StartScreen first render");
		}
		super.render(guiGraphics, mouseX, mouseY, partialTicks);
		this.renderTooltip(guiGraphics, mouseX, mouseY);
	}

	@Override
	protected void renderBg(GuiGraphics guiGraphics, float partialTicks, int gx, int gy) {
		RenderSystem.setShaderColor(1, 1, 1, 1);
		RenderSystem.enableBlend();
		RenderSystem.defaultBlendFunc();
		guiGraphics.blit(texture, this.leftPos, this.topPos, 0, 0, this.imageWidth, this.imageHeight, this.imageWidth, this.imageHeight);

		guiGraphics.blit(ResourceLocation.parse("simpleraces:textures/screens/start_1.png"), this.leftPos + -89, this.topPos + -84, 0, 0, 256, 256, 256, 256);
		RaceUi.cardFrame(guiGraphics, this.leftPos - 89, this.topPos - 84);

		RenderSystem.disableBlend();
	}

	@Override
	public boolean keyPressed(int key, int b, int c) {
		if (key == 256) {
			this.minecraft.player.closeContainer();
			return true;
		}
		return super.keyPressed(key, b, c);
	}

	@Override
	protected void renderLabels(GuiGraphics guiGraphics, int mouseX, int mouseY) {
	}

	@Override
	public void init() {
		long start = System.nanoTime();
		super.init();
		SimpleracesMod.LOGGER.info("[SR-RACE-LOAD] client StartScreen init finished in {} ms", (System.nanoTime() - start) / 1_000_000.0);
	}
}




