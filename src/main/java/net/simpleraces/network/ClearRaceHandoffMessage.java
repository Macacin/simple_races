package net.simpleraces.network;

import net.minecraft.network.FriendlyByteBuf;
import net.simpleraces.compat.neoforge.network.NetworkEvent;

import java.util.UUID;
import java.util.function.Supplier;

/** Clears a consumed or obsolete client-side backend handoff. */
public record ClearRaceHandoffMessage(UUID playerId) {
    public ClearRaceHandoffMessage(FriendlyByteBuf buffer) {
        this(buffer.readUUID());
    }

    public static void buffer(ClearRaceHandoffMessage message, FriendlyByteBuf buffer) {
        buffer.writeUUID(message.playerId);
    }

    public static void handler(ClearRaceHandoffMessage message,
                               Supplier<NetworkEvent.Context> contextSupplier) {
        NetworkEvent.Context context = contextSupplier.get();
        context.enqueueWork(() ->
                ClientPacketDispatcher.clearRaceHandoff(message.playerId));
        context.setPacketHandled(true);
    }
}
