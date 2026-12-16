package net.simpleraces.client.gui.preview;

/**
 * Maps a monotonically increasing playback <em>position</em> (frames since the start of loop iteration 0) onto
 * frame indices of the loop range {@code [start, end)}. Position 0 is frame {@code start} of iteration 0.
 * Pure Java.
 */
public record LoopMap(int start, int end) {
    public LoopMap {
        if (start < 0 || end <= start) {
            throw new IllegalArgumentException("invalid loop [" + start + ", " + end + ")");
        }
    }

    public int length() {
        return end - start;
    }

    public int frameOf(long position) {
        return start + (int) Math.floorMod(position, (long) length());
    }

    public long iterationOf(long position) {
        return Math.floorDiv(position, (long) length());
    }

    /** Position of {@code frame} (clamped into the loop) within the given iteration. */
    public long positionOf(int frame, long iteration) {
        int clamped = clampFrame(frame);
        return iteration * length() + (clamped - start);
    }

    /** Position of {@code frame} within the iteration that contains {@code reference}. */
    public long positionInIterationOf(long reference, int frame) {
        return positionOf(frame, iterationOf(reference));
    }

    /** The first position at or after {@code from} that shows {@code frame}. */
    public long nextPositionOf(int frame, long from) {
        long p = positionInIterationOf(from, frame);
        return p >= from ? p : p + length();
    }

    public int clampFrame(int frame) {
        return Math.max(start, Math.min(end - 1, frame));
    }

    public boolean contains(int frame) {
        return frame >= start && frame < end;
    }
}
