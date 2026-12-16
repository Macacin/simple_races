package net.simpleraces.client.gui;

import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.gui.GuiGraphics;
import net.simpleraces.client.gui.preview.FramePipeline;
import net.simpleraces.client.gui.preview.LoopMap;
import net.simpleraces.client.gui.preview.PlaybackClock;
import net.simpleraces.client.gui.preview.PonderController;
import net.simpleraces.client.gui.preview.PreviewClip;
import net.simpleraces.client.gui.preview.PreviewDecodeExecutor;
import net.simpleraces.client.gui.preview.SrvStream;

import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;

/**
 * One on-screen preview: wall-clock playback of a clip, decoded in the background and uploaded to a GPU texture on
 * the render thread. Falls back to the legacy sprite sheet ({@link LegacySheetPreview}) when the clip has no video
 * assets, and reports {@link Status#MISSING} when it has neither.
 *
 * <ul>
 *     <li>{@link Kind#COMPACT}: loops the clip's loop range, starting on the poster frame, with a short crossfade at
 *     the wrap.</li>
 *     <li>{@link Kind#PONDER}: plays the whole clip with breakpoints on the stops, driven by a {@link PonderController}.</li>
 * </ul>
 *
 * <p>Render thread only. {@link #update} once per frame, then {@link #draw}. Always {@link #close} it (screen
 * removal and resource reload close every open player through {@link #closeAll()}).
 */
public final class PreviewVideoPlayer implements PonderController.Player {
    public enum Kind {
        COMPACT,
        PONDER
    }

    public enum Status {
        LOADING,
        READY,
        MISSING
    }

    private static final int RING_SLOTS = 6;
    private static final long WRAP_FADE_MS = 150L;
    private static final long FIRST_FRAME_FADE_MS = 180L;
    private static final long STALL_TIMEOUT_MS = 2500L;
    private static final long HUNG_DECODER_CHECK_MS = 250L;
    private static final Set<PreviewVideoPlayer> OPEN = Collections.newSetFromMap(new IdentityHashMap<>());

    // Decode speed governor: when a larger rendition cannot be decoded in real time on this machine (measured after
    // JIT warm-up), every preview switches to the smallest rendition for the rest of the session.
    private static final int SPEED_WARMUP_FRAMES = 90;
    private static final int SPEED_SAMPLE_FRAMES = 90;
    private static final double SPEED_BUDGET_FRACTION = 0.8;
    private static boolean preferSmallestRendition;
    private static long nextHungDecoderCheckMs;

    private final String clipId;
    private final Kind kind;
    private final long createdMs;

    private PreviewClip declaredClip;
    private PreviewClip clip;
    private FramePipeline pipeline;
    private boolean legacy;
    private Status status = Status.LOADING;
    private PlaybackClock clock;
    private boolean playing = true;
    private int renditionHeight = -1;
    private int pendingSeekFrame = -1;
    private boolean pendingSeekArm;
    private boolean resumedBackend;
    private long speedBaseFrames = -1L;
    private long speedBaseNanos;
    private boolean speedChecked;

    private PreviewVideoTexture front;
    private PreviewVideoTexture back;
    private long frontPosition = Long.MIN_VALUE;
    private int frontFrame = -1;
    private long wrapFadeStartMs = Long.MIN_VALUE;
    private long firstFrameMs = Long.MIN_VALUE;
    private boolean awaitingSeek;
    private long awaitedPosition;
    private long stallStartMs;
    private int pendingStopHit = -1;
    private long lastUpdateMs;
    private boolean closed;

    private PreviewVideoPlayer(String clipId, Kind kind, long nowMs) {
        this.clipId = clipId;
        this.kind = kind;
        this.createdMs = nowMs;
        this.lastUpdateMs = nowMs;
    }

