package net.simpleraces.client.gui.preview;

/**
 * Placement of the ponder callout card inside the video (pure Java): beside the focus circle, without covering its
 * core.
 *
 * <p>The card is tried on the four sides of the focus at its standard width. When a side has less room than that
 * (a centred focus in a small video), a narrower and taller card is tried there as well, so it can still sit next to
 * the focus instead of on top of it. Each candidate is clamped into the video and scored by how much of the focus
 * core it covers first, then by how far it had to move and by side preference. A wide focus is an area rather than a
 * point: only its middle ({@link #CORE_FRACTION} of the video height) has to stay clear.
 */
public final class CalloutLayout {
    /** Distance of the card from the video edges. */
    public static final int MARGIN = 6;
    /** Narrowest card: 96 px of text still holds about three words per line. */
    public static final int MIN_WIDTH = 112;
    public static final int MAX_WIDTH = 216;
    /** Largest radius of the focus core, as a share of the video height. */
    public static final float CORE_FRACTION = 0.2F;
    /** Preferred gap between the focus core and the card. */
    private static final float GAP = 12.0F;
    /** Gap a narrowed card keeps from the focus core. */
    private static final float MIN_GAP = 4.0F;

    /** Height of a card {@code width} px wide with its text wrapped to that width, at most {@code maxHeight}. */
    @FunctionalInterface
    public interface Measure {
        int height(int width, int maxHeight);
    }

    /** Card rectangle in GUI pixels. */
    public record Placement(int x, int y, int width, int height) {
    }

    private CalloutLayout() {
    }

    /** Standard card width for a video {@code vw} px wide. */
    public static int standardWidth(int vw) {
        return Math.max(MIN_WIDTH, Math.min(MAX_WIDTH, Math.round(vw * 0.42F)));
    }

    /**
     * @param bottomReserve share of the video height at the bottom the card keeps clear (HUD clips)
     * @param radius        focus radius in GUI pixels (ignored without a focus)
     * @param measure       card height for a given width
     */
    public static Placement place(int vx, int vy, int vw, int vh, float bottomReserve, boolean hasFocus,
                                  float cx, float cy, float radius, Measure measure) {
        int minX = vx + MARGIN;
        int minY = vy + MARGIN;
        int right = vx + vw - MARGIN;
        int bottom = Math.max(minY + 1, vy + vh - MARGIN - Math.round(vh * bottomReserve));
        int maxHeight = Math.max(1, vy + vh - MARGIN - minY);
        int w0 = Math.max(1, Math.min(standardWidth(vw), right - minX));
        int h0 = measure.height(w0, maxHeight);
        if (!hasFocus) {
            return new Placement(minX + 2, Math.max(minY, bottom - h0 - 2), w0, h0);
        }

        float core = Math.min(radius, vh * CORE_FRACTION);
        float r = core * 1.05F;
        Best best = new Best();
        // Standard width on every side: right, left, below, above.
        best.consider(0, cx + core + GAP, cy - h0 / 2.0F, w0, h0, w0, minX, minY, right, bottom, cx, cy, r);
        best.consider(1, cx - core - GAP - w0, cy - h0 / 2.0F, w0, h0, w0, minX, minY, right, bottom, cx, cy, r);
        best.consider(2, cx - w0 / 2.0F, cy + core + GAP, w0, h0, w0, minX, minY, right, bottom, cx, cy, r);
        best.consider(3, cx - w0 / 2.0F, cy - core - GAP - h0, w0, h0, w0, minX, minY, right, bottom, cx, cy, r);
        // Narrower (and taller) cards where a side is too tight for the standard one.
        int fitRight = (int) Math.floor(right - (cx + r) - MIN_GAP);
        if (fitRight < w0 && fitRight >= MIN_WIDTH) {
            int h = measure.height(fitRight, maxHeight);
            best.consider(0, cx + core + GAP, cy - h / 2.0F, fitRight, h, w0, minX, minY, right, bottom, cx, cy, r);
        }
        int fitLeft = (int) Math.floor((cx - r) - MIN_GAP - minX);
        if (fitLeft < w0 && fitLeft >= MIN_WIDTH) {
            int h = measure.height(fitLeft, maxHeight);
            best.consider(1, cx - core - GAP - fitLeft, cy - h / 2.0F, fitLeft, h, w0, minX, minY, right, bottom, cx, cy, r);
        }
        return new Placement(best.x, best.y, best.w, best.h);
    }

    private static final class Best {
        double score = Double.MAX_VALUE;
        int x;
        int y;
        int w;
        int h;

        void consider(int side, float wantX, float wantY, int w, int h, int standardW, int minX, int minY, int right,
                      int bottom, float cx, float cy, float r) {
            int x = Math.round(Math.max(minX, Math.min(right - w, wantX)));
            int y = Math.round(Math.max(minY, Math.min(Math.max(minY, bottom - h), wantY)));
            double overlapW = Math.max(0.0, Math.min(x + w, cx + r) - Math.max(x, cx - r));
            double overlapH = Math.max(0.0, Math.min(y + h, cy + r) - Math.max(y, cy - r));
            double moved = Math.abs(x - wantX) + Math.abs(y - wantY);
            double s = overlapW * overlapH * 20.0 + moved + side * 4.0 + (standardW - w) * 0.5;
            if (s < score) {
                score = s;
                this.x = x;
                this.y = y;
                this.w = w;
                this.h = h;
            }
        }
    }
}
