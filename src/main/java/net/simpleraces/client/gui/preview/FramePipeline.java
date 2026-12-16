package net.simpleraces.client.gui.preview;

import java.io.IOException;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executor;
import java.util.concurrent.RejectedExecutionException;

/**
 * Background decoding of one {@link SrvStream} into a small ring of RGBA frames (pure Java).
 *
 * <p>Positions are {@link LoopMap} positions: they grow monotonically while playing and wrap through the loop range,
 * so the frame after {@code loop.end - 1} is {@code loop.start} again. Every seek starts a new <em>generation</em>;
 * frames of older generations are discarded.
 *
 * <p>Threading: the render thread calls {@link #seek}, {@link #setClock}, {@link #acquire} and {@link #release};
 * decoding runs as short tasks on a shared executor. A task decodes forward until the ring is full and then ends;
 * freeing a slot schedules the next task, so pool threads never block waiting for the consumer. At most one task
 * per pipeline runs at a time, and it alone touches the {@link SrvDecodeSession}. Ring bookkeeping is guarded by
 * one lock; pixel arrays are written only while a slot is {@code DECODING} and read only while it is
 * {@code ACQUIRED}, so pixels are never copied or shared between threads unsafely.
 *
 * <p>Lag policy: the decoder never waits for the clock. If the presentation clock passes a keyframe that the
 * decoder has not reached yet, the decoder jumps straight to that keyframe ("catch-up"), so the delay is bounded
 * by one GOP and time is never slowed down.
 *
 * <p>Hung decoder: JCodec can loop forever on damaged input, and such a call cannot be interrupted.
 * {@link #checkHungDecoders} (render thread) finds a task stuck in one frame, turns its pipeline {@code FAILED} so
 * the player falls back to the legacy preview, remembers the stream ({@link #hungBefore}) and has the
 * {@link PreviewDecodeExecutor.Pool} replace the abandoned thread.
 */
public final class FramePipeline implements AutoCloseable {
    public enum State {
        LOADING,
        READY,
        FAILED,
        CLOSED
    }

    @FunctionalInterface
    public interface StreamLoader {
        SrvStream load() throws IOException;
    }

    /** A decoded frame slot. Valid for reading only between {@link #acquire} and {@link #release}. */
    public static final class FrameSlot {
        private final int[] pixels;
        private long position;
        private int frame;
        private int generation;
        private int state;

        private FrameSlot(int pixelCount) {
            this.pixels = new int[pixelCount];
        }

        /** {@code width * height} RGBA pixels, see {@link Bt709}. */
        public int[] pixels() {
            return pixels;
        }

        public long position() {
            return position;
        }

        public int frame() {
            return frame;
        }
    }

    /** Counters for diagnostics and tests. */
    public record Stats(long framesDecoded, long framesOutput, long decodeNanos, long catchUps, long seeks) {
    }

    private static final int FREE = 0;
    private static final int DECODING = 1;
    private static final int READY = 2;
    private static final int ACQUIRED = 3;

    // Pipelines that may have a decode task in flight, for checkHungDecoders.
    private static final Set<FramePipeline> LIVE = ConcurrentHashMap.newKeySet();
    // Fingerprints of streams that hung the decoder (see hungBefore).
    private static final Set<Long> HUNG_STREAMS = ConcurrentHashMap.newKeySet();

    private final Executor executor;
    private final StreamLoader loader;
    private final int slotCount;
    private final int requestedLoopStart;
    private final int requestedLoopEnd;
    private final int requestedStartFrame;
    private final Object lock = new Object();
    private final Runnable task = this::runTask;

    private volatile State state = State.LOADING;
    private volatile SrvStream stream;
    private volatile LoopMap loop;
    private volatile long initialPosition;
    private volatile long clockHint = Long.MIN_VALUE;
    private volatile Throwable failure;

    // Guarded by lock.
    private FrameSlot[] slots;
    private SrvDecodeSession session;
    private int generation;
    private long cursor;
    private long publishFrom;
    private boolean seekPending;
    private long seekTarget;
    private long lastDecodedPosition = Long.MIN_VALUE;
    private boolean taskActive;
    private boolean abandoned; // the running task is stuck in the decoder and was given up
    private boolean closed;
    private long statFramesDecoded;
    private long statFramesOutput;
    private long statDecodeNanos;
    private long statCatchUps;
    private long statSeeks;