    /**
     * @param screenPixelHeight real on-screen height of the preview in pixels (GUI px x GUI scale), used to pick
     *                          the rendition
     */
    public static PreviewVideoPlayer open(String clipId, Kind kind, double screenPixelHeight, long nowMs) {
        RenderSystem.assertOnRenderThread();
        PreviewVideoPlayer player = new PreviewVideoPlayer(clipId, kind, nowMs);
        OPEN.add(player);
        player.startBackend(screenPixelHeight, -1, nowMs);
        return player;
    }

    /** Closes every open player (screen closed, resource reload). */
    public static void closeAll() {
        List<PreviewVideoPlayer> players = new ArrayList<>(OPEN);
        for (PreviewVideoPlayer player : players) {
            player.close();
        }
        OPEN.clear();
    }

    private void startBackend(double screenPixelHeight, int startFrame, long nowMs) {
        Optional<PreviewClip> meta = PreviewVideoLibrary.clip(clipId);
        if (meta.isPresent()) {
            declaredClip = meta.get();
            List<PreviewClip.Rendition> preference = declaredClip.renditionPreference(preferSmallestRendition ? 0.0 : screenPixelHeight);
            speedBaseFrames = -1L;
            speedChecked = false;
            resumedBackend = startFrame >= 0;
            renditionHeight = preference.get(0).height();
            int loopStart = kind == Kind.COMPACT ? declaredClip.loopStart() : 0;
            int loopEnd = kind == Kind.COMPACT ? declaredClip.loopEnd() : Integer.MAX_VALUE;
            int first = startFrame >= 0 ? startFrame : (kind == Kind.COMPACT ? declaredClip.poster() : 0);
            pipeline = new FramePipeline(PreviewDecodeExecutor.shared(), PreviewVideoLibrary.loader(declaredClip, preference),
                    RING_SLOTS, loopStart, loopEnd, first);
            status = Status.LOADING;
        } else {
            startLegacyOrMissing(nowMs);
        }
    }

    private void startLegacyOrMissing(long nowMs) {
        if (LegacySheetPreview.exists(clipId)) {
            legacy = true;
            clip = LegacySheetPreview.clip(clipId);
            LoopMap loop = new LoopMap(0, clip.frames());
            clock = new PlaybackClock(loop, clip.fps(), 0L, nowMs);
            if (kind == Kind.PONDER) {
                clock.setBreakpoints(clip.stops());
            }
            if (playing) {
                clock.play(nowMs);
            }
            applyPendingSeek(nowMs);
            firstFrameMs = nowMs;
            status = Status.READY;
        } else {
            PreviewVideoLibrary.logOnce("nopreview:" + clipId, "Clip '" + clipId + "' has neither a video nor a legacy preview");
            status = Status.MISSING;
        }
    }

    /** Re-selects the rendition for a new on-screen size (window resize / GUI scale change). */
    public void ensureRendition(double screenPixelHeight, long nowMs) {
        if (closed || legacy || declaredClip == null || pipeline == null) {
            return;
        }
        int desired = declaredClip.chooseRendition(preferSmallestRendition ? 0.0 : screenPixelHeight).height();
        if (desired == renditionHeight || pipeline.state() == FramePipeline.State.LOADING) {
            return;
        }
        int resumeFrame = clock != null ? clock.frame() : -1;
        boolean wasPlaying = playing;
        pipeline.close();
        pipeline = null;
        clock = null;
        clip = null;
        pendingStopHit = -1;
        awaitingSeek = false;
        playing = wasPlaying;
        startBackend(screenPixelHeight, resumeFrame, nowMs);
    }

    // ----------------------------------------------------------------------------------------------------------------
    // Per-frame update
    // ----------------------------------------------------------------------------------------------------------------

