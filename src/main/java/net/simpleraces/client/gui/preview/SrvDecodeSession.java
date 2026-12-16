package net.simpleraces.client.gui.preview;

import net.simpleraces.shadow.jcodec.codecs.h264.H264Decoder;
import net.simpleraces.shadow.jcodec.codecs.h264.io.model.Frame;

import java.io.IOException;
import java.lang.management.ManagementFactory;
import java.lang.management.ThreadMXBean;
import java.lang.reflect.Field;
import java.nio.ByteBuffer;
import java.util.concurrent.ExecutorService;

/**
 * Sequential H.264 decoding of one {@link SrvStream} with the relocated JCodec 0.2.5 decoder (pure Java).
 *
 * <p>Rules that keep JCodec 0.2.5 correct on our streams:
 * <ul>
 *     <li>A fresh {@link H264Decoder} is created at every keyframe (one decoder per GOP): reusing an instance across
 *     an IDR corrupts frames.</li>
 *     <li>Each access unit is copied into a private scratch buffer before decoding, because JCodec removes
 *     emulation-prevention bytes <em>in place</em>; decoding straight from the shared stream bytes would corrupt
 *     the cached stream for the next loop or seek.</li>
 *     <li>The decoder constructor creates a fixed thread pool that only receives work for multi-slice frames (never
 *     the case for our single-slice streams). Discarded decoders get that pool shut down so no thread can leak.</li>
 *     <li>JCodec can loop forever on damaged input (no exception, no interrupt check). Every frame records when and on
 *     which thread it started, so another thread can tell a hung decoder from a slow one ({@link #isHung}).</li>
 * </ul>
 *
 * <p>Not thread-safe: one session is driven by one thread at a time. All buffers are allocated once per session;
 * decoding a frame allocates nothing in this class (JCodec allocates internally).
 */
public final class SrvDecodeSession implements AutoCloseable {
    /** CPU time one frame may take before the decoder counts as hung (a 720p frame takes 10-120 ms, cold JIT included). */
    public static final long HUNG_FRAME_CPU_NANOS = 2_000_000_000L;
    /** Wall-clock limit used instead where thread CPU time cannot be measured. */
    public static final long HUNG_FRAME_WALL_NANOS = 8_000_000_000L;
    private static final Field DECODER_POOL_FIELD = findDecoderPoolField();
    private static final ThreadMXBean THREADS = findThreadBean();

    private final SrvStream stream;
    private final byte[][] planes;
    private final byte[] auScratch;
    private final ByteBuffer auBuffer;
    private final int[] colorScratch;
    private H264Decoder decoder;
    private int lastDecoded = -1;
    private int decodersCreated;
    private boolean closed;
    // Progress of the frame inside the decoder, read by other threads (isHung). frameStartNanos is written last.
    private volatile Thread decodingThread;
    private volatile int decodingFrame = -1;
    private volatile long frameStartCpuNanos = -1L;
    private volatile long frameStartNanos; // 0 while no frame is inside the decoder

    public SrvDecodeSession(SrvStream stream) {
        this.stream = stream;
        int alignedW = align16(stream.width());
        int alignedH = align16(stream.height());
        int lumaSize = alignedW * (alignedH + 16);
        this.planes = new byte[][]{new byte[lumaSize], new byte[lumaSize / 4], new byte[lumaSize / 4]};
        // Small tail padding: some bitstream readers peek a few bytes past the end of a NAL unit.
        this.auScratch = new byte[stream.maxAuSize() + 64];
        this.auBuffer = ByteBuffer.wrap(auScratch);
        this.colorScratch = new int[Bt709.scratchSize(stream.width())];
    }

    private static int align16(int v) {
        return (v + 15) & ~15;
    }

