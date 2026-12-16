package net.simpleraces.mechari.station;

import net.minecraft.core.registries.Registries;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.neoforged.neoforge.common.extensions.IMenuTypeExtension;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.simpleraces.SimpleracesMod;
import net.simpleraces.mechari.item.FirstMechanismItem;
import net.simpleraces.mechari.station.recipe.MechariUpgradeRecipe;
import net.simpleraces.mechari.station.recipe.MechariUpgradeRecipeSerializer;

public final class MechariStationRegistries {
    public static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(SimpleracesMod.MODID);
    public static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(SimpleracesMod.MODID);
    public static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITY_TYPES =
            DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, SimpleracesMod.MODID);
    public static final DeferredRegister<MenuType<?>> MENUS =
            DeferredRegister.create(Registries.MENU, SimpleracesMod.MODID);
    public static final DeferredRegister<RecipeType<?>> RECIPE_TYPES =
            DeferredRegister.create(Registries.RECIPE_TYPE, SimpleracesMod.MODID);
    public static final DeferredRegister<RecipeSerializer<?>> RECIPE_SERIALIZERS =
            DeferredRegister.create(Registries.RECIPE_SERIALIZER, SimpleracesMod.MODID);

    public static final DeferredBlock<MechariUpgradeStationBlock> MECHARI_UPGRADE_STATION = BLOCKS.register(
            "mechari_upgrade_station",
            () -> new MechariUpgradeStationBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.COLOR_ORANGE)
                    .strength(4.0F, 6.0F)
                    .sound(SoundType.COPPER)
                    .noOcclusion())
    );

    public static final DeferredItem<BlockItem> MECHARI_UPGRADE_STATION_ITEM = ITEMS.register(
            "mechari_upgrade_station",
            () -> new BlockItem(MECHARI_UPGRADE_STATION.get(), new Item.Properties().rarity(Rarity.RARE))
    );

    /** Physical projection of the owner-bound innate mechanism. */
    public static final DeferredItem<FirstMechanismItem> FIRST_MECHANISM = ITEMS.register(
            "first_mechanism",
            () -> new FirstMechanismItem(new Item.Properties()
                    .stacksTo(1)
                    .rarity(Rarity.RARE)
                    .fireResistant())
    );

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<MechariUpgradeStationBlockEntity>>
            MECHARI_UPGRADE_STATION_BLOCK_ENTITY = BLOCK_ENTITY_TYPES.register(
                    "mechari_upgrade_station",
                    () -> BlockEntityType.Builder.of(
                            MechariUpgradeStationBlockEntity::new,
                            MECHARI_UPGRADE_STATION.get()
                    ).build(null)
            );

    public static final DeferredHolder<MenuType<?>, MenuType<MechariUpgradeStationMenu>>
            MECHARI_UPGRADE_STATION_MENU = MENUS.register(
                    "mechari_upgrade_station",
                    () -> IMenuTypeExtension.create(MechariUpgradeStationMenu::new)
            );

    public static final DeferredHolder<RecipeType<?>, RecipeType<MechariUpgradeRecipe>> MECHARI_UPGRADE_RECIPE_TYPE =
            RECIPE_TYPES.register("mechari_upgrade", () -> new RecipeType<>() {
                @Override
                public String toString() {
                    return SimpleracesMod.MODID + ":mechari_upgrade";
                }
            });

    public static final DeferredHolder<RecipeSerializer<?>, RecipeSerializer<MechariUpgradeRecipe>>
            MECHARI_UPGRADE_RECIPE_SERIALIZER = RECIPE_SERIALIZERS.register(
                    "mechari_upgrade",
                    MechariUpgradeRecipeSerializer::new
            );

    private MechariStationRegistries() {
    }
}