    public void update(long nowMs) {
        if (closed) {
            return;
        }
        lastUpdateMs = nowMs;
        if (nowMs >= nextHungDecoderCheckMs) {
            // A decoder stuck on a damaged stream turns its pipeline FAILED, which falls back to the legacy preview below.
            nextHungDecoderCheckMs = nowMs + HUNG_DECODER_CHECK_MS;
            FramePipeline.checkHungDecoders(System.nanoTime());
        }
        if (pipeline != null) {
            switch (pipeline.state()) {
                case LOADING, CLOSED -> {
                    return;
                }
                case FAILED -> {
                    Throwable why = pipeline.failure();
                    PreviewVideoLibrary.logOnce("failed:" + clipId, "Video preview '" + clipId + "' failed"
                            + (why == null ? "" : ": " + why));
                    pipeline.close();
                    pipeline = null;
                    releaseTextures();
                    frontPosition = Long.MIN_VALUE;
                    clock = null;
                    startLegacyOrMissing(nowMs);
                }
                case READY -> {
                    if (clock == null) {
                        startVideoClock(nowMs);
                    }
                    updateVideo(nowMs);
                    return;
                }
            }
        }
        if (legacy && clock != null) {
            clock.update(nowMs);
            int hit = clock.pollBreakpointHit();
            if (hit >= 0) {
                pendingStopHit = hit;
            }
            frontFrame = clock.frame();
            frontPosition = clock.position();
        }
    }

    private void startVideoClock(long nowMs) {
        SrvStream stream = pipeline.stream();
        clip = declaredClip.reconcile(stream.frameCount(),
                warning -> PreviewVideoLibrary.logOnce("reconcile:" + clipId + ":" + warning, "Preview clip '" + clipId + "': " + warning));
        if (Math.abs(stream.fps() - declaredClip.fps()) > 0.01) {
            PreviewVideoLibrary.logOnce("fps:" + clipId, "Preview clip '" + clipId + "' declares " + declaredClip.fps()
                    + " fps but its stream runs at " + stream.fps() + " fps; using the stream timing");
        }
        clock = new PlaybackClock(pipeline.loop(), stream.fps(), pipeline.initialPosition(), nowMs);
        if (kind == Kind.PONDER) {
            clock.setBreakpoints(clip.stops());
            if (resumedBackend) {
                // Resumed after a rendition switch: the stop we may be sitting on was already presented.
                clock.seek(clock.position(), nowMs, false);
            }
        }
        if (playing) {
            clock.play(nowMs);
        }
        clock.stall();
        awaitingSeek = true;
        awaitedPosition = pipeline.initialPosition();
        stallStartMs = nowMs;
        status = Status.READY;
        applyPendingSeek(nowMs);
    }

    private void applyPendingSeek(long nowMs) {
        if (pendingSeekFrame >= 0) {
            int frame = pendingSeekFrame;
            pendingSeekFrame = -1;
            seekFrame(frame, nowMs, pendingSeekArm);
        }
    }

    private void updateVideo(long nowMs) {
        long position = clock.update(nowMs);
        int hit = clock.pollBreakpointHit();
        if (hit >= 0) {
            pendingStopHit = hit;
        }
        pipeline.setClock(position);
        FramePipeline.FrameSlot slot = pipeline.acquire(position);
        if (slot != null) {
            try {
                present(slot, nowMs);
            } finally {
                pipeline.release(slot);
            }
        }
        if (clock.isStalled() && (!awaitingSeek || nowMs - stallStartMs > STALL_TIMEOUT_MS)) {
            awaitingSeek = false;
            clock.unstall(nowMs);
        }
        checkDecodeSpeed();
    }

    /** Measures real decode cost once per pipeline; too slow for real time -> prefer the smallest rendition. */
    private void checkDecodeSpeed() {
        if (speedChecked || preferSmallestRendition || pipeline == null || declaredClip == null
                || renditionHeight <= declaredClip.renditions().get(0).height()) {
            return;
        }
        long frames = pipeline.framesDecoded();
        if (speedBaseFrames < 0L) {
            if (frames >= SPEED_WARMUP_FRAMES) {
                speedBaseFrames = frames;
                speedBaseNanos = pipeline.decodeNanos();
            }
            return;
        }
        if (frames - speedBaseFrames < SPEED_SAMPLE_FRAMES) {
            return;
        }
        speedChecked = true;
        double msPerFrame = (pipeline.decodeNanos() - speedBaseNanos) / 1.0e6 / (frames - speedBaseFrames);
        double budgetMs = 1000.0 / pipeline.stream().fps() * SPEED_BUDGET_FRACTION;
        if (msPerFrame > budgetMs) {
            preferSmallestRendition = true;
            PreviewVideoLibrary.infoOnce("slow-decode", String.format(Locale.ROOT,
                    "Preview decoding takes %.1f ms per %dp frame (budget %.1f ms): using the smallest rendition from now on",
                    msPerFrame, renditionHeight, budgetMs));
        }
    }

