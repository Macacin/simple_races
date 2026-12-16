package net.simpleraces.network;


import net.minecraft.network.FriendlyByteBuf;
import net.simpleraces.compat.neoforge.network.NetworkEvent;

import java.util.function.Supplier;

public record SyncWerewolfPacket(boolean isWerewolf) {

    public static void encode(SyncWerewolfPacket packet, FriendlyByteBuf buf) {
        buf.writeBoolean(packet.isWerewolf);
    }

    public static SyncWerewolfPacket decode(FriendlyByteBuf buf) {
        return new SyncWerewolfPacket(buf.readBoolean());
    }

    public static void handle(SyncWerewolfPacket packet, Supplier<NetworkEvent.Context> ctx) {
        NetworkEvent.Context context = ctx.get();
        if (context.getDirection() != NetworkEvent.Direction.PLAY_TO_CLIENT) {
            context.setPacketHandled(true);
            return;
        }
        context.enqueueWork(() -> ClientPacketDispatcher.syncWerewolf(packet.isWerewolf));
        context.setPacketHandled(true);
    }
}