    /**
     * @param loopStart  requested loop start (snapped down to a keyframe once the stream is known)
     * @param loopEnd    requested loop end, exclusive (clamped to the stream)
     * @param startFrame first frame to present
     */
    public FramePipeline(Executor executor, StreamLoader loader, int slotCount, int loopStart, int loopEnd, int startFrame) {
        this.executor = executor;
        this.loader = loader;
        this.slotCount = Math.max(2, slotCount);
        this.requestedLoopStart = loopStart;
        this.requestedLoopEnd = loopEnd;
        this.requestedStartFrame = startFrame;
        if (executor instanceof PreviewDecodeExecutor.Pool pool && pool.isExhausted()) {
            failure = new IOException("preview decoding is off for this session: " + pool.hungWorkers()
                    + " decoder threads hung on damaged streams");
            state = State.FAILED;
            return;
        }
        LIVE.add(this);
        boolean submit;
        synchronized (lock) {
            submit = scheduleLocked();
        }
        if (submit) {
            submit();
        }
    }

    public State state() {
        return state;
    }

    /** The stream, once {@link #state()} is {@code READY}. */
    public SrvStream stream() {
        return stream;
    }

    /** The effective loop, once {@link #state()} is {@code READY}. */
    public LoopMap loop() {
        return loop;
    }

    /** Position of the requested start frame in iteration 0, once {@code READY}. */
    public long initialPosition() {
        return initialPosition;
    }

    public Throwable failure() {
        return failure;
    }

    public Stats stats() {
        synchronized (lock) {
            return new Stats(statFramesDecoded, statFramesOutput, statDecodeNanos, statCatchUps, statSeeks);
        }
    }

    /** Number of frames decoded so far (allocation-free, for the decode speed governor). */
    public long framesDecoded() {
        synchronized (lock) {
            return statFramesDecoded;
        }
    }

    /** Total time spent decoding and converting those frames, in nanoseconds. */
    public long decodeNanos() {
        synchronized (lock) {
            return statDecodeNanos;
        }
    }

    /** Position of the keyframe at or before {@code position} (never before the loop start). */
    public long keyframePositionAtOrBefore(long position) {
        LoopMap l = loop;
        SrvStream s = stream;
        int frame = l.frameOf(position);
        int keyframe = Math.max(l.start(), s.keyframeAtOrBefore(frame));
        return position - (frame - keyframe);
    }

    /** Restarts decoding at {@code position}; frames before it are decoded as references only. */
    public void seek(long position) {
        boolean submit;
        synchronized (lock) {
            if (closed) {
                return;
            }
            generation++;
            statSeeks++;
            seekPending = true;
            seekTarget = position;
            clockHint = position;
            if (slots != null) {
                for (FrameSlot slot : slots) {
                    if (slot.state == READY) {
                        slot.state = FREE;
                    }
                }
            }
            submit = scheduleLocked();
        }
        if (submit) {
            submit();
        }
    }

    /** Tells the decoder where presentation currently is (used for catch-up after lag). */
    public void setClock(long position) {
        clockHint = position;
    }

    /**
     * Takes the newest decoded frame at or before {@code clockPosition}; older ready frames are dropped because
     * they can no longer be shown. Returns {@code null} if there is none. The caller must {@link #release} it.
     */
    public FrameSlot acquire(long clockPosition) {
        FrameSlot best = null;
        boolean submit;
        synchronized (lock) {
            if (closed || slots == null) {
                return null;
            }
            for (FrameSlot slot : slots) {
                if (slot.state != READY) {
                    continue;
                }
                if (slot.generation != generation) {
                    slot.state = FREE;
                    continue;
                }
                if (slot.position <= clockPosition && (best == null || slot.position > best.position)) {
                    best = slot;
                }
            }
            if (best != null) {
                for (FrameSlot slot : slots) {
                    if (slot.state == READY && slot.position < best.position) {
                        slot.state = FREE;
                    }
                }
                best.state = ACQUIRED;
            }
            submit = scheduleLocked();
        }
        if (submit) {
            submit();
        }
        return best;
    }

    public void release(FrameSlot slot) {
        if (slot == null) {
            return;
        }
        boolean submit;
        synchronized (lock) {
            if (slot.state == ACQUIRED) {
                slot.state = FREE;
            }
            submit = scheduleLocked();
        }
        if (submit) {
            submit();
        }
    }