    private void present(FramePipeline.FrameSlot slot, long nowMs) {
        SrvStream stream = pipeline.stream();
        int w = stream.width();
        int h = stream.height();
        if (front == null || !front.matches(w, h)) {
            releaseTextures();
            front = PreviewVideoTexture.create(clipId, w, h);
        }
        LoopMap loop = pipeline.loop();
        boolean wrapped = !awaitingSeek && frontPosition != Long.MIN_VALUE
                && loop.iterationOf(slot.position()) > loop.iterationOf(frontPosition);
        if (wrapped) {
            if (back == null || !back.matches(w, h)) {
                if (back != null) {
                    back.release();
                }
                back = PreviewVideoTexture.create(clipId, w, h);
            }
            PreviewVideoTexture previous = front;
            front = back;
            back = previous;
            wrapFadeStartMs = nowMs;
        }
        front.upload(slot.pixels());
        frontPosition = slot.position();
        frontFrame = slot.frame();
        if (firstFrameMs == Long.MIN_VALUE) {
            firstFrameMs = nowMs;
        }
        if (awaitingSeek && slot.position() >= awaitedPosition) {
            awaitingSeek = false;
            clock.unstall(nowMs);
        }
    }

    // ----------------------------------------------------------------------------------------------------------------
    // Drawing
    // ----------------------------------------------------------------------------------------------------------------

    /**
     * Draws the current frame into the given rectangle. {@code u0..v1} select a window of the frame in 0..1 (Ken
     * Burns); {@code alpha} multiplies everything. Draws nothing while there is no frame yet.
     */
    public void draw(GuiGraphics g, float x0, float y0, float x1, float y1, float u0, float v0, float u1, float v1, float alpha) {
        if (closed || alpha <= 0.0F) {
            return;
        }
        if (legacy) {
            LegacySheetPreview.draw(g, clipId, frontFrame, x0, y0, x1, y1, u0, v0, u1, v1, alpha);
            return;
        }
        if (front == null || frontPosition == Long.MIN_VALUE) {
            return;
        }
        long sinceWrap = lastUpdateMs - wrapFadeStartMs;
        if (back != null && wrapFadeStartMs != Long.MIN_VALUE && sinceWrap >= 0L && sinceWrap < WRAP_FADE_MS) {
            float t = sinceWrap / (float) WRAP_FADE_MS;
            float eased = t * t * (3.0F - 2.0F * t);
            PreviewDraw.texturedQuad(g, back.location(), x0, y0, x1, y1, u0, v0, u1, v1, alpha);
            PreviewDraw.texturedQuad(g, front.location(), x0, y0, x1, y1, u0, v0, u1, v1, alpha * eased);
        } else {
            PreviewDraw.texturedQuad(g, front.location(), x0, y0, x1, y1, u0, v0, u1, v1, alpha);
        }
    }

    /** True once a frame can be drawn. */
    public boolean hasFrame() {
        return !closed && (legacy || (front != null && frontPosition != Long.MIN_VALUE));
    }

    /** 0..1 fade-in of the very first frame. */
    public float firstFrameAlpha(long nowMs) {
        if (firstFrameMs == Long.MIN_VALUE) {
            return 0.0F;
        }
        long t = nowMs - firstFrameMs;
        return t >= FIRST_FRAME_FADE_MS ? 1.0F : Math.max(0.0F, t / (float) FIRST_FRAME_FADE_MS);
    }

    /** Milliseconds this player has been waiting without a frame (for delayed loading indicators). */
    public long waitingMs(long nowMs) {
        return hasFrame() ? 0L : Math.max(0L, nowMs - createdMs);
    }

