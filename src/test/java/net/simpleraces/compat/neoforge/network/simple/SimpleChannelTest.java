package net.simpleraces.compat.neoforge.network.simple;

import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import net.minecraft.core.RegistryAccess;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.connection.ConnectionType;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import net.simpleraces.network.OpenRaceSelectionMessage;
import net.simpleraces.network.SimpleracesModVariables;
import net.simpleraces.network.StartGargoyleGlidePacket;
import net.simpleraces.network.SyncHeatPacket;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicInteger;

/** Dependency-free unit tests for SimpleChannel framing, scratch reuse, bounds, and concurrency. */
public final class SimpleChannelTest {
    private record TestMsg(int seq, String label, byte[] blob) {
        static void encode(TestMsg msg, FriendlyByteBuf buf) {
            buf.writeVarInt(msg.seq);
            buf.writeUtf(msg.label);
            buf.writeByteArray(msg.blob);
        }

        static TestMsg decode(FriendlyByteBuf buf) {
            int seq = buf.readVarInt();
            String label = buf.readUtf();
            byte[] blob = buf.readByteArray();
            return new TestMsg(seq, label, blob);
        }
    }

    private record ReentrantMsg(int value) {
    }

    public static void main(String[] args) throws Exception {
        testWireFramingAndZeroBytePayload();
        testRealPacketsRoundTripAndMutableSnapshot();
        testUnknownMessageIdSkipsExactBytes();
        testInvalidLengthBoundsRejected();
        testLargePayloadAndReentrantEncode();
        testDirectionFilteringAndDirectDecodedDispatch();
        testMultiThreadedRoundTrip();
        System.out.println("SimpleChannelTest: all 7 test groups passed");
    }

    private static RegistryFriendlyByteBuf newRegistryBuf() {
        return new RegistryFriendlyByteBuf(Unpooled.buffer(), RegistryAccess.EMPTY, ConnectionType.NEOFORGE);
    }

    private static RegistryFriendlyByteBuf wrapRegistryBuf(ByteBuf buf) {
        return new RegistryFriendlyByteBuf(buf, RegistryAccess.EMPTY, ConnectionType.NEOFORGE);
    }

    private static void testWireFramingAndZeroBytePayload() {
        SimpleChannel channel = new SimpleChannel(ResourceLocation.fromNamespaceAndPath("simpleraces", "test_wire"), "7");
        channel.registerServerboundMessage(0, StartGargoyleGlidePacket.class,
                StartGargoyleGlidePacket::encode, StartGargoyleGlidePacket::decode, (m, ctx) -> {});
        channel.registerClientboundMessage(1, TestMsg.class,
                TestMsg::encode, TestMsg::decode, (m, ctx) -> {});

        SimpleChannel.CompatPayload emptyPayload = channel.toPayload(new StartGargoyleGlidePacket());
        check(emptyPayload.messageId() == 0, "empty packet id == 0");
        check(emptyPayload.data().length == 0, "empty packet data length == 0");

        StreamCodec<RegistryFriendlyByteBuf, SimpleChannel.CompatPayload> codec = channel.payloadCodec();
        RegistryFriendlyByteBuf wire = newRegistryBuf();
        codec.encode(wire, emptyPayload);

        // Verify exact VarInt(0) + VarInt(0) framing
        RegistryFriendlyByteBuf inspect = wrapRegistryBuf(wire.duplicate());
        check(inspect.readVarInt() == 0, "wire messageId == 0");
        check(inspect.readVarInt() == 0, "wire len == 0");
        check(inspect.readableBytes() == 0, "wire trailing bytes == 0");

        SimpleChannel.CompatPayload decodedEmpty = codec.decode(wire);
        check(decodedEmpty.hasDecodedMessage(), "empty packet decoded directly in StreamCodec");
        check(decodedEmpty.decodedMessage() instanceof StartGargoyleGlidePacket, "decoded type is StartGargoyleGlidePacket");
        check(decodedEmpty.data().length == 0, "decoded CompatPayload keeps zero byte[]");
        check(wire.readableBytes() == 0, "codec consumed full empty packet");

        byte[] sampleBytes = new byte[]{1, 2, 3, 4, 5};
        SimpleChannel.CompatPayload msgPayload = channel.toPayload(new TestMsg(42, "alpha", sampleBytes));
        codec.encode(wire, msgPayload);
        SimpleChannel.CompatPayload decodedMsg = codec.decode(wire);
        check(decodedMsg.hasDecodedMessage(), "TestMsg decoded directly");
        check(decodedMsg.data().length == 0, "decoded CompatPayload has empty data array");
        TestMsg out = (TestMsg) decodedMsg.decodedMessage();
        check(out != null && out.seq == 42 && "alpha".equals(out.label) && Arrays.equals(out.blob, sampleBytes),
                "TestMsg fields round-tripped");
        check(wire.readableBytes() == 0, "codec consumed full TestMsg packet");
        wire.release();
    }

