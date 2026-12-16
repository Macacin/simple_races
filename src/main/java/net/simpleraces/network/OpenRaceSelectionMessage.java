package net.simpleraces.network;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.simpleraces.compat.neoforge.network.NetworkEvent;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.Supplier;

public record OpenRaceSelectionMessage(UUID sessionId, boolean mandatory, boolean readOnly,
                                       ResourceLocation initialRace, List<ResourceLocation> races) {
    public OpenRaceSelectionMessage(FriendlyByteBuf buffer) {
        this(buffer.readUUID(), buffer.readBoolean(), buffer.readBoolean(), readOptionalRace(buffer), readRaces(buffer));
    }

    public OpenRaceSelectionMessage(UUID sessionId, boolean mandatory, List<ResourceLocation> races) {
        this(sessionId, mandatory, false, null, races);
    }

    public static void buffer(OpenRaceSelectionMessage message, FriendlyByteBuf buffer) {
        buffer.writeUUID(message.sessionId);
        buffer.writeBoolean(message.mandatory);
        buffer.writeBoolean(message.readOnly);
        buffer.writeBoolean(message.initialRace != null);
        if (message.initialRace != null) buffer.writeResourceLocation(message.initialRace);
        buffer.writeVarInt(message.races.size());
        message.races.forEach(buffer::writeResourceLocation);
    }

    public static void handler(OpenRaceSelectionMessage message, Supplier<NetworkEvent.Context> contextSupplier) {
        NetworkEvent.Context context = contextSupplier.get();
        context.enqueueWork(() -> ClientPacketDispatcher.openRaceSelection(
                message.sessionId, message.mandatory, message.readOnly, message.initialRace, message.races));
        context.setPacketHandled(true);
    }

    private static ResourceLocation readOptionalRace(FriendlyByteBuf buffer) {
        return buffer.readBoolean() ? buffer.readResourceLocation() : null;
    }

    private static List<ResourceLocation> readRaces(FriendlyByteBuf buffer) {
        int count = Math.min(buffer.readVarInt(), 64);
        List<ResourceLocation> races = new ArrayList<>(count);
        for (int i = 0; i < count; i++) races.add(buffer.readResourceLocation());
        return List.copyOf(races);
    }
}
