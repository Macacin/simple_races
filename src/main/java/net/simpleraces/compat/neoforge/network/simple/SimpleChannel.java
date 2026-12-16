package net.simpleraces.compat.neoforge.network.simple;

import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.handling.DirectionalPayloadHandler;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import net.simpleraces.compat.neoforge.network.NetworkEvent;

import javax.annotation.Nullable;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.BiConsumer;
import java.util.function.Function;
import java.util.function.Supplier;

public class SimpleChannel {
	private static final byte[] EMPTY_BYTES = new byte[0];
	private static final int MAX_RETAINED_SCRATCH_CAPACITY = 65536;
	private static final ThreadLocal<SendScratch> SEND_SCRATCH = ThreadLocal.withInitial(SendScratch::new);

	private final ResourceLocation name;
	private final String protocolVersion;
	private final CustomPacketPayload.Type<CompatPayload> payloadType;
	private final StreamCodec<RegistryFriendlyByteBuf, CompatPayload> payloadCodec;
	private final Map<Integer, Registration<?>> registrationsById = new ConcurrentHashMap<>();
	private final Map<Class<?>, Registration<?>> registrationsByClass = new ConcurrentHashMap<>();
	private boolean registered;

	public SimpleChannel(ResourceLocation name, String protocolVersion) {
		this.name = Objects.requireNonNull(name, "name");
		this.protocolVersion = Objects.requireNonNull(protocolVersion, "protocolVersion");
		this.payloadType = new CustomPacketPayload.Type<>(
				ResourceLocation.fromNamespaceAndPath(name.getNamespace(), name.getPath() + "_compat")
		);
		this.payloadCodec = createPayloadCodec(this.payloadType, this.registrationsById);
	}

	public <T> void registerMessage(int id, Class<T> type, BiConsumer<T, FriendlyByteBuf> encoder, Function<FriendlyByteBuf, T> decoder,
	                                BiConsumer<T, Supplier<NetworkEvent.Context>> handler) {
		registerMessage(id, type, encoder, decoder, handler, MessageDirection.BIDIRECTIONAL);
	}

	public <T> void registerClientboundMessage(int id, Class<T> type, BiConsumer<T, FriendlyByteBuf> encoder,
	                                         Function<FriendlyByteBuf, T> decoder,
	                                         BiConsumer<T, Supplier<NetworkEvent.Context>> handler) {
		registerMessage(id, type, encoder, decoder, handler, MessageDirection.CLIENTBOUND);
	}

	public <T> void registerServerboundMessage(int id, Class<T> type, BiConsumer<T, FriendlyByteBuf> encoder,
	                                         Function<FriendlyByteBuf, T> decoder,
	                                         BiConsumer<T, Supplier<NetworkEvent.Context>> handler) {
		registerMessage(id, type, encoder, decoder, handler, MessageDirection.SERVERBOUND);
	}

	private <T> void registerMessage(int id, Class<T> type, BiConsumer<T, FriendlyByteBuf> encoder,
	                               Function<FriendlyByteBuf, T> decoder,
	                               BiConsumer<T, Supplier<NetworkEvent.Context>> handler,
	                               MessageDirection direction) {
		Registration<T> registration = new Registration<>(id, type, encoder, decoder, handler, direction);
		registrationsById.put(id, registration);
		registrationsByClass.put(type, registration);
	}

	public void register(IEventBus modBus) {
		if (registered) {
			return;
		}
		registered = true;
		modBus.addListener(this::registerPayloads);
	}

	public void sendToServer(Object message) {
		PacketDistributor.sendToServer(toPayload(message));
	}

	public void sendToPlayer(ServerPlayer player, Object message) {
		PacketDistributor.sendToPlayer(player, toPayload(message));
	}

	public void sendToDimension(ServerLevel level, Object message) {
		PacketDistributor.sendToPlayersInDimension(level, toPayload(message));
	}

	private void registerPayloads(RegisterPayloadHandlersEvent event) {
		event.registrar(protocolVersion).playBidirectional(payloadType, payloadCodec,
				new DirectionalPayloadHandler<>(this::handleClientbound, this::handleServerbound));
	}

	private void handleClientbound(CompatPayload payload, IPayloadContext context) {
		handlePayload(payload, context, MessageDirection.CLIENTBOUND);
	}

	private void handleServerbound(CompatPayload payload, IPayloadContext context) {
		handlePayload(payload, context, MessageDirection.SERVERBOUND);
	}

	@SuppressWarnings("unchecked")
	void handlePayload(CompatPayload payload, IPayloadContext context, MessageDirection receivedDirection) {
		Registration<Object> registration = (Registration<Object>) registrationsById.get(payload.messageId());
		if (registration == null || !registration.direction().accepts(receivedDirection)) {
			return;
		}

		Object message = payload.hasDecodedMessage()
				? payload.decodedMessage()
				: registration.decoder().apply(new FriendlyByteBuf(Unpooled.wrappedBuffer(payload.data())));
		registration.handler().accept(message, () -> new NetworkEvent.Context(context));
	}

