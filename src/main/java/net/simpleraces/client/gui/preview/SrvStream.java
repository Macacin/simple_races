package net.simpleraces.client.gui.preview;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.zip.CRC32;

/**
 * A parsed and validated {@code .srv} preview stream (pure Java, no Minecraft classes).
 *
 * <p>Layout, all integers big-endian:
 * <pre>
 * header (24 bytes): magic "SRV1", u16 version (=1), u16 flags (=0), u16 width, u16 height,
 *                    u16 fpsNum, u16 fpsDen, u32 frameCount, u16 gopSize, u16 reserved (=0)
 * index:             frameCount x 8 bytes: u32 offset (absolute), u32 sizeAndFlags (bits 0..30 size, bit 31 keyframe)
 * payload:           one H.264 Annex-B access unit per frame, in display order
 * </pre>
 *
 * <p>The backing array is shared and must be treated as read-only: H.264 decoders that unescape NAL units in place
 * must work on a copy of the access unit (see {@link SrvDecodeSession}).
 */
public final class SrvStream {
    public static final int HEADER_SIZE = 24;
    public static final int INDEX_ENTRY_SIZE = 8;
    public static final int SUPPORTED_VERSION = 1;
    public static final int MAX_DIMENSION = 4096;
    public static final int MAX_FRAMES = 1 << 20;
    private static final byte[] MAGIC = "SRV1".getBytes(StandardCharsets.US_ASCII);

    private final byte[] data;
    private final int version;
    private final int flags;
    private final int width;
    private final int height;
    private final int fpsNum;
    private final int fpsDen;
    private final int frameCount;
    private final int gopSize;
    private final int[] offsets;
    private final int[] sizes;
    private final boolean[] keyframes;
    private final int[] keyframeAtOrBefore;
    private final int keyframeCount;
    private final int maxAuSize;
    private final long fingerprint;

    private SrvStream(byte[] data, int version, int flags, int width, int height, int fpsNum, int fpsDen,
                      int frameCount, int gopSize, int[] offsets, int[] sizes, boolean[] keyframes, long fingerprint) {
        this.data = data;
        this.fingerprint = fingerprint;
        this.version = version;
        this.flags = flags;
        this.width = width;
        this.height = height;
        this.fpsNum = fpsNum;
        this.fpsDen = fpsDen;
        this.frameCount = frameCount;
        this.gopSize = gopSize;
        this.offsets = offsets;
        this.sizes = sizes;
        this.keyframes = keyframes;
        this.keyframeAtOrBefore = new int[frameCount];
        int last = 0;
        int count = 0;
        int max = 0;
        for (int i = 0; i < frameCount; i++) {
            if (keyframes[i]) {
                last = i;
                count++;
            }
            keyframeAtOrBefore[i] = last;
            max = Math.max(max, sizes[i]);
        }
        this.keyframeCount = count;
        this.maxAuSize = max;
    }

    /**
     * Parses and validates header, index and the NAL structure of every access unit (see
     * {@link #validateAccessUnit}). The slice data itself is not inspected.
     *
     * @throws IOException if the data is not a valid SRV1 stream
     */
    public static SrvStream parse(byte[] data) throws IOException {
        if (data == null || data.length < HEADER_SIZE) {
            throw new IOException("SRV stream too short: " + (data == null ? 0 : data.length) + " bytes");
        }
        for (int i = 0; i < MAGIC.length; i++) {
            if (data[i] != MAGIC[i]) {
                throw new IOException("Not an SRV1 stream (bad magic)");
            }
        }
        int version = u16(data, 4);
        int flags = u16(data, 6);
        int width = u16(data, 8);
        int height = u16(data, 10);
        int fpsNum = u16(data, 12);
        int fpsDen = u16(data, 14);
        long frameCountL = u32(data, 16);
        int gopSize = u16(data, 20);
        if (version != SUPPORTED_VERSION) {
            throw new IOException("Unsupported SRV version " + version);
        }
        if (width <= 0 || height <= 0 || width > MAX_DIMENSION || height > MAX_DIMENSION) {
            throw new IOException("Invalid SRV dimensions " + width + "x" + height);
        }
        if (fpsNum <= 0 || fpsDen <= 0 || fpsNum / (double) fpsDen > 240.0) {
            throw new IOException("Invalid SRV frame rate " + fpsNum + "/" + fpsDen);
        }
        if (frameCountL <= 0 || frameCountL > MAX_FRAMES) {
            throw new IOException("Invalid SRV frame count " + frameCountL);
        }
        int frameCount = (int) frameCountL;
        long indexEnd = HEADER_SIZE + (long) frameCount * INDEX_ENTRY_SIZE;
        if (indexEnd > data.length) {
            throw new IOException("SRV index truncated (" + frameCount + " frames, " + data.length + " bytes)");
        }
        int[] offsets = new int[frameCount];
        int[] sizes = new int[frameCount];
        boolean[] keyframes = new boolean[frameCount];
        for (int i = 0; i < frameCount; i++) {
            int base = HEADER_SIZE + i * INDEX_ENTRY_SIZE;
            long offset = u32(data, base);
            long sizeAndFlags = u32(data, base + 4);
            long size = sizeAndFlags & 0x7FFFFFFFL;
            if (size <= 0) {
                throw new IOException("SRV frame " + i + " is empty");
            }
            if (offset < indexEnd || offset + size > data.length) {
                throw new IOException("SRV frame " + i + " out of bounds (offset " + offset + ", size " + size + ")");
            }
            offsets[i] = (int) offset;
            sizes[i] = (int) size;
            keyframes[i] = (sizeAndFlags & 0x80000000L) != 0;
            validateAccessUnit(data, i, offsets[i], sizes[i], keyframes[i]);
        }
        if (!keyframes[0]) {
            throw new IOException("SRV frame 0 is not a keyframe");
        }
        CRC32 crc = new CRC32();
        crc.update(data, 0, data.length);
        long fingerprint = ((long) data.length << 32) ^ crc.getValue();
        return new SrvStream(data, version, flags, width, height, fpsNum, fpsDen, frameCount, gopSize,
                offsets, sizes, keyframes, fingerprint);
    }

