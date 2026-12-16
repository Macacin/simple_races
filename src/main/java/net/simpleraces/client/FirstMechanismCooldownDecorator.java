package net.simpleraces.client;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.simpleraces.client.gui.RaceUi;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.client.IItemDecorator;
import net.simpleraces.mechari.item.MechariInnateItemService;

/** Draws a cooldown sweep and readiness bar without blocking mechanism commands. */
public final class FirstMechanismCooldownDecorator implements IItemDecorator {
    @Override
    public boolean render(GuiGraphics graphics, Font font, ItemStack stack, int x, int y) {
        if (MechariInnateItemService.isPreview(stack)) {
            return false;
        }

        int remainingSeconds = MechariInnateItemService.getCooldownSeconds(stack);
        if (remainingSeconds <= 0) {
            return false;
        }

        int totalSeconds = Math.max(remainingSeconds,
                MechariInnateItemService.getCooldownTotalSeconds(stack));
        float remainingFraction = Mth.clamp(remainingSeconds / (float) totalSeconds, 0.0F, 1.0F);
        float readyFraction = 1.0F - remainingFraction;

        // Same vertical sweep language as vanilla's item cooldown, sourced
        // from the server-mirrored mechanism state so right-click remains usable.
        int sweepTop = y + Mth.floor(16.0F * readyFraction);
        int sweepBottom = sweepTop + Mth.ceil(16.0F * remainingFraction);
        graphics.fill(RenderType.guiOverlay(), x, sweepTop, x + 16, sweepBottom, Integer.MAX_VALUE);

        int readyWidth = Mth.floor(14.0F * readyFraction);
        RaceUi.machine(graphics, x, y + 12, 232, 228, 16, 4);
        if (readyWidth > 0) {
            RaceUi.machine(graphics, x + 1, y + 13, 232, 234, readyWidth, 2);
        }
        return false;
    }
}
