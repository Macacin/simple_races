package net.simpleraces.network;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.simpleraces.compat.neoforge.network.NetworkEvent;

import java.util.UUID;
import java.util.function.Supplier;

public record SelectRacePayload(ResourceLocation raceId, UUID sessionId) {
    public SelectRacePayload(FriendlyByteBuf buffer) {
        this(buffer.readResourceLocation(), buffer.readUUID());
    }

    public static void buffer(SelectRacePayload message, FriendlyByteBuf buffer) {
        buffer.writeResourceLocation(message.raceId);
        buffer.writeUUID(message.sessionId);
    }

    public static void handler(SelectRacePayload message, Supplier<NetworkEvent.Context> contextSupplier) {
        NetworkEvent.Context context = contextSupplier.get();
        context.enqueueWork(() -> RaceSelectionManager.select(context.getSender(), message));
        context.setPacketHandled(true);
    }
}
