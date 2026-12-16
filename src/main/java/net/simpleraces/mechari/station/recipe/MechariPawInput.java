package net.simpleraces.mechari.station.recipe;

import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeInput;

import java.util.List;

public record MechariPawInput(List<ItemStack> stacks) implements RecipeInput {
    public static final int SLOT_COUNT = 5;

    public MechariPawInput {
        if (stacks.size() != SLOT_COUNT) {
            throw new IllegalArgumentException("A Mechari paw input must contain exactly five stacks");
        }
        stacks = stacks.stream().map(ItemStack::copy).toList();
    }

    public static MechariPawInput from(Container container) {
        if (container.getContainerSize() < SLOT_COUNT) {
            throw new IllegalArgumentException("The station container has fewer than five slots");
        }
        return new MechariPawInput(java.util.stream.IntStream.range(0, SLOT_COUNT)
                .mapToObj(container::getItem)
                .toList());
    }

    @Override
    public ItemStack getItem(int slot) {
        return stacks.get(slot);
    }

    @Override
    public int size() {
        return SLOT_COUNT;
    }
}