    private static Field findDecoderPoolField() {
        try {
            Field field = H264Decoder.class.getDeclaredField("tp");
            field.setAccessible(true);
            return field;
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static ThreadMXBean findThreadBean() {
        try {
            ThreadMXBean bean = ManagementFactory.getThreadMXBean();
            return bean.isThreadCpuTimeSupported() && bean.isThreadCpuTimeEnabled() ? bean : null;
        } catch (Throwable ignored) {
            return null; // hang detection falls back to wall-clock time
        }
    }

    /** Whether discarded decoders can have their (normally unused) internal thread pool shut down. */
    public static boolean canShutDownDecoderPools() {
        return DECODER_POOL_FIELD != null;
    }

    public SrvStream stream() {
        return stream;
    }

    /** Index of the last frame decoded by the current decoder, or -1. */
    public int lastDecoded() {
        return lastDecoded;
    }

    public int decodersCreated() {
        return decodersCreated;
    }

    /** True if {@code frame} can be decoded next without going back to its keyframe. */
    public boolean canDecodeDirectly(int frame) {
        return stream.isKeyframe(frame) || (decoder != null && frame == lastDecoded + 1);
    }

    /**
     * Decodes {@code frame}, which must be a keyframe or directly follow the previously decoded frame.
     *
     * @param out destination for {@code width * height} RGBA pixels (see {@link Bt709}), or {@code null} to decode
     *            a reference frame without colour conversion
     */
    public void decode(int frame, int[] out) throws IOException {
        if (closed) {
            throw new IOException("decode session closed");
        }
        if (frame < 0 || frame >= stream.frameCount()) {
            throw new IOException("frame " + frame + " outside the stream");
        }
        if (stream.isKeyframe(frame)) {
            disposeDecoder();
            decoder = new H264Decoder();
            decodersCreated++;
        } else if (decoder == null || frame != lastDecoded + 1) {
            throw new IOException("frame " + frame + " is not reachable from frame " + lastDecoded + " without a keyframe");
        }
        if (out != null && out.length < stream.width() * stream.height()) {
            throw new IllegalArgumentException("output buffer too small");
        }

        int size = stream.auSize(frame);
        System.arraycopy(stream.data(), stream.auOffset(frame), auScratch, 0, size);
        auBuffer.clear();
        auBuffer.limit(size);

        Frame picture;
        decodingThread = Thread.currentThread();
        decodingFrame = frame;
        frameStartCpuNanos = THREADS != null ? THREADS.getCurrentThreadCpuTime() : -1L;
        frameStartNanos = System.nanoTime() | 1L; // never 0, which means idle
        try {
            picture = decoder.decodeFrame(auBuffer, planes);
        } catch (RuntimeException | StackOverflowError ex) {
            lastDecoded = -1;
            disposeDecoder();
            throw new IOException("H.264 decoding failed at frame " + frame, ex);
        } finally {
            frameStartNanos = 0L;
        }
        if (picture == null) {
            lastDecoded = -1;
            disposeDecoder();
            throw new IOException("H.264 decoder produced no picture for frame " + frame);
        }
        lastDecoded = frame;
        if (out != null) {
            convert(picture, out);
        }
    }

    /**
     * Decodes up to {@code target} (continuing the current GOP when possible, otherwise starting at the keyframe at
     * or before it) and converts only the target frame into {@code out}.
     *
     * @return number of frames decoded
     */
    public int decodeTo(int target, int[] out) throws IOException {
        int start;
        if (decoder != null && lastDecoded >= 0 && lastDecoded < target
                && stream.keyframeAtOrBefore(target) <= lastDecoded) {
            start = lastDecoded + 1;
        } else {
            start = stream.keyframeAtOrBefore(target);
        }
        int decoded = 0;
        for (int f = start; f <= target; f++) {
            decode(f, f == target ? out : null);
            decoded++;
        }
        return decoded;
    }

    private void convert(Frame picture, int[] out) throws IOException {
        int w = stream.width();
        int h = stream.height();
        if (picture.getCroppedWidth() < w || picture.getCroppedHeight() < h) {
            throw new IOException("decoded picture " + picture.getCroppedWidth() + "x" + picture.getCroppedHeight()
                    + " is smaller than the stream header " + w + "x" + h);
        }
        int yStride = picture.getPlaneWidth(0);
        int cStride = picture.getPlaneWidth(1);
        int startX = picture.getStartX();
        int startY = picture.getStartY();
        Bt709.toRgba(picture.getPlaneData(0), startY * yStride + startX, yStride,
                picture.getPlaneData(1), picture.getPlaneData(2), (startY >> 1) * cStride + (startX >> 1), cStride,
                w, h, out, 0, w, colorScratch);
    }

    /**
     * Whether the frame inside the decoder right now has used far more CPU time than any real frame needs
     * ({@link #HUNG_FRAME_CPU_NANOS}; without thread CPU time, {@link #HUNG_FRAME_WALL_NANOS} of wall time). Such a
     * call never returns. CPU time is used so that GC pauses, sleep or a starved thread do not count. Any thread.
     */
    public boolean isHung(long nowNanos) {
        long started = frameStartNanos;
        if (started == 0L || nowNanos - started < HUNG_FRAME_CPU_NANOS) {
            return false;
        }
        long cpuStart = frameStartCpuNanos;
        Thread thread = decodingThread;
        boolean hung;
        if (cpuStart >= 0L && thread != null) {
            long cpu = THREADS.getThreadCpuTime(thread.threadId());
            hung = cpu >= 0L && cpu - cpuStart >= HUNG_FRAME_CPU_NANOS;
        } else {
            hung = nowNanos - started >= HUNG_FRAME_WALL_NANOS;
        }
        return hung && frameStartNanos == started; // still the same frame
    }

    /** The thread that last entered the decoder (for diagnostics after {@link #isHung}). */
    public Thread decodingThread() {
        return decodingThread;
    }

    /** The frame that last entered the decoder, or -1. */
    public int decodingFrame() {
        return decodingFrame;
    }

    /** Drops the current decoder; the next decode must start at a keyframe. */
    public void reset() {
        disposeDecoder();
        lastDecoded = -1;
    }

    private void disposeDecoder() {
        H264Decoder old = decoder;
        decoder = null;
        if (old != null && DECODER_POOL_FIELD != null) {
            try {
                Object pool = DECODER_POOL_FIELD.get(old);
                if (pool instanceof ExecutorService executor) {
                    executor.shutdownNow();
                }
            } catch (Throwable ignored) {
                // Best effort: with single-slice streams the pool never starts a thread.
            }
        }
    }

    @Override
    public void close() {
        closed = true;
        reset();
    }
}
