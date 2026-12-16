package net.simpleraces.network;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.IEventBus;
import net.simpleraces.compat.neoforge.network.NetworkRegistry;
import net.simpleraces.compat.neoforge.network.simple.SimpleChannel;

public class ModMessages {
	private static final String PROTOCOL_VERSION = "7";
	private static int id = 0;
	public static SimpleChannel INSTANCE;

	private static int nextId() {
		return id++;
	}

	public static void register(IEventBus modBus) {
		INSTANCE = NetworkRegistry.newSimpleChannel(
				ResourceLocation.fromNamespaceAndPath("simpleraces", "main"),
				() -> PROTOCOL_VERSION,
				PROTOCOL_VERSION::equals,
				PROTOCOL_VERSION::equals
		);

		INSTANCE.registerServerboundMessage(nextId(), OpenSelectMessage.class, OpenSelectMessage::buffer, OpenSelectMessage::new, OpenSelectMessage::handler);
		INSTANCE.registerClientboundMessage(nextId(), SyncHeatPacket.class, SyncHeatPacket::encode, SyncHeatPacket::decode, SyncHeatPacket::handle);
		INSTANCE.registerClientboundMessage(nextId(), SyncWerewolfPacket.class, SyncWerewolfPacket::encode, SyncWerewolfPacket::decode, SyncWerewolfPacket::handle);
		INSTANCE.registerClientboundMessage(nextId(), SimpleracesModVariables.PlayerVariablesSyncMessage.class, SimpleracesModVariables.PlayerVariablesSyncMessage::buffer,
				SimpleracesModVariables.PlayerVariablesSyncMessage::new, SimpleracesModVariables.PlayerVariablesSyncMessage::handler);
		INSTANCE.registerClientboundMessage(nextId(), SyncFairyFlightPacket.class, SyncFairyFlightPacket::encode, SyncFairyFlightPacket::decode, SyncFairyFlightPacket::handle);
		INSTANCE.registerClientboundMessage(nextId(), SyncAmbientEffectsPacket.class, SyncAmbientEffectsPacket::encode, SyncAmbientEffectsPacket::decode, SyncAmbientEffectsPacket::handle);
		INSTANCE.registerClientboundMessage(nextId(), SyncGargoyleStancePacket.class, SyncGargoyleStancePacket::encode, SyncGargoyleStancePacket::decode, SyncGargoyleStancePacket::handle);
		INSTANCE.registerServerboundMessage(nextId(), StartGargoyleGlidePacket.class, StartGargoyleGlidePacket::encode, StartGargoyleGlidePacket::decode, StartGargoyleGlidePacket::handle);
		INSTANCE.registerClientboundMessage(nextId(), StopEatingPacket.class, StopEatingPacket::encode, StopEatingPacket::decode, StopEatingPacket::handle);
		INSTANCE.registerClientboundMessage(nextId(), OpenRaceSelectionMessage.class, OpenRaceSelectionMessage::buffer, OpenRaceSelectionMessage::new, OpenRaceSelectionMessage::handler);
		INSTANCE.registerServerboundMessage(nextId(), SelectRacePayload.class, SelectRacePayload::buffer, SelectRacePayload::new, SelectRacePayload::handler);
		INSTANCE.registerServerboundMessage(nextId(), CloseRaceSelectionMessage.class, CloseRaceSelectionMessage::buffer, CloseRaceSelectionMessage::new, CloseRaceSelectionMessage::handler);
		INSTANCE.registerClientboundMessage(nextId(), RaceSelectionResultMessage.class, RaceSelectionResultMessage::buffer, RaceSelectionResultMessage::new, RaceSelectionResultMessage::handler);
		INSTANCE.registerClientboundMessage(nextId(), StoreRaceHandoffMessage.class, StoreRaceHandoffMessage::buffer, StoreRaceHandoffMessage::new, StoreRaceHandoffMessage::handler);
		INSTANCE.registerClientboundMessage(nextId(), RequestRaceHandoffMessage.class, RequestRaceHandoffMessage::buffer, RequestRaceHandoffMessage::new, RequestRaceHandoffMessage::handler);
		INSTANCE.registerServerboundMessage(nextId(), RaceHandoffClaimMessage.class, RaceHandoffClaimMessage::buffer, RaceHandoffClaimMessage::new, RaceHandoffClaimMessage::handler);
		INSTANCE.registerClientboundMessage(nextId(), ClearRaceHandoffMessage.class, ClearRaceHandoffMessage::buffer, ClearRaceHandoffMessage::new, ClearRaceHandoffMessage::handler);
		INSTANCE.registerServerboundMessage(nextId(), SetRaceSkinPreferenceMessage.class, SetRaceSkinPreferenceMessage::buffer, SetRaceSkinPreferenceMessage::new, SetRaceSkinPreferenceMessage::handler);
		INSTANCE.registerClientboundMessage(nextId(), SyncSeleniteStatePacket.class, SyncSeleniteStatePacket::encode, SyncSeleniteStatePacket::decode, SyncSeleniteStatePacket::handle);
		INSTANCE.registerServerboundMessage(nextId(), CyclopsAimPacket.class, CyclopsAimPacket::encode, CyclopsAimPacket::decode, CyclopsAimPacket::handle);
		INSTANCE.registerClientboundMessage(nextId(), SyncCyclopsFocusPacket.class, SyncCyclopsFocusPacket::encode, SyncCyclopsFocusPacket::decode, SyncCyclopsFocusPacket::handle);
		INSTANCE.register(modBus);
	}

	public static void sendToPlayer(ServerPlayer player, Object message) {
		INSTANCE.sendToPlayer(player, message);
	}

	public static void sendToDimension(ServerLevel level, Object message) {
		INSTANCE.sendToDimension(level, message);
	}
}




