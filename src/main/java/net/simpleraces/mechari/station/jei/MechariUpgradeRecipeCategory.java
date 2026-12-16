package net.simpleraces.mechari.station.jei;

import mezz.jei.api.gui.builder.IRecipeLayoutBuilder;
import mezz.jei.api.gui.drawable.IDrawable;
import mezz.jei.api.gui.ingredient.IRecipeSlotsView;
import mezz.jei.api.helpers.IGuiHelper;
import mezz.jei.api.recipe.IFocusGroup;
import mezz.jei.api.recipe.RecipeType;
import mezz.jei.api.recipe.RecipeIngredientRole;
import mezz.jei.api.recipe.category.IRecipeCategory;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.simpleraces.client.gui.RaceUi;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.simpleraces.SimpleracesMod;
import net.simpleraces.mechari.MechariUpgradeService;
import net.simpleraces.mechari.MechariModule;
import net.simpleraces.mechari.item.MechariInnateItemService;
import net.simpleraces.mechari.station.recipe.CountedIngredient;
import net.simpleraces.mechari.station.recipe.MechariUpgradeRecipe;

import java.util.Arrays;

public final class MechariUpgradeRecipeCategory implements IRecipeCategory<RecipeHolder<MechariUpgradeRecipe>> {
    private static final ResourceLocation TYPE_ID =
            ResourceLocation.fromNamespaceAndPath(SimpleracesMod.MODID, "mechari_upgrade");
    public static final RecipeType<RecipeHolder<MechariUpgradeRecipe>> TYPE =
            RecipeType.createRecipeHolderType(TYPE_ID);

    private static final int WIDTH = 214;
    private static final int HEIGHT = 120;
    private static final int[] SLOT_X = {14, 40, 66, 92, 53};
    private static final int[] SLOT_Y = {38, 24, 24, 38, 70};

    private final IDrawable background;
    private final IDrawable icon;

    public MechariUpgradeRecipeCategory(IGuiHelper guiHelper) {
        this.background = guiHelper.createBlankDrawable(WIDTH, HEIGHT);
        this.icon = guiHelper.createDrawableItemStack(MechariInnateItemService.createPreview(0));
    }

    @Override
    public RecipeType<RecipeHolder<MechariUpgradeRecipe>> getRecipeType() {
        return TYPE;
    }

    @Override
    public Component getTitle() {
        return Component.translatable("jei.simpleraces.mechari_upgrade");
    }

    @Override
    public IDrawable getBackground() {
        return background;
    }

    @Override
    public IDrawable getIcon() {
        return icon;
    }

    @Override
    public void setRecipe(
            IRecipeLayoutBuilder builder,
            RecipeHolder<MechariUpgradeRecipe> holder,
            IFocusGroup focuses
    ) {
        MechariUpgradeRecipe recipe = holder.value();
        for (int slot = 0; slot < recipe.ingredients().size(); slot++) {
            CountedIngredient counted = recipe.ingredients().get(slot);
            builder.addInputSlot(SLOT_X[slot], SLOT_Y[slot])
                    .setSlotName("paw_input_" + slot)
                    .addItemStacks(Arrays.stream(counted.ingredient().getItems())
                            .map(stack -> stack.copyWithCount(counted.count()))
                            .toList());
        }

        int directTier = MechariUpgradeService.targetTier(recipe.upgradeId());
        int previewTier = MechariUpgradeService.previewTier(recipe.upgradeId());
        MechariModule module = MechariUpgradeService.targetModule(recipe.upgradeId());
        builder.addSlot(RecipeIngredientRole.CATALYST, 139, 34)
                .setSlotName("bound_mechanism")
                .addItemStack(MechariInnateItemService.createPreview(
                        directTier >= 0 ? Math.max(0, directTier - 1) : previewTier));

        builder.addOutputSlot(181, 34)
                .setSlotName("innate_upgrade")
                .addItemStack(MechariInnateItemService.createPreview(
                        previewTier,
                        module == null ? 0 : module.bit()));
    }

    @Override
    public void draw(
            RecipeHolder<MechariUpgradeRecipe> holder,
            IRecipeSlotsView recipeSlotsView,
            GuiGraphics graphics,
            double mouseX,
            double mouseY
    ) {
        MechariUpgradeRecipe recipe = holder.value();
        RaceUi.machine(graphics, 0, 0, 296, 0, WIDTH, HEIGHT);

        graphics.drawString(
                Minecraft.getInstance().font,
                Component.translatable("jei.simpleraces.mechari.ingredients"),
                9,
                8,
                0xFFE8C98E,
                false
        );
        graphics.drawWordWrap(
                Minecraft.getInstance().font,
                Component.translatable("upgrade.simpleraces.mechari." + recipe.upgradeId()),
                124,
                55,
                82,
                0xFFFFD478
        );
        graphics.drawString(Minecraft.getInstance().font, "\u2192", 165, 39, 0xFFFFD478, false);
        graphics.drawWordWrap(Minecraft.getInstance().font,
                Component.translatable("jei.simpleraces.mechari.sequence"), 9, 93, 76, 0xFFE4DFF6);

        for (int step = 0; step < recipe.sequence().size(); step++) {
            int x = 87 + step * 30;
            drawPawBadge(graphics, x, 92, recipe.sequence().get(step) + 1, step);
            if (step + 1 < recipe.sequence().size()) {
                graphics.drawString(Minecraft.getInstance().font, ">", x + 21, 98, 0xFFB98748, false);
            }
        }
    }

    private static void drawPawBadge(GuiGraphics graphics, int x, int y, int paw, int step) {
        RaceUi.machine(graphics, x, y, (step & 1) == 0 ? 232 : 274, 82, 20, 20);
        graphics.drawCenteredString(Minecraft.getInstance().font, Integer.toString(paw), x + 10, y + 6, 0xFFFFE4B5);
    }

    @Override
    public ResourceLocation getRegistryName(RecipeHolder<MechariUpgradeRecipe> recipe) {
        return recipe.id();
    }
}
