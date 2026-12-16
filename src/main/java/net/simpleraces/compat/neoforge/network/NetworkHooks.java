package net.simpleraces.compat.neoforge.network;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.MenuProvider;
import net.simpleraces.network.RaceSelectionManager;

public final class NetworkHooks {
    private NetworkHooks() {
    }

    public static void openScreen(ServerPlayer player, MenuProvider provider, BlockPos pos) {
        RaceSelectionManager.requestOptional(player, "legacy_menu_redirect");
    }
}