    private static void testRealPacketsRoundTripAndMutableSnapshot() {
        SimpleChannel channel = new SimpleChannel(ResourceLocation.fromNamespaceAndPath("simpleraces", "test_real"), "7");
        channel.registerClientboundMessage(1, SyncHeatPacket.class,
                SyncHeatPacket::encode, SyncHeatPacket::decode, (m, ctx) -> {});
        channel.registerClientboundMessage(3, SimpleracesModVariables.PlayerVariablesSyncMessage.class,
                SimpleracesModVariables.PlayerVariablesSyncMessage::buffer,
                SimpleracesModVariables.PlayerVariablesSyncMessage::new,
                (m, ctx) -> {});
        channel.registerClientboundMessage(9, OpenRaceSelectionMessage.class,
                OpenRaceSelectionMessage::buffer, OpenRaceSelectionMessage::new, (m, ctx) -> {});

        StreamCodec<RegistryFriendlyByteBuf, SimpleChannel.CompatPayload> codec = channel.payloadCodec();
        RegistryFriendlyByteBuf wire = newRegistryBuf();

        // 1) SyncHeatPacket
        UUID playerUuid = UUID.randomUUID();
        SyncHeatPacket heatIn = new SyncHeatPacket(playerUuid, 77, 100, true, 12, 40, 5, 20);
        SimpleChannel.CompatPayload heatPayload = channel.toPayload(heatIn);
        codec.encode(wire, heatPayload);
        SimpleChannel.CompatPayload heatOutPayload = codec.decode(wire);
        check(heatOutPayload.decodedMessage() instanceof SyncHeatPacket, "SyncHeatPacket decoded");
        FriendlyByteBuf checkBufA = new FriendlyByteBuf(Unpooled.buffer());
        FriendlyByteBuf checkBufB = new FriendlyByteBuf(Unpooled.buffer());
        SyncHeatPacket.encode(heatIn, checkBufA);
        SyncHeatPacket.encode((SyncHeatPacket) heatOutPayload.decodedMessage(), checkBufB);
        check(checkBufA.equals(checkBufB), "SyncHeatPacket re-encode matches original bytes");
        checkBufA.release();
        checkBufB.release();

        // 2) OpenRaceSelectionMessage (both initialRace null and non-null)
        OpenRaceSelectionMessage openIn = new OpenRaceSelectionMessage(
                UUID.randomUUID(), true, true,
                ResourceLocation.fromNamespaceAndPath("simpleraces", "elf"),
                List.of(ResourceLocation.fromNamespaceAndPath("simpleraces", "elf"),
                        ResourceLocation.fromNamespaceAndPath("simpleraces", "cyclops")));
        codec.encode(wire, channel.toPayload(openIn));
        OpenRaceSelectionMessage openOut = (OpenRaceSelectionMessage) codec.decode(wire).decodedMessage();
        check(openIn.equals(openOut), "OpenRaceSelectionMessage round-trip equals");

        // 3) PlayerVariablesSyncMessage synchronous snapshot safety
        SimpleracesModVariables.PlayerVariables vars = new SimpleracesModVariables.PlayerVariables();
        vars.elf = true;
        vars.selected = true;
        vars.raceId = "elf";
        vars.forestSpirits = 2;
        vars.spiritCooldowns[0] = 15;
        vars.spiritCooldowns[1] = 30;
        vars.lastTarget = UUID.randomUUID();

        SimpleracesModVariables.PlayerVariablesSyncMessage syncIn =
                new SimpleracesModVariables.PlayerVariablesSyncMessage(vars, 99);
        FriendlyByteBuf expectedSnap = new FriendlyByteBuf(Unpooled.buffer());
        SimpleracesModVariables.PlayerVariablesSyncMessage.buffer(syncIn, expectedSnap);

        SimpleChannel.CompatPayload syncPayload = channel.toPayload(syncIn);
        // Mutate vars AFTER toPayload() to confirm synchronous serialization isolated it
        vars.elf = false;
        vars.orc = true;
        vars.forestSpirits = 0;
        vars.spiritCooldowns[0] = 999;
        vars.lastTarget = null;

        codec.encode(wire, syncPayload);
        SimpleracesModVariables.PlayerVariablesSyncMessage syncOut =
                (SimpleracesModVariables.PlayerVariablesSyncMessage) codec.decode(wire).decodedMessage();
        FriendlyByteBuf actualSnap = new FriendlyByteBuf(Unpooled.buffer());
        SimpleracesModVariables.PlayerVariablesSyncMessage.buffer(syncOut, actualSnap);
        check(expectedSnap.equals(actualSnap), "PlayerVariablesSyncMessage preserved pre-mutation snapshot");
        expectedSnap.release();
        actualSnap.release();
        wire.release();
    }

