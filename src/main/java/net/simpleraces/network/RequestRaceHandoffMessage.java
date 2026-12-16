package net.simpleraces.network;

import net.minecraft.network.FriendlyByteBuf;
import net.simpleraces.compat.neoforge.network.NetworkEvent;

import java.util.UUID;
import java.util.function.Supplier;

/** Asks the client for a race retained across an Always On Hub backend switch. */
public record RequestRaceHandoffMessage(UUID playerId, UUID requestId) {
    public RequestRaceHandoffMessage(FriendlyByteBuf buffer) {
        this(buffer.readUUID(), buffer.readUUID());
    }

    public static void buffer(RequestRaceHandoffMessage message, FriendlyByteBuf buffer) {
        buffer.writeUUID(message.playerId);
        buffer.writeUUID(message.requestId);
    }

    public static void handler(RequestRaceHandoffMessage message,
                               Supplier<NetworkEvent.Context> contextSupplier) {
        NetworkEvent.Context context = contextSupplier.get();
        context.enqueueWork(() ->
                ClientPacketDispatcher.requestRaceHandoff(message.playerId, message.requestId));
        context.setPacketHandled(true);
    }
}
