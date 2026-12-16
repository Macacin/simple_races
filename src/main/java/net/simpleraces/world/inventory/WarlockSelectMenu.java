package net.simpleraces.world.inventory;

import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.simpleraces.init.SimpleracesModMenus;
import net.simpleraces.world.AbstractRaceSelectMenu;

import java.util.HashMap;
import java.util.Map;
import java.util.function.Supplier;

public class WarlockSelectMenu extends AbstractRaceSelectMenu implements Supplier<Map<Integer, Slot>> {
    public static final HashMap<String, Object> guistate = new HashMap<>();
    public final Level world;
    public final Player entity;
    public int x, y, z;
    private final Map<Integer, Slot> customSlots = new HashMap<>();

    public WarlockSelectMenu(int id, Inventory inventory, FriendlyByteBuf extraData) {
        super(SimpleracesModMenus.WARLOCK_SELECT.get(), id, inventory);
        this.entity = inventory.player;
        this.world = inventory.player.level();
        if (extraData != null) {
            BlockPos pos = extraData.readBlockPos();
            this.x = pos.getX();
            this.y = pos.getY();
            this.z = pos.getZ();
        }
    }

    @Override public boolean stillValid(Player player) { return true; }
    @Override public ItemStack quickMoveStack(Player player, int index) { return ItemStack.EMPTY; }
    @Override public Map<Integer, Slot> get() { return customSlots; }
}
