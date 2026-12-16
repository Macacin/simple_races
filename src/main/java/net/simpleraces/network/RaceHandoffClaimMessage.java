package net.simpleraces.network;

import net.minecraft.network.FriendlyByteBuf;
import net.simpleraces.compat.neoforge.network.NetworkEvent;

import java.util.UUID;
import java.util.function.Supplier;

/** Client response to a gameplay backend's one-time handoff request. */
public record RaceHandoffClaimMessage(UUID requestId, String raceId) {
    private static final int MAX_RACE_ID_LENGTH = 32;

    public RaceHandoffClaimMessage(FriendlyByteBuf buffer) {
        this(buffer.readUUID(), buffer.readUtf(MAX_RACE_ID_LENGTH));
    }

    public static void buffer(RaceHandoffClaimMessage message, FriendlyByteBuf buffer) {
        buffer.writeUUID(message.requestId);
        buffer.writeUtf(message.raceId, MAX_RACE_ID_LENGTH);
    }

    public static void handler(RaceHandoffClaimMessage message,
                               Supplier<NetworkEvent.Context> contextSupplier) {
        NetworkEvent.Context context = contextSupplier.get();
        context.enqueueWork(() ->
                RaceSelectionManager.acceptHandoff(context.getSender(), message));
        context.setPacketHandled(true);
    }
}
