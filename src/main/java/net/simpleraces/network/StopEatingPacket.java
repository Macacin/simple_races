package net.simpleraces.network;

import net.minecraft.network.FriendlyByteBuf;
import net.simpleraces.compat.neoforge.network.NetworkEvent;

import java.util.function.Supplier;

public class StopEatingPacket {
    public StopEatingPacket() {
    }

    public static void encode(StopEatingPacket msg, FriendlyByteBuf buf) {
    }

    public static StopEatingPacket decode(FriendlyByteBuf buf) {
        return new StopEatingPacket();
    }

    public static void handle(StopEatingPacket msg, Supplier<NetworkEvent.Context> ctx) {
        NetworkEvent.Context context = ctx.get();
        if (context.getDirection() != NetworkEvent.Direction.PLAY_TO_CLIENT) {
            context.setPacketHandled(true);
            return;
        }
        context.enqueueWork(ClientPacketDispatcher::stopEating);
        context.setPacketHandled(true);
    }
}
