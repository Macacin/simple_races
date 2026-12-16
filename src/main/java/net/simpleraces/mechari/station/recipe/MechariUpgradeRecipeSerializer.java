package net.simpleraces.mechari.station.recipe;

import com.mojang.serialization.MapCodec;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeSerializer;

import java.util.ArrayList;
import java.util.List;

public final class MechariUpgradeRecipeSerializer implements RecipeSerializer<MechariUpgradeRecipe> {
    private static final StreamCodec<RegistryFriendlyByteBuf, MechariUpgradeRecipe> STREAM_CODEC = new StreamCodec<>() {
        @Override
        public MechariUpgradeRecipe decode(RegistryFriendlyByteBuf buffer) {
            List<CountedIngredient> ingredients = new ArrayList<>(MechariUpgradeRecipe.INPUT_COUNT);
            for (int i = 0; i < MechariUpgradeRecipe.INPUT_COUNT; i++) {
                ingredients.add(CountedIngredient.STREAM_CODEC.decode(buffer));
            }

            List<Integer> sequence = new ArrayList<>(MechariUpgradeRecipe.SEQUENCE_LENGTH);
            for (int i = 0; i < MechariUpgradeRecipe.SEQUENCE_LENGTH; i++) {
                sequence.add(buffer.readVarInt());
            }

            String upgradeId = buffer.readUtf(128);
            ItemStack result = ItemStack.STREAM_CODEC.decode(buffer);
            return new MechariUpgradeRecipe(ingredients, sequence, upgradeId, result);
        }

        @Override
        public void encode(RegistryFriendlyByteBuf buffer, MechariUpgradeRecipe recipe) {
            recipe.ingredients().forEach(entry -> CountedIngredient.STREAM_CODEC.encode(buffer, entry));
            recipe.sequence().forEach(buffer::writeVarInt);
            buffer.writeUtf(recipe.upgradeId(), 128);
            ItemStack.STREAM_CODEC.encode(buffer, recipe.result());
        }
    };

    @Override
    public MapCodec<MechariUpgradeRecipe> codec() {
        return MechariUpgradeRecipe.CODEC;
    }

    @Override
    public StreamCodec<RegistryFriendlyByteBuf, MechariUpgradeRecipe> streamCodec() {
        return STREAM_CODEC;
    }
}
