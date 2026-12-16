package net.simpleraces.network;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.simpleraces.compat.neoforge.network.NetworkEvent;
import net.simpleraces.procedures.race.CyclopsRaceMechanics;

import java.util.function.Supplier;

/** Client-to-server aim state packet for Cyclops One-Eyed Focus (especially charged crossbow hold-to-aim). */
public final class CyclopsAimPacket {
    private final boolean aiming;
    private final boolean releaseCrossbow;
    private final boolean offhand;

    public CyclopsAimPacket(boolean aiming, boolean releaseCrossbow, InteractionHand hand) {
        this(aiming, releaseCrossbow, hand == InteractionHand.OFF_HAND);
    }

    private CyclopsAimPacket(boolean aiming, boolean releaseCrossbow, boolean offhand) {
        this.aiming = aiming;
        this.releaseCrossbow = releaseCrossbow;
        this.offhand = offhand;
    }

    public static void encode(CyclopsAimPacket msg, FriendlyByteBuf buf) {
        buf.writeBoolean(msg.aiming);
        buf.writeBoolean(msg.releaseCrossbow);
        buf.writeBoolean(msg.offhand);
    }

    public static CyclopsAimPacket decode(FriendlyByteBuf buf) {
        return new CyclopsAimPacket(buf.readBoolean(), buf.readBoolean(), buf.readBoolean());
    }

    public static void handle(CyclopsAimPacket msg, Supplier<NetworkEvent.Context> ctx) {
        NetworkEvent.Context context = ctx.get();
        if (context.getDirection() != NetworkEvent.Direction.PLAY_TO_SERVER) {
            context.setPacketHandled(true);
            return;
        }
        context.enqueueWork(() -> {
            if (context.getSender() instanceof ServerPlayer player) {
                InteractionHand hand = msg.offhand ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND;
                CyclopsRaceMechanics.handleClientAimPacket(player, msg.aiming, msg.releaseCrossbow, hand);
            }
        });
        context.setPacketHandled(true);
    }
}