	StreamCodec<RegistryFriendlyByteBuf, CompatPayload> payloadCodec() {
		return payloadCodec;
	}

	@SuppressWarnings("unchecked")
	CompatPayload toPayload(Object message) {
		Objects.requireNonNull(message, "message");
		Registration<Object> registration = (Registration<Object>) registrationsByClass.get(message.getClass());
		if (registration == null) {
			throw new IllegalArgumentException("Message type is not registered: " + message.getClass().getName());
		}

		SendScratch scratch = SEND_SCRATCH.get();
		if (scratch.inUse) {
			ByteBuf raw = Unpooled.buffer(256);
			try {
				FriendlyByteBuf buffer = new FriendlyByteBuf(raw);
				registration.encoder().accept(message, buffer);
				int len = raw.readableBytes();
				byte[] data = len == 0 ? EMPTY_BYTES : new byte[len];
				if (len > 0) {
					raw.getBytes(0, data);
				}
				return new CompatPayload(payloadType, registration.id(), data, false, null);
			} finally {
				raw.release();
			}
		}

		scratch.inUse = true;
		try {
			scratch.raw.clear();
			registration.encoder().accept(message, scratch.friendly);
			int len = scratch.raw.readableBytes();
			byte[] data = len == 0 ? EMPTY_BYTES : new byte[len];
			if (len > 0) {
				scratch.raw.getBytes(0, data);
			}
			return new CompatPayload(payloadType, registration.id(), data, false, null);
		} finally {
			scratch.raw.clear();
			scratch.inUse = false;
			if (scratch.raw.capacity() > MAX_RETAINED_SCRATCH_CAPACITY) {
				scratch.raw.release();
				SEND_SCRATCH.remove();
			}
		}
	}

	private static StreamCodec<RegistryFriendlyByteBuf, CompatPayload> createPayloadCodec(
			CustomPacketPayload.Type<CompatPayload> payloadType,
			Map<Integer, Registration<?>> registrationsById) {
		Objects.requireNonNull(payloadType, "payloadType");
		Objects.requireNonNull(registrationsById, "registrationsById");

		return new StreamCodec<>() {
			@Override
			public CompatPayload decode(RegistryFriendlyByteBuf buffer) {
				int messageId = buffer.readVarInt();
				int len = buffer.readVarInt();
				if (len < 0 || len > buffer.readableBytes()) {
					throw new IllegalArgumentException("Invalid payload length " + len + " (readable=" + buffer.readableBytes() + ") for messageId=" + messageId);
				}
				Registration<?> registration = registrationsById.get(messageId);
				if (registration == null) {
					buffer.skipBytes(len);
					return new CompatPayload(payloadType, messageId, EMPTY_BYTES, false, null);
				}
				ByteBuf slice = buffer.readSlice(len);
				FriendlyByteBuf friendlySlice = new FriendlyByteBuf(slice);
				Object decoded = registration.decoder().apply(friendlySlice);
				return new CompatPayload(payloadType, messageId, EMPTY_BYTES, true, decoded);
			}

			@Override
			public void encode(RegistryFriendlyByteBuf buffer, CompatPayload payload) {
				buffer.writeVarInt(payload.messageId());
				buffer.writeByteArray(payload.data());
			}
		};
	}

	private static final class SendScratch {
		private final ByteBuf raw = Unpooled.buffer(256);
		private final FriendlyByteBuf friendly = new FriendlyByteBuf(raw);
		private boolean inUse;
	}

	private record Registration<T>(int id, Class<T> type, BiConsumer<T, FriendlyByteBuf> encoder, Function<FriendlyByteBuf, T> decoder,
	                               BiConsumer<T, Supplier<NetworkEvent.Context>> handler, MessageDirection direction) {
	}

	enum MessageDirection {
		CLIENTBOUND,
		SERVERBOUND,
		BIDIRECTIONAL;

		boolean accepts(MessageDirection receivedDirection) {
			return this == BIDIRECTIONAL || this == receivedDirection;
		}
	}

	static final class CompatPayload implements CustomPacketPayload {
		private final CustomPacketPayload.Type<CompatPayload> type;
		private final int messageId;
		private final byte[] data;
		private final boolean hasDecodedMessage;
		@Nullable
		private final Object decodedMessage;

		private CompatPayload(CustomPacketPayload.Type<CompatPayload> type, int messageId, byte[] data,
		                      boolean hasDecodedMessage, @Nullable Object decodedMessage) {
			this.type = Objects.requireNonNull(type, "type");
			this.messageId = messageId;
			this.data = Objects.requireNonNull(data, "data");
			this.hasDecodedMessage = hasDecodedMessage;
			this.decodedMessage = decodedMessage;
		}

		int messageId() {
			return messageId;
		}

		byte[] data() {
			return data;
		}

		boolean hasDecodedMessage() {
			return hasDecodedMessage;
		}

		@Nullable
		Object decodedMessage() {
			return decodedMessage;
		}

		@Override
		public CustomPacketPayload.Type<CompatPayload> type() {
			return type;
		}
	}
}