    /**
     * Checks one access unit against the SRV1 contract without decoding it: it starts with an access unit delimiter,
     * holds exactly one slice, no NAL header has its forbidden bit set, and the keyframe flag matches the content
     * (a keyframe is an IDR slice with SPS and PPS; other frames have no IDR). JCodec 0.2.5 can loop forever on
     * malformed input, so a stream that breaks the structure is refused before any decoding.
     */
    private static void validateAccessUnit(byte[] d, int frame, int off, int size, boolean keyframe) throws IOException {
        int end = off + size;
        int firstType = -1;
        int slices = 0;
        boolean idr = false;
        boolean sps = false;
        boolean pps = false;
        int i = off;
        while (i + 2 < end) {
            if (d[i] != 0 || d[i + 1] != 0 || d[i + 2] != 1) {
                i++;
                continue;
            }
            if (firstType < 0 && i - off > 1) {
                throw new IOException("SRV frame " + frame + " does not start with a NAL unit");
            }
            int headerAt = i + 3;
            if (headerAt >= end) {
                throw new IOException("SRV frame " + frame + " ends with an empty NAL unit");
            }
            int header = d[headerAt] & 0xFF;
            if ((header & 0x80) != 0) {
                throw new IOException("SRV frame " + frame + " has a corrupt NAL header");
            }
            int type = header & 0x1F;
            if (firstType < 0) {
                firstType = type;
            }
            switch (type) {
                case 1 -> slices++;
                case 5 -> {
                    slices++;
                    idr = true;
                }
                case 7 -> sps = true;
                case 8 -> pps = true;
                default -> {
                }
            }
            i = headerAt + 1;
        }
        if (firstType != 9) {
            throw new IOException("SRV frame " + frame + " does not start with an access unit delimiter");
        }
        if (slices != 1) {
            throw new IOException("SRV frame " + frame + " has " + slices + " slices (exactly one is supported)");
        }
        if (keyframe != idr) {
            throw new IOException("SRV frame " + frame + (keyframe ? " is flagged as a keyframe but is not an IDR picture"
                    : " is an IDR picture without the keyframe flag"));
        }
        if (keyframe && (!sps || !pps)) {
            throw new IOException("SRV keyframe " + frame + " lacks its SPS/PPS");
        }
    }

    private static int u16(byte[] d, int o) {
        return ((d[o] & 0xFF) << 8) | (d[o + 1] & 0xFF);
    }

    private static long u32(byte[] d, int o) {
        return ((long) (d[o] & 0xFF) << 24) | ((d[o + 1] & 0xFF) << 16) | ((d[o + 2] & 0xFF) << 8) | (d[o + 3] & 0xFF);
    }

    /** The whole file; read-only by contract. */
    public byte[] data() {
        return data;
    }

    public int sizeBytes() {
        return data.length;
    }

    public int version() {
        return version;
    }

    public int flags() {
        return flags;
    }

    public int width() {
        return width;
    }

    public int height() {
        return height;
    }

    public int fpsNum() {
        return fpsNum;
    }

    public int fpsDen() {
        return fpsDen;
    }

    public double fps() {
        return fpsNum / (double) fpsDen;
    }

    public int frameCount() {
        return frameCount;
    }

    /** Nominal keyframe interval written by the encoder (informational). */
    public int gopSize() {
        return gopSize;
    }

    public int keyframeCount() {
        return keyframeCount;
    }

    public int maxAuSize() {
        return maxAuSize;
    }

    /** Identifies the file content (size and CRC-32), e.g. to remember a stream that hung the decoder. */
    public long fingerprint() {
        return fingerprint;
    }

    public int auOffset(int frame) {
        return offsets[frame];
    }

    public int auSize(int frame) {
        return sizes[frame];
    }

    public boolean isKeyframe(int frame) {
        return frame >= 0 && frame < frameCount && keyframes[frame];
    }

    /** The nearest keyframe at or before {@code frame} (clamped into the stream). */
    public int keyframeAtOrBefore(int frame) {
        if (frame <= 0) {
            return 0;
        }
        return keyframeAtOrBefore[Math.min(frame, frameCount - 1)];
    }

    /** The first keyframe strictly after {@code frame}, or -1 if there is none. */
    public int keyframeAfter(int frame) {
        for (int i = Math.max(0, frame + 1); i < frameCount; i++) {
            if (keyframes[i]) {
                return i;
            }
        }
        return -1;
    }

    /** The keyframe closest to {@code frame} (ties go to the earlier one). */
    public int nearestKeyframe(int frame) {
        int clamped = Math.max(0, Math.min(frameCount - 1, frame));
        int before = keyframeAtOrBefore(clamped);
        int after = keyframeAfter(clamped);
        if (after < 0 || clamped - before <= after - clamped) {
            return before;
        }
        return after;
    }

    @Override
    public String toString() {
        return "SrvStream[" + width + "x" + height + " @" + fpsNum + "/" + fpsDen + ", " + frameCount + " frames, "
                + keyframeCount + " keyframes, " + data.length + " bytes]";
    }
}
