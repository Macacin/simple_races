package net.simpleraces.client.gui.preview;

/**
 * Interaction state machine of the ponder modal (pure Java, frame-rate independent, driven by wall-clock ms).
 *
 * <ul>
 *     <li>PLAYING: real-time playback. When the clock reaches a stop it freezes there and the controller HOLDs.</li>
 *     <li>HOLDING: the stop is presented (spotlight, callout, Ken Burns) for {@link #HOLD_MS}; then playback continues
 *     smoothly from the stop frame. "Next" jumps to the following stop at once. The countdown waits while the pointer
 *     rests on the callout.</li>
 *     <li>PAUSED: user pause. Pausing during a hold keeps the stop presented without a countdown.</li>
 *     <li>SCRUBBING: the timeline is being dragged; seeks snap to keyframes.</li>
 * </ul>
 * After the last stop the clip plays to its end and the loop restarts it; every stop fires again on each pass.
 */
public final class PonderController {
    public static final long HOLD_MS = 3500L;
    public static final long STOP_FADE_IN_MS = 320L;
    public static final long STOP_FADE_OUT_MS = 280L;
    public static final long ZOOM_RELEASE_MS = 650L;
    /** Within this many frames after a stop, "previous" goes to the stop before it. */
    private static final int PREV_TOLERANCE_FRAMES = 15;

    public enum Mode {
        PLAYING,
        HOLDING,
        PAUSED,
        SCRUBBING
    }

    /** What the controller needs from a player. Frames are clip frame indices. */
    public interface Player {
        boolean isReady();

        int frameCount();

        int stopCount();

        int stopFrame(int index);

        int currentFrame();

        int nearestKeyframe(int frame);

        void play(long nowMs);

        void pause(long nowMs);

        void seekFrame(int frame, long nowMs, boolean armStopAtTarget);

        int pollStopHit();
    }

    private final Player player;
    private Mode mode = Mode.PLAYING;
    private Mode modeBeforeScrub = Mode.PLAYING;
    private int activeStop = -1;
    private int shownStop = -1;
    private long holdElapsedMs;
    private long lastUpdateMs = Long.MIN_VALUE;
    private long stopEnteredMs = Long.MIN_VALUE;
    private long stopLeftMs = Long.MIN_VALUE;
    private float zoomAtLeave;
    private int scrubFrame = -1;
    private boolean started;

    public PonderController(Player player) {
        this.player = player;
    }

    public Player player() {
        return player;
    }

    public Mode mode() {
        return mode;
    }

    /** Starts playback from the beginning once the player is ready (idempotent). */
    public void start(long nowMs) {
        if (started || !player.isReady()) {
            return;
        }
        started = true;
        player.seekFrame(0, nowMs, true);
        player.play(nowMs);
        mode = Mode.PLAYING;
        lastUpdateMs = nowMs;
    }

    public boolean isStarted() {
        return started;
    }

    /**
     * Per-frame update, after the player has advanced its clock.
     *
     * @param holdTimerPaused true while the countdown should wait (pointer on the callout)
     */
    public void update(long nowMs, boolean holdTimerPaused) {
        if (!started) {
            start(nowMs);
            if (!started) {
                return;
            }
        }
        long dt = lastUpdateMs == Long.MIN_VALUE ? 0L : Math.max(0L, Math.min(250L, nowMs - lastUpdateMs));
        lastUpdateMs = nowMs;

        int hit = player.pollStopHit();
        if (hit >= 0 && mode == Mode.PLAYING) {
            enterStop(hit, nowMs, Mode.HOLDING);
        }
        if (mode == Mode.HOLDING) {
            if (!holdTimerPaused) {
                holdElapsedMs += dt;
            }
            if (holdElapsedMs >= HOLD_MS) {
                leaveStop(nowMs);
                mode = Mode.PLAYING;
                player.play(nowMs);
            }
        }
    }

