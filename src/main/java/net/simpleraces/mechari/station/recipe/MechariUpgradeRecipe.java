package net.simpleraces.mechari.station.recipe;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.Level;
import net.simpleraces.mechari.station.MechariStationRegistries;

import java.util.List;

public final class MechariUpgradeRecipe implements Recipe<MechariPawInput> {
    public static final int INPUT_COUNT = 5;
    public static final int SEQUENCE_LENGTH = 4;

    private static final Codec<List<CountedIngredient>> INGREDIENTS_CODEC = CountedIngredient.CODEC.listOf()
            .validate(list -> list.size() == INPUT_COUNT
                    ? DataResult.success(List.copyOf(list))
                    : DataResult.error(() -> "Mechari upgrade recipes require exactly five ingredients"));
    private static final Codec<List<Integer>> SEQUENCE_CODEC = Codec.intRange(0, INPUT_COUNT - 1).listOf()
            .validate(list -> list.size() == SEQUENCE_LENGTH
                    ? DataResult.success(List.copyOf(list))
                    : DataResult.error(() -> "Mechari upgrade recipes require exactly four paw presses"));
    private static final Codec<String> UPGRADE_ID_CODEC = Codec.STRING.validate(id -> id.matches("[a-z0-9_./-]+")
            ? DataResult.success(id)
            : DataResult.error(() -> "Invalid Mechari upgrade id: " + id));

    public static final MapCodec<MechariUpgradeRecipe> CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
            INGREDIENTS_CODEC.fieldOf("ingredients").forGetter(MechariUpgradeRecipe::ingredients),
            SEQUENCE_CODEC.fieldOf("sequence").forGetter(MechariUpgradeRecipe::sequence),
            UPGRADE_ID_CODEC.fieldOf("upgrade_id").forGetter(MechariUpgradeRecipe::upgradeId),
            ItemStack.STRICT_CODEC.fieldOf("result").forGetter(MechariUpgradeRecipe::result)
    ).apply(instance, MechariUpgradeRecipe::new));

    private final List<CountedIngredient> ingredients;
    private final List<Integer> sequence;
    private final String upgradeId;
    private final ItemStack result;

    public MechariUpgradeRecipe(
            List<CountedIngredient> ingredients,
            List<Integer> sequence,
            String upgradeId,
            ItemStack result
    ) {
        this.ingredients = List.copyOf(ingredients);
        this.sequence = List.copyOf(sequence);
        this.upgradeId = upgradeId;
        this.result = result.copy();
    }

    @Override
    public boolean matches(MechariPawInput input, Level level) {
        for (int slot = 0; slot < INPUT_COUNT; slot++) {
            if (!ingredients.get(slot).test(input.getItem(slot))) {
                return false;
            }
        }
        return true;
    }

    @Override
    public ItemStack assemble(MechariPawInput input, HolderLookup.Provider registries) {
        return result.copy();
    }

    @Override
    public boolean canCraftInDimensions(int width, int height) {
        return width * height >= INPUT_COUNT;
    }

    @Override
    public ItemStack getResultItem(HolderLookup.Provider registries) {
        return result.copy();
    }

    @Override
    public NonNullList<Ingredient> getIngredients() {
        NonNullList<Ingredient> result = NonNullList.createWithCapacity(INPUT_COUNT);
        ingredients.forEach(entry -> result.add(entry.ingredient()));
        return result;
    }

    @Override
    public ItemStack getToastSymbol() {
        return new ItemStack(MechariStationRegistries.MECHARI_UPGRADE_STATION_ITEM.get());
    }

    @Override
    public boolean isSpecial() {
        return true;
    }

    @Override
    public RecipeSerializer<?> getSerializer() {
        return MechariStationRegistries.MECHARI_UPGRADE_RECIPE_SERIALIZER.get();
    }

    @Override
    public RecipeType<?> getType() {
        return MechariStationRegistries.MECHARI_UPGRADE_RECIPE_TYPE.get();
    }

    public List<CountedIngredient> ingredients() {
        return ingredients;
    }

    public List<Integer> sequence() {
        return sequence;
    }

    public String upgradeId() {
        return upgradeId;
    }

    public ItemStack result() {
        return result.copy();
    }
}
