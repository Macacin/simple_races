package net.simpleraces.network;

import net.minecraft.network.FriendlyByteBuf;
import net.simpleraces.compat.neoforge.network.NetworkEvent;

import java.util.UUID;
import java.util.function.Supplier;

public class SyncHeatPacket {
    private final UUID playerUUID;
    private final int heat;
    private final int maxHeat;
    private final boolean overheated;

    private final int overheatTicks;
    private final int maxOverheatTicks;
    private final int waterExposureTicks;
    private final int maxWaterExposureTicks;

    public SyncHeatPacket(UUID playerUUID, int heat, int maxHeat, boolean overheated,
                          int overheatTicks, int maxOverheatTicks,
                          int waterExposureTicks, int maxWaterExposureTicks) {
        this.playerUUID = playerUUID;
        this.heat = heat;
        this.maxHeat = maxHeat;
        this.overheated = overheated;
        this.overheatTicks = overheatTicks;
        this.maxOverheatTicks = maxOverheatTicks;
        this.waterExposureTicks = waterExposureTicks;
        this.maxWaterExposureTicks = maxWaterExposureTicks;
    }

    public static void encode(SyncHeatPacket packet, FriendlyByteBuf buf) {
        buf.writeUUID(packet.playerUUID);
        buf.writeInt(packet.heat);
        buf.writeInt(packet.maxHeat);
        buf.writeBoolean(packet.overheated);

        buf.writeInt(packet.overheatTicks);
        buf.writeInt(packet.maxOverheatTicks);
        buf.writeInt(packet.waterExposureTicks);
        buf.writeInt(packet.maxWaterExposureTicks);
    }

    public static SyncHeatPacket decode(FriendlyByteBuf buf) {
        UUID uuid = buf.readUUID();
        int heat = buf.readInt();
        int maxHeat = buf.readInt();
        boolean overheated = buf.readBoolean();

        int overheatTicks = buf.readInt();
        int maxOverheatTicks = buf.readInt();
        int waterExposureTicks = buf.readInt();
        int maxWaterExposureTicks = buf.readInt();

        return new SyncHeatPacket(uuid, heat, maxHeat, overheated, overheatTicks, maxOverheatTicks,
                waterExposureTicks, maxWaterExposureTicks);
    }

    public static void handle(SyncHeatPacket packet, Supplier<NetworkEvent.Context> ctx) {
        NetworkEvent.Context context = ctx.get();
        if (context.getDirection() != NetworkEvent.Direction.PLAY_TO_CLIENT) {
            context.setPacketHandled(true);
            return;
        }
        context.enqueueWork(() -> ClientPacketDispatcher.syncHeat(packet.playerUUID, packet.heat,
                packet.maxHeat, packet.overheated, packet.overheatTicks, packet.maxOverheatTicks,
                packet.waterExposureTicks, packet.maxWaterExposureTicks));
        context.setPacketHandled(true);
    }
}