    private void enterStop(int stop, long nowMs, Mode newMode) {
        if (activeStop != stop || shownStop != stop || stopEnteredMs == Long.MIN_VALUE || activeStop < 0) {
            stopEnteredMs = nowMs;
        }
        activeStop = stop;
        shownStop = stop;
        holdElapsedMs = 0L;
        mode = newMode;
        player.pause(nowMs);
    }

    private void leaveStop(long nowMs) {
        if (activeStop >= 0) {
            zoomAtLeave = holdZoomProgress();
            stopLeftMs = nowMs;
        }
        activeStop = -1;
    }

    /** Space / click on the video. */
    public void togglePause(long nowMs) {
        switch (mode) {
            case PLAYING -> {
                player.pause(nowMs);
                mode = Mode.PAUSED;
            }
            case HOLDING -> mode = Mode.PAUSED; // keep presenting the stop, without the countdown
            case PAUSED -> {
                if (activeStop >= 0) {
                    leaveStop(nowMs);
                }
                mode = Mode.PLAYING;
                player.play(nowMs);
            }
            case SCRUBBING -> {
            }
        }
    }

    /**
     * Next step: jumps straight to the stop after the presented one (or after the playhead), also during a hold;
     * past the last stop it wraps to the first. Waiting out the hold, or pausing and resuming, continues playback.
     */
    public void next(long nowMs) {
        if (mode == Mode.SCRUBBING || player.stopCount() == 0) {
            return;
        }
        int reference = activeStop >= 0 ? player.stopFrame(activeStop) : player.currentFrame();
        int target = 0;
        for (int i = 0; i < player.stopCount(); i++) {
            if (player.stopFrame(i) > reference) {
                target = i;
                break;
            }
            if (i == player.stopCount() - 1) {
                target = 0; // past the last stop: wrap to the first one
            }
        }
        goToStop(target, nowMs);
    }

    /** Previous step: the stop before the current one, or the start of the clip before the first stop. */
    public void previous(long nowMs) {
        if (mode == Mode.SCRUBBING) {
            return;
        }
        boolean onStop = activeStop >= 0;
        int reference = onStop ? player.stopFrame(activeStop) : player.currentFrame() - PREV_TOLERANCE_FRAMES;
        int target = -1;
        for (int i = player.stopCount() - 1; i >= 0; i--) {
            if (onStop ? player.stopFrame(i) < reference : player.stopFrame(i) <= reference) {
                target = i;
                break;
            }
        }
        if (target < 0) {
            restart(nowMs);
        } else {
            goToStop(target, nowMs);
        }
    }

    /** Jump to stop {@code index}: held (or kept paused when the user had paused). */
    public void goToStop(int index, long nowMs) {
        if (index < 0 || index >= player.stopCount() || mode == Mode.SCRUBBING) {
            return;
        }
        boolean keepPaused = mode == Mode.PAUSED;
        player.seekFrame(player.stopFrame(index), nowMs, false);
        enterStop(index, nowMs, keepPaused ? Mode.PAUSED : Mode.HOLDING);
    }

    public void restart(long nowMs) {
        if (activeStop >= 0) {
            leaveStop(nowMs);
        }
        player.seekFrame(0, nowMs, true);
        mode = Mode.PLAYING;
        player.play(nowMs);
    }

    public void beginScrub(int frame, long nowMs) {
        if (mode == Mode.SCRUBBING) {
            scrubTo(frame, nowMs);
            return;
        }
        modeBeforeScrub = mode;
        if (activeStop >= 0) {
            leaveStop(nowMs);
        }
        mode = Mode.SCRUBBING;
        player.pause(nowMs);
        scrubFrame = -1;
        scrubTo(frame, nowMs);
    }

    /** While scrubbing, seeks snap to the nearest keyframe so every step is instant. */
    public void scrubTo(int frame, long nowMs) {
        if (mode != Mode.SCRUBBING) {
            return;
        }
        int keyframe = player.nearestKeyframe(Math.max(0, Math.min(player.frameCount() - 1, frame)));
        if (keyframe != scrubFrame) {
            scrubFrame = keyframe;
            player.seekFrame(keyframe, nowMs, false);
        }
    }

