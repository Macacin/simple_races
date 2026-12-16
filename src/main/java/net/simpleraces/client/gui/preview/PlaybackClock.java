package net.simpleraces.client.gui.preview;

/**
 * Wall-clock presentation clock in {@link LoopMap} positions (pure Java): {@code position = anchor + floor(t * fps)}.
 *
 * <p>The clock never slows down to wait for the decoder while playing. It only <em>stalls</em> on purpose after a
 * start or seek, until the first frame of the new position is ready, so playback does not begin with skipped frames.
 * Optional breakpoints (frame indices, e.g. ponder stops) stop the clock exactly on that frame; each breakpoint fires
 * once per pass of the loop.
 */
public final class PlaybackClock {
    private final LoopMap loop;
    private final double fps;
    private int[] breakpoints = new int[0];

    private boolean running;
    private boolean stalled;
    private long anchorPosition;
    private long anchorMs;
    private long position;
    private long armedFrom;
    private int pendingHit = -1;

    public PlaybackClock(LoopMap loop, double fps, long startPosition, long nowMs) {
        this.loop = loop;
        this.fps = fps > 0.0 ? fps : 30.0;
        this.position = startPosition;
        this.anchorPosition = startPosition;
        this.anchorMs = nowMs;
        this.armedFrom = startPosition;
    }

    public LoopMap loop() {
        return loop;
    }

    public double fps() {
        return fps;
    }

    /** Frame indices (ascending) at which a running clock stops. Re-arms from the current position. */
    public void setBreakpoints(int[] frames) {
        this.breakpoints = frames == null ? new int[0] : frames.clone();
        this.armedFrom = position;
    }

    /** Advances the clock to {@code nowMs} and returns the current position. */
    public long update(long nowMs) {
        if (!running || stalled) {
            anchorPosition = position;
            anchorMs = nowMs;
            return position;
        }
        long elapsed = Math.max(0L, nowMs - anchorMs);
        long target = anchorPosition + (long) Math.floor(elapsed * fps / 1000.0);
        if (target < position) {
            target = position;
        }
        if (breakpoints.length > 0 && target >= armedFrom) {
            long hitPosition = Long.MAX_VALUE;
            int hitIndex = -1;
            for (int i = 0; i < breakpoints.length; i++) {
                if (!loop.contains(breakpoints[i])) {
                    continue;
                }
                long p = loop.nextPositionOf(breakpoints[i], armedFrom);
                if (p <= target && p < hitPosition) {
                    hitPosition = p;
                    hitIndex = i;
                }
            }
            if (hitIndex >= 0) {
                target = hitPosition;
                running = false;
                armedFrom = hitPosition + 1;
                pendingHit = hitIndex;
                anchorPosition = target;
                anchorMs = nowMs;
            }
        }
        position = target;
        return position;
    }

    /** Index of the breakpoint the clock stopped at since the last call, or -1. */
    public int pollBreakpointHit() {
        int hit = pendingHit;
        pendingHit = -1;
        return hit;
    }

    public void play(long nowMs) {
        if (!running) {
            update(nowMs);
            running = true;
            anchorPosition = position;
            anchorMs = nowMs;
        }
    }

    public void pause(long nowMs) {
        if (running) {
            update(nowMs);
            running = false;
            anchorPosition = position;
            anchorMs = nowMs;
        }
    }

    /**
     * Jumps to {@code newPosition}. With {@code armAtTarget} a breakpoint exactly at the target fires on the next
     * update while running; otherwise breakpoints are armed after the target.
     */
    public void seek(long newPosition, long nowMs, boolean armAtTarget) {
        position = newPosition;
        anchorPosition = newPosition;
        anchorMs = nowMs;
        armedFrom = armAtTarget ? newPosition : newPosition + 1;
        pendingHit = -1;
    }

    /** Holds the clock until {@link #unstall} (waiting for the first frame after a start or seek). */
    public void stall() {
        stalled = true;
    }

    public void unstall(long nowMs) {
        if (stalled) {
            stalled = false;
            anchorPosition = position;
            anchorMs = nowMs;
        }
    }

    public boolean isStalled() {
        return stalled;
    }

    public boolean isRunning() {
        return running;
    }

    public long position() {
        return position;
    }

    public int frame() {
        return loop.frameOf(position);
    }
}
