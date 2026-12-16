package net.simpleraces.mechari.station.jei;

import mezz.jei.api.IModPlugin;
import mezz.jei.api.JeiPlugin;
import mezz.jei.api.registration.IRecipeCatalystRegistration;
import mezz.jei.api.registration.IRecipeCategoryRegistration;
import mezz.jei.api.registration.IRecipeRegistration;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import net.simpleraces.SimpleracesMod;
import net.simpleraces.mechari.station.MechariStationRegistries;

@JeiPlugin
public final class MechariJeiPlugin implements IModPlugin {
    private static final ResourceLocation PLUGIN_ID =
            ResourceLocation.fromNamespaceAndPath(SimpleracesMod.MODID, "mechari_station_jei");

    @Override
    public ResourceLocation getPluginUid() {
        return PLUGIN_ID;
    }

    @Override
    public void registerCategories(IRecipeCategoryRegistration registration) {
        registration.addRecipeCategories(new MechariUpgradeRecipeCategory(registration.getJeiHelpers().getGuiHelper()));
    }

    @Override
    public void registerRecipes(IRecipeRegistration registration) {
        if (Minecraft.getInstance().level == null) {
            return;
        }
        registration.addRecipes(
                MechariUpgradeRecipeCategory.TYPE,
                Minecraft.getInstance().level.getRecipeManager().getAllRecipesFor(
                        MechariStationRegistries.MECHARI_UPGRADE_RECIPE_TYPE.get()
                )
        );
    }

    @Override
    public void registerRecipeCatalysts(IRecipeCatalystRegistration registration) {
        registration.addRecipeCatalyst(
                MechariStationRegistries.MECHARI_UPGRADE_STATION_ITEM.get(),
                MechariUpgradeRecipeCategory.TYPE
        );
    }
}