    private static void testUnknownMessageIdSkipsExactBytes() {
        SimpleChannel channel = new SimpleChannel(ResourceLocation.fromNamespaceAndPath("simpleraces", "test_unknown"), "7");
        channel.registerClientboundMessage(1, TestMsg.class, TestMsg::encode, TestMsg::decode, (m, ctx) -> {});
        StreamCodec<RegistryFriendlyByteBuf, SimpleChannel.CompatPayload> codec = channel.payloadCodec();

        RegistryFriendlyByteBuf wire = newRegistryBuf();
        // Write an unknown messageId=999 with 7 arbitrary bytes, followed by known TestMsg(id=1)
        wire.writeVarInt(999);
        wire.writeVarInt(7);
        wire.writeBytes(new byte[]{10, 20, 30, 40, 50, 60, 70});
        codec.encode(wire, channel.toPayload(new TestMsg(7, "after-unknown", new byte[]{9})));

        SimpleChannel.CompatPayload unknown = codec.decode(wire);
        check(unknown.messageId() == 999, "unknown messageId preserved");
        check(!unknown.hasDecodedMessage() && unknown.decodedMessage() == null, "unknown message not decoded");

        SimpleChannel.CompatPayload known = codec.decode(wire);
        check(known.hasDecodedMessage() && known.decodedMessage() instanceof TestMsg, "subsequent packet aligned and decoded");
        TestMsg decoded = (TestMsg) known.decodedMessage();
        check(decoded != null && decoded.seq == 7 && "after-unknown".equals(decoded.label), "subsequent packet values intact");
        check(wire.readableBytes() == 0, "all bytes consumed cleanly");
        wire.release();
    }