    public void endScrub(long nowMs) {
        if (mode != Mode.SCRUBBING) {
            return;
        }
        int stopIndex = -1;
        for (int i = 0; i < player.stopCount(); i++) {
            if (player.stopFrame(i) == scrubFrame) {
                stopIndex = i;
            }
        }
        boolean wasPaused = modeBeforeScrub == Mode.PAUSED;
        if (stopIndex >= 0) {
            enterStop(stopIndex, nowMs, wasPaused ? Mode.PAUSED : Mode.HOLDING);
        } else if (wasPaused) {
            mode = Mode.PAUSED;
        } else {
            mode = Mode.PLAYING;
            player.play(nowMs);
        }
        scrubFrame = -1;
    }

    public boolean isScrubbing() {
        return mode == Mode.SCRUBBING;
    }

    /** Frame shown on the timeline: the scrub target while dragging, else the clock frame. */
    public int timelineFrame() {
        return mode == Mode.SCRUBBING && scrubFrame >= 0 ? scrubFrame : player.currentFrame();
    }

    /** Stop currently presented (held, or paused on), or -1. */
    public int activeStop() {
        return activeStop;
    }

    /** Last stop that was presented; stays set while its overlay fades out. */
    public int shownStop() {
        return shownStop;
    }

    /** The step the chips highlight: the presented stop, else the last stop already passed, else -1. */
    public int currentStep() {
        if (activeStop >= 0) {
            return activeStop;
        }
        int frame = timelineFrame();
        int step = -1;
        for (int i = 0; i < player.stopCount(); i++) {
            if (player.stopFrame(i) <= frame) {
                step = i;
            }
        }
        return step;
    }

    /** 0..1 visibility of the stop overlay (spotlight, ring, callout), eased in and out. */
    public float stopPresence(long nowMs) {
        if (activeStop >= 0) {
            return easeOutCubic(progress(nowMs - stopEnteredMs, STOP_FADE_IN_MS));
        }
        if (shownStop < 0 || stopLeftMs == Long.MIN_VALUE) {
            return 0.0F;
        }
        return 1.0F - easeInOutSine(progress(nowMs - stopLeftMs, STOP_FADE_OUT_MS));
    }

    /** Milliseconds since the current stop started being presented (for ring animations), or -1. */
    public long stopAgeMs(long nowMs) {
        return activeStop >= 0 ? Math.max(0L, nowMs - stopEnteredMs) : -1L;
    }

    /** 0..1 progress of the hold countdown (stays put while paused or waiting). */
    public float holdProgress() {
        return activeStop >= 0 ? Math.min(1.0F, holdElapsedMs / (float) HOLD_MS) : 0.0F;
    }

    public boolean isCountingDown() {
        return mode == Mode.HOLDING;
    }

    /** 0..1 amount of the Ken Burns push-in: eases in over the hold and back out after it. */
    public float kenBurnsAmount(long nowMs) {
        if (activeStop >= 0) {
            return holdZoomProgress();
        }
        if (stopLeftMs == Long.MIN_VALUE) {
            return 0.0F;
        }
        return zoomAtLeave * (1.0F - easeInOutSine(progress(nowMs - stopLeftMs, ZOOM_RELEASE_MS)));
    }

    private float holdZoomProgress() {
        return easeInOutSine(Math.min(1.0F, holdElapsedMs / (float) HOLD_MS));
    }

    private static float progress(long elapsed, long duration) {
        if (elapsed <= 0L) {
            return 0.0F;
        }
        return elapsed >= duration ? 1.0F : elapsed / (float) duration;
    }

    public static float easeOutCubic(float t) {
        float inv = 1.0F - t;
        return 1.0F - inv * inv * inv;
    }

    public static float easeInOutSine(float t) {
        return (float) (-(Math.cos(Math.PI * t) - 1.0) / 2.0);
    }
}
