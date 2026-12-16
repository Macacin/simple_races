package net.simpleraces.network;

import net.minecraft.network.FriendlyByteBuf;
import net.simpleraces.compat.neoforge.network.NetworkEvent;

import java.util.UUID;
import java.util.function.Supplier;

public record CloseRaceSelectionMessage(UUID sessionId) {
    public CloseRaceSelectionMessage(FriendlyByteBuf buffer) { this(buffer.readUUID()); }
    public static void buffer(CloseRaceSelectionMessage message, FriendlyByteBuf buffer) { buffer.writeUUID(message.sessionId); }
    public static void handler(CloseRaceSelectionMessage message, Supplier<NetworkEvent.Context> contextSupplier) {
        NetworkEvent.Context context = contextSupplier.get();
        context.enqueueWork(() -> RaceSelectionManager.closed(context.getSender(), message.sessionId));
        context.setPacketHandled(true);
    }
}
