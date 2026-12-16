package net.simpleraces.procedures;

import io.netty.buffer.Unpooled;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.level.LevelAccessor;
import net.simpleraces.compat.neoforge.network.NetworkHooks;
import net.simpleraces.world.inventory.WarlockSelectMenu;

public final class OpenWarlockProcedure {
    private OpenWarlockProcedure() {}

    public static void execute(LevelAccessor world, double x, double y, double z, Entity entity) {
        if (!(entity instanceof ServerPlayer player)) return;
        BlockPos pos = BlockPos.containing(x, y, z);
        NetworkHooks.openScreen(player, new MenuProvider() {
            @Override public Component getDisplayName() { return Component.literal("WarlockSelect"); }
            @Override public AbstractContainerMenu createMenu(int id, Inventory inventory, Player menuPlayer) {
                return new WarlockSelectMenu(id, inventory,
                        new FriendlyByteBuf(Unpooled.buffer()).writeBlockPos(pos));
            }
        }, pos);
    }
}
