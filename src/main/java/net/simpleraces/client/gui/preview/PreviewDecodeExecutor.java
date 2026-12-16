package net.simpleraces.client.gui.preview;

import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.Executor;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * The shared background pool for preview decoding: at most two daemon threads named
 * "SimpleRaces Preview Decoder" (plus a replacement for each worker lost to a hung decoder, see {@link Pool}),
 * created on demand and retired after 15 s without work. Pure Java.
 *
 * <p>Tasks are short (a pipeline decodes until its frame ring is full and then returns), so a bounded array queue
 * suffices and submitting a task does not allocate.
 */
public final class PreviewDecodeExecutor {
    public static final String THREAD_NAME = "SimpleRaces Preview Decoder";
    /** After this many workers hung in the decoder, a pool starts no new streams (each hung thread burns a core). */
    public static final int MAX_HUNG_WORKERS = 2;
    private static final int QUEUE_CAPACITY = 64;
    private static volatile Pool shared;

    private PreviewDecodeExecutor() {
    }

    public static Executor shared() {
        Pool pool = shared;
        if (pool == null) {
            synchronized (PreviewDecodeExecutor.class) {
                pool = shared;
                if (pool == null) {
                    pool = create(defaultThreadCount());
                    shared = pool;
                }
            }
        }
        return pool;
    }

    static int defaultThreadCount() {
        return Runtime.getRuntime().availableProcessors() >= 4 ? 2 : 1;
    }

    /** Creates a pool with the decoder thread naming and lifecycle (also used by tests). */
    public static Pool create(int threads) {
        AtomicInteger counter = new AtomicInteger();
        Pool pool = new Pool(threads, runnable -> {
            Thread thread = new Thread(runnable, THREAD_NAME + " #" + counter.incrementAndGet());
            thread.setDaemon(true);
            thread.setPriority(Math.max(Thread.MIN_PRIORITY, Thread.NORM_PRIORITY - 1));
            return thread;
        });
        pool.allowCoreThreadTimeOut(true);
        return pool;
    }

    /**
     * The decoder pool. A worker stuck in a decoder call that never returns (see
     * {@link FramePipeline#checkHungDecoders}) is abandoned and replaced by one extra thread, so the other previews
     * keep decoding; the extra thread goes away again if the stuck call ever returns.
     */
    public static final class Pool extends ThreadPoolExecutor {
        private int hungWorkers; // guarded by this

        private Pool(int threads, ThreadFactory factory) {
            super(threads, threads, 15L, TimeUnit.SECONDS, new ArrayBlockingQueue<>(QUEUE_CAPACITY), factory);
        }

        public synchronized int hungWorkers() {
            return hungWorkers;
        }

        /** True once {@link #MAX_HUNG_WORKERS} workers are hung: no new stream should be decoded on this pool. */
        public synchronized boolean isExhausted() {
            return hungWorkers >= MAX_HUNG_WORKERS;
        }

        synchronized void workerHung() {
            hungWorkers++;
            setMaximumPoolSize(getMaximumPoolSize() + 1);
            setCorePoolSize(getCorePoolSize() + 1);
        }

        synchronized void hungWorkerReturned() {
            hungWorkers--;
            setCorePoolSize(getCorePoolSize() - 1);
            setMaximumPoolSize(getMaximumPoolSize() - 1);
        }
    }
}
