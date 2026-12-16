package net.simpleraces.mechari.station;

import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.SimpleContainerData;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.level.Level;
import net.simpleraces.SimpleracesMod;
import net.simpleraces.mechari.item.MechariInnateItemService;
import net.simpleraces.mechari.station.api.MechariUpgradeResultApi;
import net.simpleraces.mechari.station.api.UpgradeResult;
import net.simpleraces.mechari.station.recipe.CountedIngredient;
import net.simpleraces.mechari.station.recipe.MechariPawInput;
import net.simpleraces.mechari.station.recipe.MechariUpgradeRecipe;
import org.jetbrains.annotations.Nullable;

import java.util.Optional;

public final class MechariUpgradeStationMenu extends AbstractContainerMenu {
    public static final int PAW_SLOT_COUNT = 5;
    public static final int PLAYER_SLOT_START = PAW_SLOT_COUNT;
    public static final int PLAYER_SLOT_END = PLAYER_SLOT_START + 36;

    public static final int FEEDBACK_NONE = 0;
    public static final int FEEDBACK_CORRECT = 1;
    public static final int FEEDBACK_WRONG = 2;
    public static final int FEEDBACK_SUCCESS = 3;
    public static final int FEEDBACK_NO_RECIPE = 4;
    public static final int FEEDBACK_REJECTED = 5;
    public static final int FEEDBACK_MISSING_MECHANISM = 6;

    public static final int[] PAW_SLOT_X = {22, 46, 70, 94, 58};
    public static final int[] PAW_SLOT_Y = {38, 25, 25, 38, 70};

    private static final int DATA_PROGRESS = 0;
    private static final int DATA_FEEDBACK = 1;

    private final Container station;
    private final ContainerData data;
    private final ContainerLevelAccess access;
    private final BlockPos blockPos;
    @Nullable
    private ResourceLocation calibrationRecipe;

    public MechariUpgradeStationMenu(int containerId, Inventory playerInventory, RegistryFriendlyByteBuf extraData) {
        this(containerId, playerInventory, extraData.readBlockPos());
    }

    private MechariUpgradeStationMenu(int containerId, Inventory playerInventory, BlockPos blockPos) {
        this(containerId, playerInventory, resolveClientContainer(playerInventory.player.level(), blockPos), blockPos, new SimpleContainerData(2));
    }

    public MechariUpgradeStationMenu(
            int containerId,
            Inventory playerInventory,
            MechariUpgradeStationBlockEntity station
    ) {
        this(containerId, playerInventory, station, station.getBlockPos(), new SimpleContainerData(2));
    }

    private MechariUpgradeStationMenu(
            int containerId,
            Inventory playerInventory,
            Container station,
            BlockPos blockPos,
            ContainerData data
    ) {
        super(MechariStationRegistries.MECHARI_UPGRADE_STATION_MENU.get(), containerId);
        checkContainerSize(station, PAW_SLOT_COUNT);
        checkContainerDataCount(data, 2);
        this.station = station;
        this.data = data;
        this.blockPos = blockPos;
        this.access = ContainerLevelAccess.create(playerInventory.player.level(), blockPos);

        station.startOpen(playerInventory.player);
        for (int slot = 0; slot < PAW_SLOT_COUNT; slot++) {
            addSlot(new Slot(station, slot, PAW_SLOT_X[slot], PAW_SLOT_Y[slot]) {
                @Override
                public boolean mayPlace(ItemStack stack) {
                    return !MechariInnateItemService.isMechanism(stack) && super.mayPlace(stack);
                }
            });
        }

        for (int row = 0; row < 3; row++) {
            for (int column = 0; column < 9; column++) {
                addSlot(new Slot(playerInventory, column + row * 9 + 9, 34 + column * 18, 136 + row * 18));
            }
        }
        for (int column = 0; column < 9; column++) {
            addSlot(new Slot(playerInventory, column, 34 + column * 18, 194));
        }

        addDataSlots(data);
    }

    private static Container resolveClientContainer(Level level, BlockPos pos) {
        if (level.getBlockEntity(pos) instanceof MechariUpgradeStationBlockEntity station) {
            return station;
        }
        return new SimpleContainer(PAW_SLOT_COUNT);
    }

    @Override
    public boolean stillValid(Player player) {
        return stillValid(access, player, MechariStationRegistries.MECHARI_UPGRADE_STATION.get());
    }

    @Override
    public boolean clickMenuButton(Player player, int buttonId) {
        if (!(player instanceof ServerPlayer serverPlayer)
                || buttonId < 0
                || buttonId >= PAW_SLOT_COUNT
                || !stillValid(player)) {
            return false;
        }
        return handlePawPress(serverPlayer, buttonId);
    }