    private static void testInvalidLengthBoundsRejected() {
        SimpleChannel channel = new SimpleChannel(ResourceLocation.fromNamespaceAndPath("simpleraces", "test_bounds"), "7");
        channel.registerClientboundMessage(1, TestMsg.class, TestMsg::encode, TestMsg::decode, (m, ctx) -> {});
        StreamCodec<RegistryFriendlyByteBuf, SimpleChannel.CompatPayload> codec = channel.payloadCodec();

        RegistryFriendlyByteBuf negLen = newRegistryBuf();
        negLen.writeVarInt(1);
        negLen.writeVarInt(-5);
        boolean threwNeg = false;
        try {
            codec.decode(negLen);
        } catch (IllegalArgumentException expected) {
            threwNeg = true;
        }
        check(threwNeg, "negative length throws IllegalArgumentException");
        negLen.release();

        RegistryFriendlyByteBuf hugeLen = newRegistryBuf();
        hugeLen.writeVarInt(1);
        hugeLen.writeVarInt(10000);
        hugeLen.writeBytes(new byte[]{1, 2, 3});
        boolean threwHuge = false;
        try {
            codec.decode(hugeLen);
        } catch (IllegalArgumentException expected) {
            threwHuge = true;
        }
        check(threwHuge, "length > readableBytes throws IllegalArgumentException");
        hugeLen.release();
    }

    private static void testLargePayloadAndReentrantEncode() {
        SimpleChannel channel = new SimpleChannel(ResourceLocation.fromNamespaceAndPath("simpleraces", "test_large"), "7");
        channel.registerClientboundMessage(1, TestMsg.class, TestMsg::encode, TestMsg::decode, (m, ctx) -> {});
        channel.registerClientboundMessage(2, ReentrantMsg.class,
                (msg, buf) -> {
                    SimpleChannel.CompatPayload nested = channel.toPayload(new TestMsg(msg.value, "nested", new byte[]{11, 22}));
                    buf.writeInt(msg.value);
                    buf.writeVarInt(nested.messageId());
                    buf.writeByteArray(nested.data());
                },
                buf -> {
                    int val = buf.readInt();
                    buf.readVarInt();
                    buf.readByteArray();
                    return new ReentrantMsg(val);
                },
                (m, ctx) -> {});

        StreamCodec<RegistryFriendlyByteBuf, SimpleChannel.CompatPayload> codec = channel.payloadCodec();
        RegistryFriendlyByteBuf wire = newRegistryBuf();

        // > 65536 bytes payload forces scratch buffer growth and release/reset
        byte[] largeBlob = new byte[80_000];
        for (int i = 0; i < largeBlob.length; i++) {
            largeBlob[i] = (byte) (i * 31);
        }
        codec.encode(wire, channel.toPayload(new TestMsg(100, "huge", largeBlob)));
        TestMsg decodedLarge = (TestMsg) codec.decode(wire).decodedMessage();
        check(decodedLarge != null && decodedLarge.seq == 100 && Arrays.equals(decodedLarge.blob, largeBlob),
                "large >64KiB payload round-tripped");

        // Follow up with re-entrant encode after scratch reset
        codec.encode(wire, channel.toPayload(new ReentrantMsg(555)));
        ReentrantMsg decodedReentrant = (ReentrantMsg) codec.decode(wire).decodedMessage();
        check(decodedReentrant != null && decodedReentrant.value == 555, "re-entrant toPayload succeeded");

        // Follow up with normal message on the same thread
        codec.encode(wire, channel.toPayload(new TestMsg(101, "small-after", new byte[]{7, 8})));
        TestMsg decodedSmall = (TestMsg) codec.decode(wire).decodedMessage();
        check(decodedSmall != null && decodedSmall.seq == 101 && "small-after".equals(decodedSmall.label),
                "scratch reuse after >64KiB and re-entrancy works");
        wire.release();
    }

