package net.simpleraces.network;

import net.minecraft.network.FriendlyByteBuf;
import net.simpleraces.compat.neoforge.network.NetworkEvent;

import java.util.UUID;
import java.util.function.Supplier;

/** Server-to-client synchronization for Cyclops One-Eyed Focus progress and target lock. */
public final class SyncCyclopsFocusPacket {
    private final UUID playerId;
    private final int focusTicks;
    private final int maxFocusTicks;
    private final boolean focused;
    private final int lockedTargetId;

    public SyncCyclopsFocusPacket(UUID playerId, int focusTicks, int maxFocusTicks,
                                  boolean focused, int lockedTargetId) {
        this.playerId = playerId;
        this.focusTicks = focusTicks;
        this.maxFocusTicks = Math.max(1, maxFocusTicks);
        this.focused = focused;
        this.lockedTargetId = lockedTargetId;
    }

    public static void encode(SyncCyclopsFocusPacket msg, FriendlyByteBuf buf) {
        buf.writeUUID(msg.playerId);
        buf.writeVarInt(msg.focusTicks);
        buf.writeVarInt(msg.maxFocusTicks);
        buf.writeBoolean(msg.focused);
        buf.writeVarInt(msg.lockedTargetId);
    }

    public static SyncCyclopsFocusPacket decode(FriendlyByteBuf buf) {
        return new SyncCyclopsFocusPacket(
                buf.readUUID(),
                buf.readVarInt(),
                buf.readVarInt(),
                buf.readBoolean(),
                buf.readVarInt()
        );
    }

    public static void handle(SyncCyclopsFocusPacket msg, Supplier<NetworkEvent.Context> ctx) {
        NetworkEvent.Context context = ctx.get();
        if (context.getDirection() != NetworkEvent.Direction.PLAY_TO_CLIENT) {
            context.setPacketHandled(true);
            return;
        }
        context.enqueueWork(() -> ClientPacketDispatcher.syncCyclopsFocus(
                msg.playerId, msg.focusTicks, msg.maxFocusTicks, msg.focused, msg.lockedTargetId));
        context.setPacketHandled(true);
    }
}