    private boolean handlePawPress(ServerPlayer player, int pawButton) {
        if (!MechariInnateItemService.hasBoundMechanism(player)) {
            resetCalibration(FEEDBACK_MISSING_MECHANISM);
            playClick(player.level(), 0.55F);
            return true;
        }

        Optional<RecipeHolder<MechariUpgradeRecipe>> matching = findMatchingRecipe(player.level());
        if (matching.isEmpty()) {
            resetCalibration(FEEDBACK_NO_RECIPE);
            playClick(player.level(), 0.72F);
            return true;
        }

        RecipeHolder<MechariUpgradeRecipe> holder = matching.get();
        if (calibrationRecipe == null || !calibrationRecipe.equals(holder.id())) {
            calibrationRecipe = holder.id();
            data.set(DATA_PROGRESS, 0);
        }

        int progress = data.get(DATA_PROGRESS);
        int expectedButton = holder.value().sequence().get(progress);
        if (expectedButton != pawButton) {
            resetCalibration(FEEDBACK_WRONG);
            playClick(player.level(), 0.62F);
            return true;
        }

        progress++;
        data.set(DATA_PROGRESS, progress);
        data.set(DATA_FEEDBACK, FEEDBACK_CORRECT);
        playClick(player.level(), 0.92F + progress * 0.08F);

        if (progress == MechariUpgradeRecipe.SEQUENCE_LENGTH) {
            finishUpgrade(player, holder);
        }
        broadcastChanges();
        return true;
    }

    private void finishUpgrade(ServerPlayer player, RecipeHolder<MechariUpgradeRecipe> calibrated) {
        if (!MechariInnateItemService.hasBoundMechanism(player)) {
            resetCalibration(FEEDBACK_MISSING_MECHANISM);
            return;
        }

        Optional<RecipeHolder<MechariUpgradeRecipe>> revalidated = findMatchingRecipe(player.level());
        if (revalidated.isEmpty() || !revalidated.get().id().equals(calibrated.id())) {
            resetCalibration(FEEDBACK_WRONG);
            return;
        }

        MechariUpgradeRecipe recipe = revalidated.get().value();
        UpgradeResult result = MechariUpgradeResultApi.apply(player, recipe.upgradeId());
        player.displayClientMessage(result.message(), true);

        if (!result.applied()) {
            resetCalibration(FEEDBACK_REJECTED);
            playClick(player.level(), 0.55F);
            return;
        }

        consumeIngredients(player, recipe);
        calibrationRecipe = null;
        data.set(DATA_PROGRESS, 0);
        data.set(DATA_FEEDBACK, FEEDBACK_SUCCESS);
        player.level().playSound(
                null,
                blockPos,
                SimpleracesMod.MECHARI_STATION_SUCCESS.get(),
                SoundSource.BLOCKS,
                0.65F,
                1.25F
        );
    }

    private void consumeIngredients(ServerPlayer player, MechariUpgradeRecipe recipe) {
        for (int slot = 0; slot < PAW_SLOT_COUNT; slot++) {
            CountedIngredient required = recipe.ingredients().get(slot);
            ItemStack consumed = station.removeItem(slot, required.count());
            if (!consumed.isEmpty() && consumed.hasCraftingRemainingItem()) {
                for (int copy = 0; copy < consumed.getCount(); copy++) {
                    ItemStack remainder = consumed.getCraftingRemainingItem();
                    if (!player.getInventory().add(remainder)) {
                        player.drop(remainder, false);
                    }
                }
            }
        }
        station.setChanged();
    }

    private Optional<RecipeHolder<MechariUpgradeRecipe>> findMatchingRecipe(Level level) {
        return level.getRecipeManager().getRecipeFor(
                MechariStationRegistries.MECHARI_UPGRADE_RECIPE_TYPE.get(),
                MechariPawInput.from(station),
                level
        );
    }

    private void resetCalibration(int feedback) {
        calibrationRecipe = null;
        data.set(DATA_PROGRESS, 0);
        data.set(DATA_FEEDBACK, feedback);
        broadcastChanges();
    }

    private void playClick(Level level, float pitch) {
        level.playSound(null, blockPos, SimpleracesMod.MECHARI_STATION_CLICK.get(), SoundSource.BLOCKS, 0.45F, pitch);
    }

    public int calibrationProgress() {
        return data.get(DATA_PROGRESS);
    }

    public int feedback() {
        return data.get(DATA_FEEDBACK);
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        Slot slot = slots.get(index);
        if (!slot.hasItem()) {
            return ItemStack.EMPTY;
        }

        ItemStack stack = slot.getItem();
        if (MechariInnateItemService.isMechanism(stack)) {
            return ItemStack.EMPTY;
        }
        ItemStack original = stack.copy();
        if (index < PLAYER_SLOT_START) {
            if (!moveItemStackTo(stack, PLAYER_SLOT_START, PLAYER_SLOT_END, true)) {
                return ItemStack.EMPTY;
            }
        } else if (!moveItemStackTo(stack, 0, PLAYER_SLOT_START, false)) {
            return ItemStack.EMPTY;
        }

        if (stack.isEmpty()) {
            slot.setByPlayer(ItemStack.EMPTY);
        } else {
            slot.setChanged();
        }
        if (stack.getCount() == original.getCount()) {
            return ItemStack.EMPTY;
        }
        slot.onTake(player, original);
        return original;
    }

    @Override
    public void removed(Player player) {
        super.removed(player);
        station.stopOpen(player);
    }
}
