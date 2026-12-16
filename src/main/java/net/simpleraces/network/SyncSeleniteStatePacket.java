package net.simpleraces.network;

import net.minecraft.network.FriendlyByteBuf;
import net.simpleraces.compat.neoforge.network.NetworkEvent;

import java.util.UUID;
import java.util.function.Supplier;

public final class SyncSeleniteStatePacket {
    private final UUID playerId;
    private final boolean nearStar;
    private final int activeStars;
    private final int ticksToNextStar;
    private final int maxIntervalTicks;

    public SyncSeleniteStatePacket(UUID playerId, boolean nearStar, int activeStars,
                                   int ticksToNextStar, int maxIntervalTicks) {
        this.playerId = playerId;
        this.nearStar = nearStar;
        this.activeStars = activeStars;
        this.ticksToNextStar = ticksToNextStar;
        this.maxIntervalTicks = Math.max(1, maxIntervalTicks);
    }

    public static void encode(SyncSeleniteStatePacket msg, FriendlyByteBuf buf) {
        buf.writeUUID(msg.playerId);
        buf.writeBoolean(msg.nearStar);
        buf.writeVarInt(msg.activeStars);
        buf.writeVarInt(msg.ticksToNextStar);
        buf.writeVarInt(msg.maxIntervalTicks);
    }

    public static SyncSeleniteStatePacket decode(FriendlyByteBuf buf) {
        return new SyncSeleniteStatePacket(
                buf.readUUID(),
                buf.readBoolean(),
                buf.readVarInt(),
                buf.readVarInt(),
                buf.readVarInt()
        );
    }

    public static void handle(SyncSeleniteStatePacket msg, Supplier<NetworkEvent.Context> ctx) {
        NetworkEvent.Context context = ctx.get();
        if (context.getDirection() != NetworkEvent.Direction.PLAY_TO_CLIENT) {
            context.setPacketHandled(true);
            return;
        }
        context.enqueueWork(() -> ClientPacketDispatcher.syncSelenite(
                msg.playerId, msg.nearStar, msg.activeStars, msg.ticksToNextStar, msg.maxIntervalTicks));
        context.setPacketHandled(true);
    }
}