    /** Number of decoded frames waiting in the ring (diagnostics). */
    public int readyFrames() {
        synchronized (lock) {
            int n = 0;
            if (slots != null) {
                for (FrameSlot slot : slots) {
                    if (slot.state == READY && slot.generation == generation) {
                        n++;
                    }
                }
            }
            return n;
        }
    }

    @Override
    public void close() {
        synchronized (lock) {
            if (closed) {
                return;
            }
            closed = true;
            state = State.CLOSED;
            slots = null;
            if (!taskActive) {
                if (session != null) {
                    session.close();
                    session = null;
                }
                LIVE.remove(this);
            }
        }
    }

    public boolean isClosed() {
        synchronized (lock) {
            return closed;
        }
    }

    /**
     * Finds decode tasks stuck in one frame ({@link SrvDecodeSession#isHung}), closed pipelines included. Call on the
     * render thread a few times per second. Each stuck pipeline turns {@code FAILED}, its stream is remembered and its
     * worker thread is renamed, lowered in priority and replaced in the pool.
     */
    public static void checkHungDecoders(long nowNanos) {
        for (FramePipeline pipeline : LIVE) {
            pipeline.checkHung(nowNanos);
        }
    }

    /** True if a stream with the same content hung the decoder earlier in this session; do not decode it again. */
    public static boolean hungBefore(SrvStream stream) {
        return HUNG_STREAMS.contains(stream.fingerprint());
    }

    private void checkHung(long nowNanos) {
        SrvDecodeSession decoding;
        synchronized (lock) {
            decoding = session;
            if (!taskActive || abandoned || decoding == null || !decoding.isHung(nowNanos)) {
                return;
            }
            abandoned = true;
            failure = new IOException("H.264 decoder hung on frame " + decoding.decodingFrame() + " of "
                    + decoding.stream() + "; its thread was abandoned");
            if (!closed) {
                state = State.FAILED; // the session stays open: the stuck worker is still inside it
            }
            if (executor instanceof PreviewDecodeExecutor.Pool pool) {
                pool.workerHung(); // under the lock, so it always precedes hungWorkerReturned
            }
        }
        LIVE.remove(this);
        HUNG_STREAMS.add(decoding.stream().fingerprint());
        Thread worker = decoding.decodingThread();
        if (worker != null) {
            try {
                worker.setName(worker.getName() + " (hung)");
                worker.setPriority(Thread.MIN_PRIORITY);
            } catch (RuntimeException ignored) {
                // Cosmetic only.
            }
        }
    }

    // ------------------------------------------------------------------------------------------------------------
    // Worker side
    // ------------------------------------------------------------------------------------------------------------

    private boolean scheduleLocked() {
        if (taskActive || closed || !hasWorkLocked()) {
            return false;
        }
        taskActive = true;
        return true;
    }

    private void submit() {
        try {
            executor.execute(task);
        } catch (RejectedExecutionException ex) {
            synchronized (lock) {
                taskActive = false; // retried on the next acquire/release/seek
            }
        }
    }

    private boolean hasWorkLocked() {
        State s = state;
        if (s == State.LOADING) {
            return true;
        }
        if (s != State.READY || slots == null) {
            return false;
        }
        if (seekPending || cursor < publishFrom) {
            return true;
        }
        for (FrameSlot slot : slots) {
            if (slot.state == FREE || (slot.state == READY && slot.generation != generation)) {
                return true;
            }
        }
        return false;
    }

    private void runTask() {
        try {
            if (loadIfNeeded()) {
                decodeLoop();
            }
        } catch (Throwable t) {
            fail(t);
        } finally {
            boolean again;
            boolean returnedFromHang;
            synchronized (lock) {
                taskActive = false;
                returnedFromHang = abandoned;
                abandoned = false;
                if (closed) {
                    if (session != null) {
                        session.close();
                        session = null;
                    }
                    LIVE.remove(this);
                    again = false;
                } else {
                    again = scheduleLocked();
                }
            }
            if (returnedFromHang && executor instanceof PreviewDecodeExecutor.Pool pool) {
                pool.hungWorkerReturned();
            }
            if (again) {
                submit();
            }
        }
    }

