package net.simpleraces.network;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.simpleraces.compat.neoforge.network.NetworkEvent;

import java.util.function.Supplier;

/** C2S toggle for whether the player keeps their race's skin in-world. */
public record SetRaceSkinPreferenceMessage(boolean keepRaceSkin) {
    public SetRaceSkinPreferenceMessage(FriendlyByteBuf buffer) {
        this(buffer.readBoolean());
    }

    public static void buffer(SetRaceSkinPreferenceMessage message, FriendlyByteBuf buffer) {
        buffer.writeBoolean(message.keepRaceSkin);
    }

    public static void handler(SetRaceSkinPreferenceMessage message, Supplier<NetworkEvent.Context> contextSupplier) {
        NetworkEvent.Context context = contextSupplier.get();
        if (context.getDirection() != NetworkEvent.Direction.PLAY_TO_SERVER) {
            context.setPacketHandled(true);
            return;
        }
        context.enqueueWork(() -> {
            ServerPlayer player = context.getSender();
            if (player == null) return;
            SimpleracesModVariables.PlayerVariables vars = SimpleracesModVariables.getPlayerVariables(player);
            if (vars.keepRaceSkin != message.keepRaceSkin) {
                vars.keepRaceSkin = message.keepRaceSkin;
                vars.syncPlayerVariables(player);
            }
        });
        context.setPacketHandled(true);
    }
}
