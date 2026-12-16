package net.simpleraces.network;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.entity.player.Player;
import net.simpleraces.compat.neoforge.network.NetworkEvent;
import net.simpleraces.procedures.OpenHalfdeadProcedure;
import net.simpleraces.procedures.OpenHumanProcedure;
import net.simpleraces.procedures.SelectedWarlockProcedure;

import java.util.function.Supplier;

public class WarlockSelectButtonMessage {
    private final int buttonID, x, y, z;

    public WarlockSelectButtonMessage(FriendlyByteBuf buffer) {
        buttonID = buffer.readInt(); x = buffer.readInt(); y = buffer.readInt(); z = buffer.readInt();
    }
    public WarlockSelectButtonMessage(int buttonID, int x, int y, int z) {
        this.buttonID = buttonID; this.x = x; this.y = y; this.z = z;
    }
    public static void buffer(WarlockSelectButtonMessage message, FriendlyByteBuf buffer) {
        buffer.writeInt(message.buttonID); buffer.writeInt(message.x); buffer.writeInt(message.y); buffer.writeInt(message.z);
    }
    public static void handler(WarlockSelectButtonMessage message, Supplier<NetworkEvent.Context> contextSupplier) {
        NetworkEvent.Context context = contextSupplier.get();
        context.enqueueWork(() -> handle(context.getSender(), message));
        context.setPacketHandled(true);
    }
    private static void handle(Player player, WarlockSelectButtonMessage message) {
        if (player == null) return;
        if (message.buttonID == 0) SelectedWarlockProcedure.execute(player);
        if (message.buttonID == 1) OpenHumanProcedure.execute(player.level(), message.x, message.y, message.z, player);
        if (message.buttonID == 2) OpenHalfdeadProcedure.execute(player.level(), message.x, message.y, message.z, player);
    }
}