    /** True while a seek or start is still waiting for its first frame. */
    public boolean isBuffering() {
        return clock != null && clock.isStalled();
    }

    // ----------------------------------------------------------------------------------------------------------------
    // Playback control (also the PonderController.Player contract)
    // ----------------------------------------------------------------------------------------------------------------

    @Override
    public boolean isReady() {
        return !closed && status == Status.READY && clock != null;
    }

    @Override
    public int frameCount() {
        return clip == null ? 1 : clip.frames();
    }

    @Override
    public int stopCount() {
        return clip == null ? 0 : clip.stopCount();
    }

    @Override
    public int stopFrame(int index) {
        return clip.stop(index);
    }

    @Override
    public int currentFrame() {
        return clock == null ? Math.max(0, frontFrame) : clock.frame();
    }

    @Override
    public int nearestKeyframe(int frame) {
        if (legacy || pipeline == null || pipeline.state() != FramePipeline.State.READY) {
            return Math.max(0, Math.min(frameCount() - 1, frame));
        }
        LoopMap loop = pipeline.loop();
        int keyframe = pipeline.stream().nearestKeyframe(loop.clampFrame(frame));
        return loop.clampFrame(keyframe);
    }

    @Override
    public void play(long nowMs) {
        playing = true;
        if (clock != null) {
            clock.play(nowMs);
        }
    }

    @Override
    public void pause(long nowMs) {
        playing = false;
        if (clock != null) {
            clock.pause(nowMs);
        }
    }

    public boolean isPlaying() {
        return playing;
    }

    @Override
    public void seekFrame(int frame, long nowMs, boolean armStopAtTarget) {
        if (clock == null) {
            pendingSeekFrame = Math.max(0, frame);
            pendingSeekArm = armStopAtTarget;
            return;
        }
        LoopMap loop = clock.loop();
        long position = loop.positionInIterationOf(clock.position(), loop.clampFrame(frame));
        clock.seek(position, nowMs, armStopAtTarget);
        pendingStopHit = -1;
        if (legacy) {
            frontFrame = clock.frame();
            frontPosition = position;
            return;
        }
        if (pipeline != null) {
            pipeline.seek(position);
            clock.stall();
            awaitingSeek = true;
            awaitedPosition = position;
            stallStartMs = nowMs;
        }
    }

    @Override
    public int pollStopHit() {
        int hit = pendingStopHit;
        pendingStopHit = -1;
        return hit;
    }

    // ----------------------------------------------------------------------------------------------------------------
    // Accessors
    // ----------------------------------------------------------------------------------------------------------------

    public String clipId() {
        return clipId;
    }

    public Kind kind() {
        return kind;
    }

    public Status status() {
        return status;
    }

    public boolean isLegacy() {
        return legacy;
    }

    /** Reconciled clip metadata, or null while loading / missing. */
    public PreviewClip clip() {
        return clip;
    }

    /** Frame index currently on the texture (-1 before the first frame). */
    public int displayedFrame() {
        return frontFrame;
    }

    /** Progress 0..1 through the loop of the frame on screen (compact progress hairline). */
    public float loopProgress() {
        if (clock == null || frontPosition == Long.MIN_VALUE) {
            return 0.0F;
        }
        LoopMap loop = clock.loop();
        int length = loop.length();
        return length <= 1 ? 0.0F : (loop.frameOf(frontPosition) - loop.start()) / (float) (length - 1);
    }

    public boolean isClosed() {
        return closed;
    }

    public void close() {
        if (closed) {
            return;
        }
        closed = true;
        OPEN.remove(this);
        if (pipeline != null) {
            pipeline.close();
            pipeline = null;
        }
        releaseTextures();
    }

    private void releaseTextures() {
        if (front != null) {
            front.release();
            front = null;
        }
        if (back != null) {
            back.release();
            back = null;
        }
        wrapFadeStartMs = Long.MIN_VALUE;
    }
}
