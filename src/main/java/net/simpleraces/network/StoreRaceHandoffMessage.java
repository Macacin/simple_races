package net.simpleraces.network;

import net.minecraft.network.FriendlyByteBuf;
import net.simpleraces.compat.neoforge.network.NetworkEvent;

import java.util.UUID;
import java.util.function.Supplier;

/** Primes the client with the race selected on the Always On Hub backend. */
public record StoreRaceHandoffMessage(UUID playerId, String raceId) {
    private static final int MAX_RACE_ID_LENGTH = 32;

    public StoreRaceHandoffMessage(FriendlyByteBuf buffer) {
        this(buffer.readUUID(), buffer.readUtf(MAX_RACE_ID_LENGTH));
    }

    public static void buffer(StoreRaceHandoffMessage message, FriendlyByteBuf buffer) {
        buffer.writeUUID(message.playerId);
        buffer.writeUtf(message.raceId, MAX_RACE_ID_LENGTH);
    }

    public static void handler(StoreRaceHandoffMessage message,
                               Supplier<NetworkEvent.Context> contextSupplier) {
        NetworkEvent.Context context = contextSupplier.get();
        context.enqueueWork(() ->
                ClientPacketDispatcher.storeRaceHandoff(message.playerId, message.raceId));
        context.setPacketHandled(true);
    }
}
