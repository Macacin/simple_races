package net.simpleraces.network;

import net.minecraft.network.FriendlyByteBuf;
import net.simpleraces.compat.neoforge.network.NetworkEvent;

import java.util.UUID;
import java.util.function.Supplier;

public record RaceSelectionResultMessage(UUID sessionId, boolean accepted) {
    public RaceSelectionResultMessage(FriendlyByteBuf buffer) { this(buffer.readUUID(), buffer.readBoolean()); }
    public static void buffer(RaceSelectionResultMessage message, FriendlyByteBuf buffer) {
        buffer.writeUUID(message.sessionId);
        buffer.writeBoolean(message.accepted);
    }
    public static void handler(RaceSelectionResultMessage message, Supplier<NetworkEvent.Context> contextSupplier) {
        NetworkEvent.Context context = contextSupplier.get();
        context.enqueueWork(() -> ClientPacketDispatcher.raceSelectionResult(message.sessionId, message.accepted));
        context.setPacketHandled(true);
    }
}