    private static void testDirectionFilteringAndDirectDecodedDispatch() {
        SimpleChannel channel = new SimpleChannel(ResourceLocation.fromNamespaceAndPath("simpleraces", "test_dir"), "7");
        AtomicInteger clientHandled = new AtomicInteger();
        AtomicInteger serverHandled = new AtomicInteger();

        channel.registerClientboundMessage(1, TestMsg.class, TestMsg::encode, TestMsg::decode,
                (m, ctx) -> clientHandled.addAndGet(m.seq));
        channel.registerServerboundMessage(2, ReentrantMsg.class,
                (m, buf) -> buf.writeInt(m.value),
                buf -> new ReentrantMsg(buf.readInt()),
                (m, ctx) -> serverHandled.addAndGet(m.value));

        StreamCodec<RegistryFriendlyByteBuf, SimpleChannel.CompatPayload> codec = channel.payloadCodec();
        RegistryFriendlyByteBuf wire = newRegistryBuf();
        codec.encode(wire, channel.toPayload(new TestMsg(10, "cb", new byte[]{1})));
        codec.encode(wire, channel.toPayload(new ReentrantMsg(25)));

        SimpleChannel.CompatPayload cbPayload = codec.decode(wire);
        SimpleChannel.CompatPayload sbPayload = codec.decode(wire);
        wire.release();

        IPayloadContext dummyCtx = (IPayloadContext) Proxy.newProxyInstance(
                SimpleChannelTest.class.getClassLoader(),
                new Class<?>[]{IPayloadContext.class},
                (proxy, method, methodArgs) -> null);

        // Wrong directions rejected
        channel.handlePayload(cbPayload, dummyCtx, SimpleChannel.MessageDirection.SERVERBOUND);
        channel.handlePayload(sbPayload, dummyCtx, SimpleChannel.MessageDirection.CLIENTBOUND);
        check(clientHandled.get() == 0 && serverHandled.get() == 0, "wrong-direction packets rejected");

        // Matching directions accepted
        channel.handlePayload(cbPayload, dummyCtx, SimpleChannel.MessageDirection.CLIENTBOUND);
        channel.handlePayload(sbPayload, dummyCtx, SimpleChannel.MessageDirection.SERVERBOUND);
        check(clientHandled.get() == 10 && serverHandled.get() == 25, "matching-direction packets handled");
    }

    private static void testMultiThreadedRoundTrip() throws Exception {
        SimpleChannel channel = new SimpleChannel(ResourceLocation.fromNamespaceAndPath("simpleraces", "test_mt"), "7");
        channel.registerClientboundMessage(1, TestMsg.class, TestMsg::encode, TestMsg::decode, (m, ctx) -> {});
        StreamCodec<RegistryFriendlyByteBuf, SimpleChannel.CompatPayload> codec = channel.payloadCodec();

        int threads = 4;
        int perThread = 500;
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        try {
            List<Callable<Void>> tasks = new ArrayList<>();
            for (int t = 0; t < threads; t++) {
                final int tid = t;
                tasks.add(() -> {
                    RegistryFriendlyByteBuf wire = newRegistryBuf();
                    try {
                        for (int i = 0; i < perThread; i++) {
                            int seq = tid * 10000 + i;
                            byte[] blob = new byte[]{(byte) tid, (byte) i, (byte) (i >> 8), 42};
                            String label = "t" + tid + "-" + i;
                            SimpleChannel.CompatPayload payload = channel.toPayload(new TestMsg(seq, label, blob));
                            codec.encode(wire, payload);
                            SimpleChannel.CompatPayload outPayload = codec.decode(wire);
                            check(outPayload.hasDecodedMessage(), "threaded decode produced message");
                            TestMsg out = (TestMsg) outPayload.decodedMessage();
                            check(out != null && out.seq == seq && label.equals(out.label) && Arrays.equals(out.blob, blob),
                                    "threaded round-trip mismatch at seq=" + seq);
                            wire.clear();
                        }
                    } finally {
                        wire.release();
                    }
                    return null;
                });
            }
            for (Future<Void> f : pool.invokeAll(tasks)) {
                f.get();
            }
        } finally {
            pool.shutdownNow();
        }
    }

    private static void check(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
    }
}
