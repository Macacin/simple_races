package net.simpleraces.network;

import net.minecraft.network.FriendlyByteBuf;
import net.simpleraces.compat.neoforge.network.NetworkEvent;

import java.util.UUID;
import java.util.function.Supplier;

public class SyncAmbientEffectsPacket {
    private final UUID playerUUID;
    private final boolean elfNatureActive;
    private final boolean orcSleepActive;

    public SyncAmbientEffectsPacket(UUID playerUUID, boolean elfNatureActive, boolean orcSleepActive) {
        this.playerUUID = playerUUID;
        this.elfNatureActive = elfNatureActive;
        this.orcSleepActive = orcSleepActive;
    }

    public static void encode(SyncAmbientEffectsPacket msg, FriendlyByteBuf buf) {
        buf.writeUUID(msg.playerUUID);
        buf.writeBoolean(msg.elfNatureActive);
        buf.writeBoolean(msg.orcSleepActive);
    }

    public static SyncAmbientEffectsPacket decode(FriendlyByteBuf buf) {
        return new SyncAmbientEffectsPacket(buf.readUUID(), buf.readBoolean(), buf.readBoolean());
    }

    public static void handle(SyncAmbientEffectsPacket msg, Supplier<NetworkEvent.Context> ctx) {
        NetworkEvent.Context context = ctx.get();
        if (context.getDirection() != NetworkEvent.Direction.PLAY_TO_CLIENT) {
            context.setPacketHandled(true);
            return;
        }
        context.enqueueWork(() -> ClientPacketDispatcher.syncAmbientEffects(msg.playerUUID,
                msg.elfNatureActive, msg.orcSleepActive));
        context.setPacketHandled(true);
    }
}





