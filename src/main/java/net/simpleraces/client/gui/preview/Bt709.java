package net.simpleraces.client.gui.preview;

/**
 * BT.709 limited (TV) range YUV 4:2:0 to packed RGBA conversion in 16.16 fixed point (pure Java).
 *
 * <p>Chroma is upsampled bilinearly for <em>centre</em> siting ({@code chroma_sample_loc_type} 1: every chroma sample
 * sits in the middle of its 2x2 luma block), which is what the preview encoder produces (swscale's default output
 * siting) and signals. Both directions blend the two nearest chroma samples 3:1: every luma row its two nearest
 * chroma rows, every luma column its two nearest chroma columns. Intermediate chroma keeps two extra bits (quarter
 * steps), so the result stays within one level of an exact floating-point conversion.
 *
 * <p>Input samples are JCodec's <em>signed</em> bytes (real value = {@code sample + 128}). Output pixels are ints laid
 * out as {@code 0xAABBGGRR}, i.e. R, G, B, A in memory on little-endian machines, which is what an OpenGL
 * {@code GL_RGBA / GL_UNSIGNED_BYTE} upload and Minecraft's {@code NativeImage} expect.
 */
public final class Bt709 {
    private static final int ONE_HALF = 1 << 15;
    /** Indexed by the real luma value 0..255. */
    private static final int[] Y_TERM = new int[256];
    /** Indexed by four times the real chroma value (0..1020). */
    private static final int[] V_TO_R = new int[1024];
    private static final int[] U_TO_G = new int[1024];
    private static final int[] V_TO_G = new int[1024];
    private static final int[] U_TO_B = new int[1024];

    static {
        for (int value = 0; value < 256; value++) {
            Y_TERM[value] = (int) Math.round(1.164383 * (value - 16) * 65536.0) + ONE_HALF;
        }
        for (int quarter = 0; quarter < 1024; quarter++) {
            double c = quarter / 4.0 - 128.0;
            V_TO_R[quarter] = (int) Math.round(1.792741 * c * 65536.0);
            U_TO_G[quarter] = (int) Math.round(-0.213249 * c * 65536.0);
            V_TO_G[quarter] = (int) Math.round(-0.532909 * c * 65536.0);
            U_TO_B[quarter] = (int) Math.round(2.112402 * c * 65536.0);
        }
    }

    private Bt709() {
    }

    /** Real 0..255 value of a JCodec signed sample. */
    public static int sampleValue(byte sample) {
        return sample + 128;
    }

    /** Length of the scratch array {@link #toRgba} needs for pictures {@code width} pixels wide. */
    public static int scratchSize(int width) {
        return 2 * (((width + 1) >> 1) + 1);
    }

    /**
     * Converts a {@code width x height} window of a 4:2:0 picture.
     *
     * @param y       luma plane
     * @param yOff    index of the top-left luma sample of the window
     * @param yStride luma row stride
     * @param u       Cb plane
     * @param v       Cr plane
     * @param cOff    index of the top-left chroma sample of the window
     * @param cStride chroma row stride
     * @param out     destination, {@code out[outOff + row * outStride + x]}
     * @param scratch at least {@link #scratchSize}{@code (width)} ints, reused between calls
     */
    public static void toRgba(byte[] y, int yOff, int yStride, byte[] u, byte[] v, int cOff, int cStride,
                              int width, int height, int[] out, int outOff, int outStride, int[] scratch) {
        int cw = (width + 1) >> 1;
        int ch = (height + 1) >> 1;
        int vBase = cw + 1;
        for (int row = 0; row < height; row++) {
            // Vertical 3:1 blend of the two nearest chroma rows, in quarter steps (signed samples: +128 each).
            int k = row >> 1;
            int k2 = (row & 1) == 0 ? (k > 0 ? k - 1 : 0) : (k + 1 < ch ? k + 1 : ch - 1);
            int a = cOff + k * cStride;
            int b = cOff + k2 * cStride;
            for (int j = 0; j < cw; j++) {
                scratch[j] = 3 * u[a + j] + u[b + j] + 512;
                scratch[vBase + j] = 3 * v[a + j] + v[b + j] + 512;
            }
            scratch[cw] = scratch[cw - 1];
            scratch[vBase + cw] = scratch[vBase + cw - 1];

            int yp = yOff + row * yStride;
            int op = outOff + row * outStride;
            int x = 0;
            // Horizontal 3:1 blend: the even column of a pair leans on the chroma column to its left, the odd one on
            // the column to its right (edges repeat the outermost column; scratch[cw] holds the right-hand copy).
            for (int j = 0; x + 1 < width; j++, x += 2) {
                int jl = j > 0 ? j - 1 : 0;
                int uc = 3 * scratch[j] + 2;
                int vc = 3 * scratch[vBase + j] + 2;
                int u0 = (uc + scratch[jl]) >> 2;
                int v0 = (vc + scratch[vBase + jl]) >> 2;
                int u1 = (uc + scratch[j + 1]) >> 2;
                int v1 = (vc + scratch[vBase + j + 1]) >> 2;
                int l0 = Y_TERM[y[yp + x] + 128];
                int l1 = Y_TERM[y[yp + x + 1] + 128];
                out[op + x] = pack(l0 + V_TO_R[v0], l0 + U_TO_G[u0] + V_TO_G[v0], l0 + U_TO_B[u0]);
                out[op + x + 1] = pack(l1 + V_TO_R[v1], l1 + U_TO_G[u1] + V_TO_G[v1], l1 + U_TO_B[u1]);
            }
            if (x < width) {
                int j = x >> 1;
                int jl = j > 0 ? j - 1 : 0;
                int u0 = (3 * scratch[j] + scratch[jl] + 2) >> 2;
                int v0 = (3 * scratch[vBase + j] + scratch[vBase + jl] + 2) >> 2;
                int l0 = Y_TERM[y[yp + x] + 128];
                out[op + x] = pack(l0 + V_TO_R[v0], l0 + U_TO_G[u0] + V_TO_G[v0], l0 + U_TO_B[u0]);
            }
        }
    }

    private static int pack(int r, int g, int b) {
        r >>= 16;
        g >>= 16;
        b >>= 16;
        r = r < 0 ? 0 : (r > 255 ? 255 : r);
        g = g < 0 ? 0 : (g > 255 ? 255 : g);
        b = b < 0 ? 0 : (b > 255 ? 255 : b);
        return 0xFF000000 | (b << 16) | (g << 8) | r;
    }
}