    private boolean loadIfNeeded() throws IOException {
        synchronized (lock) {
            if (closed) {
                return false;
            }
            if (state == State.READY) {
                return true;
            }
            if (state != State.LOADING) {
                return false;
            }
        }
        SrvStream loaded = loader.load();
        int frames = loaded.frameCount();
        int end = Math.min(Math.max(requestedLoopEnd, 1), frames);
        int start = Math.max(0, Math.min(requestedLoopStart, frames - 1));
        if (end <= start) {
            start = 0;
            end = frames;
        }
        start = loaded.keyframeAtOrBefore(start);
        LoopMap loopMap = new LoopMap(start, end);
        int startFrame = loopMap.clampFrame(requestedStartFrame);
        long startPosition = startFrame - loopMap.start();

        // Allocate outside the lock so the render thread never waits on it.
        FrameSlot[] ring = new FrameSlot[slotCount];
        for (int i = 0; i < ring.length; i++) {
            ring[i] = new FrameSlot(loaded.width() * loaded.height());
        }
        SrvDecodeSession newSession = new SrvDecodeSession(loaded);

        synchronized (lock) {
            if (closed) {
                newSession.close();
                return false;
            }
            stream = loaded;
            loop = loopMap;
            initialPosition = startPosition;
            slots = ring;
            session = newSession;
            if (!seekPending) {
                seekPending = true;
                seekTarget = startPosition;
                clockHint = startPosition;
            }
            state = State.READY;
        }
        return true;
    }

    private void decodeLoop() throws IOException {
        while (true) {
            FrameSlot slot = null;
            long position;
            int frame;
            int gen;
            SrvDecodeSession decodeSession;
            synchronized (lock) {
                if (closed || state != State.READY || session == null) {
                    return;
                }
                if (seekPending) {
                    applySeekLocked();
                }
                catchUpLocked();
                position = cursor;
                frame = loop.frameOf(position);
                if (position >= publishFrom) {
                    slot = takeFreeSlotLocked();
                    if (slot == null) {
                        return; // ring full: the next release schedules a new task
                    }
                    slot.state = DECODING;
                }
                gen = generation;
                cursor = position + 1;
                decodeSession = session;
            }

            long started = System.nanoTime();
            try {
                if (decodeSession.canDecodeDirectly(frame)) {
                    decodeSession.decode(frame, slot == null ? null : slot.pixels);
                } else {
                    decodeSession.decodeTo(frame, slot == null ? null : slot.pixels);
                }
            } catch (IOException | RuntimeException ex) {
                synchronized (lock) {
                    if (slot != null && slot.state == DECODING) {
                        slot.state = FREE;
                    }
                }
                throw ex;
            }
            long elapsed = System.nanoTime() - started;

            synchronized (lock) {
                statFramesDecoded++;
                statDecodeNanos += elapsed;
                lastDecodedPosition = position;
                if (slot != null) {
                    if (closed || gen != generation) {
                        slot.state = FREE;
                    } else {
                        slot.position = position;
                        slot.frame = frame;
                        slot.generation = gen;
                        slot.state = READY;
                        statFramesOutput++;
                    }
                }
            }
        }
    }

    private void applySeekLocked() {
        seekPending = false;
        long target = seekTarget;
        long keyframePos = keyframePositionAtOrBefore(target);
        int lastFrame = session.lastDecoded();
        if (lastDecodedPosition != Long.MIN_VALUE && lastDecodedPosition >= keyframePos && lastDecodedPosition < target
                && lastFrame >= 0 && lastFrame == loop.frameOf(lastDecodedPosition)) {
            cursor = lastDecodedPosition + 1; // continue the GOP we are already in
        } else {
            cursor = keyframePos;
        }
        publishFrom = target;
    }

    private void catchUpLocked() {
        long clock = clockHint;
        if (clock == Long.MIN_VALUE || clock <= cursor) {
            return;
        }
        long keyframePos = keyframePositionAtOrBefore(clock);
        if (keyframePos > cursor) {
            cursor = keyframePos;
            if (publishFrom < keyframePos) {
                publishFrom = keyframePos;
            }
            statCatchUps++;
        }
    }

    private FrameSlot takeFreeSlotLocked() {
        for (FrameSlot slot : slots) {
            if (slot.state == FREE || (slot.state == READY && slot.generation != generation)) {
                slot.state = FREE;
                return slot;
            }
        }
        return null;
    }

    private void fail(Throwable t) {
        synchronized (lock) {
            failure = t;
            if (!closed) {
                state = State.FAILED;
            }
            if (session != null) {
                session.close();
                session = null;
            }
        }
    }
}
