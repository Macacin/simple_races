import net.simpleraces.shadow.jcodec.codecs.h264.H264Decoder;
import net.simpleraces.shadow.jcodec.codecs.h264.io.model.Frame;

import java.io.BufferedInputStream;
import java.io.EOFException;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.lang.reflect.Field;
import java.nio.ByteBuffer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;

/**
 * Verifies race ability preview videos ({@code .srv}, written by tools/previews/encode.py) the way the in-game player
 * decodes them: with the JCodec 0.2.5 copy relocated into the mod (net.simpleraces.shadow.jcodec) and a fresh
 * {@link H264Decoder} for every GOP, because one decoder instance must never cross an IDR.
 *
 * <p>Per file it checks the container (header, index, one access unit per frame) and the bitstream rules the decoder
 * depends on (AUD first, SPS+PPS+IDR on keyframes, exactly one slice per frame, only I/P slices, High 4:2:0 8-bit),
 * compares every decoded frame with ffmpeg's decode of the same Annex-B stream (PSNR per GOP, luma and chroma) and
 * measures JCodec decode time and a plain-Java BT.709 limited-range YUV to RGBA conversion per frame.</p>
 *
 * <p>JCodec 0.2.5 removes emulation prevention bytes <b>in place</b>: {@code decodeFrame} rewrites the buffer it is
 * given. Decoding the same array twice therefore feeds it corrupted data, which can make the CABAC reader spin forever
 * ({@code CABAC.readRefIdx}). Every decode here gets a fresh copy of the access unit, as the player must do.</p>
 *
 * <pre>
 * java -cp &lt;jcodec-h264-0.2.5-simpleraces.jar&gt;:&lt;classes&gt; SrvVerify [--ffmpeg PATH] [--min-psnr DB]
 *      [--passes N] [--warmup] file.srv...
 * </pre>
 * Prints a readable report and one {@code RESULT {json}} line per file. Exit code 0 = every file passed,
 * 1 = a check failed, 2 = usage or I/O error.
 */
public final class SrvVerify {
    private static final int HEADER = 24;
    private static final double PSNR_IDENTICAL = 100.0;

    private static final Field TP = field("tp");
    private static final Field THREADED = field("threaded");

    private static String ffmpeg = "ffmpeg";
    private static double minPsnr = 38.0;
    private static int passes = 2;

    private SrvVerify() {}

    // ------------------------------------------------------------------ container

    static final class Srv {
        Path path;
        byte[] data;
        int width, height, fpsNum, fpsDen, frames, gop;
        int[] off, size;
        boolean[] key;
        final List<String> errors = new ArrayList<>();
        final List<String> notes = new ArrayList<>();
        int refs = -1;
        String profile = "?";
    }

    static Srv parse(Path p) throws IOException {
        Srv s = new Srv();
        s.path = p;
        s.data = Files.readAllBytes(p);
        byte[] d = s.data;
        ByteBuffer b = ByteBuffer.wrap(d); // big-endian
        if (d.length < HEADER) throw new IOException("file shorter than the 24 byte header");
        if (d[0] != 'S' || d[1] != 'R' || d[2] != 'V' || d[3] != '1') throw new IOException("bad magic, expected SRV1");
        int version = u16(b, 4), flags = u16(b, 6);
        s.width = u16(b, 8);
        s.height = u16(b, 10);
        s.fpsNum = u16(b, 12);
        s.fpsDen = u16(b, 14);
        long frames = b.getInt(16) & 0xFFFFFFFFL;
        s.gop = u16(b, 20);
        int reserved = u16(b, 22);
        if (version != 1) s.errors.add("version " + version + " (expected 1)");
        if (flags != 0) s.errors.add("flags " + flags + " (expected 0)");
        if (reserved != 0) s.errors.add("reserved field " + reserved + " (expected 0)");
        if (s.width == 0 || s.height == 0 || (s.width & 1) != 0 || (s.height & 1) != 0) {
            s.errors.add("bad size " + s.width + "x" + s.height);
        }
        if (s.fpsNum == 0 || s.fpsDen == 0) s.errors.add("bad frame rate " + s.fpsNum + "/" + s.fpsDen);
        if (s.gop == 0) s.errors.add("gopSize is 0");
        if (frames == 0 || HEADER + 8 * frames > d.length) throw new IOException("bad frame count " + frames);
        s.frames = (int) frames;
        s.off = new int[s.frames];
        s.size = new int[s.frames];
        s.key = new boolean[s.frames];
        long payloadStart = HEADER + 8L * s.frames;
        long prevEnd = payloadStart;
        int gaps = 0;
        for (int i = 0; i < s.frames; i++) {
            long off = b.getInt(HEADER + 8 * i) & 0xFFFFFFFFL;
            int sf = b.getInt(HEADER + 8 * i + 4);
            int size = sf & 0x7FFFFFFF;
            if (off < prevEnd || off + size > d.length || size == 0) {
                throw new IOException("index entry " + i + " out of order or out of bounds (offset " + off + ", size " + size + ")");
            }
            if (off != prevEnd) gaps++;
            s.off[i] = (int) off;
            s.size[i] = size;
            s.key[i] = sf < 0;
            prevEnd = off + size;
        }
        if (gaps > 0) s.notes.add(gaps + " gaps between access units");
        if (prevEnd != d.length) s.notes.add((d.length - prevEnd) + " trailing bytes after the last access unit");
        if (!s.key[0]) s.errors.add("frame 0 is not a keyframe");
        for (int i = 0; i < s.frames; i++) checkAccessUnit(s, i);
        return s;
    }

    private static int u16(ByteBuffer b, int at) {
        return b.getShort(at) & 0xFFFF;
    }

    // ------------------------------------------------------------------ bitstream rules

    private static void checkAccessUnit(Srv s, int i) {
        byte[] d = s.data;
        int start = s.off[i], end = start + s.size[i];
        List<int[]> nals = new ArrayList<>(); // {header index, nal type}
        for (int p = start; p + 3 < end; ) {
            if (d[p] == 0 && d[p + 1] == 0 && d[p + 2] == 1) {
                nals.add(new int[]{p + 3, d[p + 3] & 0x1F});
                p += 3;
            } else {
                p++;
            }
        }
        boolean startCodeFirst = (d[start] == 0 && d[start + 1] == 0 && d[start + 2] == 1)
                || (s.size[i] > 4 && d[start] == 0 && d[start + 1] == 0 && d[start + 2] == 0 && d[start + 3] == 1);
        if (!startCodeFirst || nals.isEmpty() || nals.get(0)[1] != 9) {
            fail(s, "frame " + i + ": access unit does not start with an AUD NAL");
            return;
        }
        int slices = 0, idr = 0, sliceAt = -1;
        boolean sps = false, pps = false;
        for (int[] n : nals) {
            switch (n[1]) {
                case 1, 5 -> {
                    slices++;
                    if (n[1] == 5) idr++;
                    if (sliceAt < 0) sliceAt = n[0];
                }
                case 7 -> {
                    if (slices == 0) sps = true;
                    readSps(s, n[0], end);
                }
                case 8 -> {
                    if (slices == 0) pps = true;
                }
                default -> {
                }
            }
        }
        if (slices != 1) fail(s, "frame " + i + ": " + slices + " slices (exactly 1 required)");
        if (s.key[i] != (idr > 0)) {
            fail(s, "frame " + i + ": keyframe flag " + s.key[i] + " but IDR slice " + (idr > 0));
        }
        if (s.key[i] && (!sps || !pps)) fail(s, "frame " + i + ": keyframe without SPS+PPS before the IDR slice");
        if (sliceAt >= 0) {
            Bits r = new Bits(d, sliceAt + 1, end);
            int firstMb = r.ue();
            int type = r.ue() % 5;
            if (firstMb != 0) fail(s, "frame " + i + ": slice starts at macroblock " + firstMb);
            if (type != 0 && type != 2) fail(s, "frame " + i + ": slice type " + type + " (only P=0 and I=2 allowed)");
            if (s.key[i] && type != 2) fail(s, "frame " + i + ": IDR slice is not an I slice");
        }
    }

    private static void readSps(Srv s, int at, int end) {
        Bits r = new Bits(s.data, at + 1, end);
        int profile = r.u(8);
        r.u(16); // constraint flags + level
        r.ue(); // sps id
        int chroma = 1, depthY = 8, depthC = 8;
        if (profile == 100 || profile == 110 || profile == 122 || profile == 244 || profile == 44 || profile == 83
                || profile == 86 || profile == 118 || profile == 128 || profile == 138 || profile == 139 || profile == 134) {
            chroma = r.ue();
            if (chroma == 3) r.u(1);
            depthY = r.ue() + 8;
            depthC = r.ue() + 8;
            r.u(1); // qpprime_y_zero_transform_bypass
            if (r.u(1) == 1) {
                fail(s, "SPS carries scaling matrices");
                return;
            }
        }
        r.ue(); // log2_max_frame_num - 4
        int pocType = r.ue();
        if (pocType == 0) {
            r.ue();
        } else if (pocType == 1) {
            r.u(1);
            r.se();
            r.se();
            int n = r.ue();
            for (int k = 0; k < n; k++) r.se();
        }
        s.refs = r.ue();
        s.profile = (profile == 100 ? "High" : profile == 77 ? "Main" : profile == 66 ? "Baseline" : "profile " + profile)
                + " " + (chroma == 1 ? "4:2:0" : "chroma " + chroma) + " " + depthY + "-bit, refs " + s.refs + ", poc type " + pocType;
        if (profile != 100) fail(s, "SPS profile_idc " + profile + " (High = 100 expected)");
        if (chroma != 1 || depthY != 8 || depthC != 8) fail(s, "SPS is not 4:2:0 8-bit");
    }

    private static void fail(Srv s, String msg) {
        if (s.errors.size() < 20 && !s.errors.contains(msg)) s.errors.add(msg);
    }

    /** Exp-Golomb reader over a NAL payload that drops emulation prevention bytes. */
    static final class Bits {
        private final byte[] d;
        private final int end;
        private int pos;
        private int zeros;
        private int cur;
        private int left;

        Bits(byte[] d, int pos, int end) {
            this.d = d;
            this.pos = pos;
            this.end = end;
        }

        private int bit() {
            if (left == 0) {
                if (pos >= end) return 0;
                int v = d[pos++] & 0xFF;
                if (zeros >= 2 && v == 3) {
                    zeros = 0;
                    if (pos >= end) return 0;
                    v = d[pos++] & 0xFF;
                }
                zeros = v == 0 ? zeros + 1 : 0;
                cur = v;
                left = 8;
            }
            left--;
            return (cur >> left) & 1;
        }

        int u(int n) {
            int v = 0;
            for (int k = 0; k < n; k++) v = (v << 1) | bit();
            return v;
        }

        int ue() {
            int lz = 0;
            while (bit() == 0 && lz < 32) lz++;
            return lz == 0 ? 0 : ((1 << lz) - 1) + u(lz);
        }

        int se() {
            int v = ue();
            return (v & 1) == 1 ? (v + 1) / 2 : -(v / 2);
        }
    }

    // ------------------------------------------------------------------ decoding

    private static Field field(String name) {
        try {
            Field f = H264Decoder.class.getDeclaredField(name);
            f.setAccessible(true);
            return f;
        } catch (ReflectiveOperationException | RuntimeException e) {
            return null;
        }
    }

    /**
     * JCodec 0.2.5 creates a fixed thread pool in the H264Decoder constructor (field {@code tp}); its threads only start
     * when a frame has more than one slice. Turning {@code threaded} off and shutting the pool down right away
     * guarantees that the decoders discarded at every GOP never leak threads.
     */
    static H264Decoder newDecoder() {
        H264Decoder d = new H264Decoder();
        try {
            if (THREADED != null) THREADED.setBoolean(d, false);
            Object tp = TP == null ? null : TP.get(d);
            if (tp instanceof ExecutorService es) es.shutdownNow();
        } catch (ReflectiveOperationException | RuntimeException ignored) {
        }
        return d;
    }

    static byte[][] planeBuffers(int w, int h) {
        int aw = (w + 15) & ~15, ah = (h + 15) & ~15;
        int ySize = aw * (ah + 16);
        return new byte[][]{new byte[ySize], new byte[ySize / 4], new byte[ySize / 4]};
    }

    /** Fresh copy of one access unit: decodeFrame modifies its input, so a buffer must never be decoded twice. */
    static ByteBuffer accessUnit(Srv s, int i) {
        byte[] au = new byte[s.size[i]];
        System.arraycopy(s.data, s.off[i], au, 0, s.size[i]);
        return ByteBuffer.wrap(au);
    }

    /** BT.709 limited range to RGBA (as NativeImage ABGR ints), the conversion the in-game player does on the CPU. */
    static void toRgba(Frame f, int w, int h, int[] out) {
        byte[] y = f.getPlaneData(0), u = f.getPlaneData(1), v = f.getPlaneData(2);
        int ys = f.getPlaneWidth(0), cs = f.getPlaneWidth(1);
        for (int r = 0; r < h; r++) {
            int yo = r * ys, co = (r >> 1) * cs, o = r * w;
            for (int c = 0; c < w; c++) {
                int yy = 1192 * (((y[yo + c] + 128) & 0xFF) - 16) + 512;
                int cu = ((u[co + (c >> 1)] + 128) & 0xFF) - 128;
                int cv = ((v[co + (c >> 1)] + 128) & 0xFF) - 128;
                int rr = (yy + 1836 * cv) >> 10;
                int gg = (yy - 218 * cu - 546 * cv) >> 10;
                int bb = (yy + 2163 * cu) >> 10;
                rr = rr < 0 ? 0 : Math.min(rr, 255);
                gg = gg < 0 ? 0 : Math.min(gg, 255);
                bb = bb < 0 ? 0 : Math.min(bb, 255);
                out[o + c] = 0xFF000000 | (bb << 16) | (gg << 8) | rr;
            }
        }
    }

    /** Decodes every frame (fresh decoder per GOP); returns {decode ms/frame, convert ms/frame}. */
    static double[] timedDecode(Srv s) {
        byte[][] buf = planeBuffers(s.width, s.height);
        int[] rgba = new int[s.width * s.height];
        long dec = 0, conv = 0;
        H264Decoder d = null;
        for (int i = 0; i < s.frames; i++) {
            if (s.key[i] || d == null) d = newDecoder();
            ByteBuffer au = accessUnit(s, i);
            long t0 = System.nanoTime();
            Frame f = d.decodeFrame(au, buf);
            long t1 = System.nanoTime();
            if (f == null) throw new IllegalStateException("decoder returned no picture for frame " + i);
            toRgba(f, s.width, s.height, rgba);
            conv += System.nanoTime() - t1;
            dec += t1 - t0;
        }
        return new double[]{dec / 1e6 / s.frames, conv / 1e6 / s.frames};
    }

    static final class Compare {
        double minY = PSNR_IDENTICAL, sumY, minC = PSNR_IDENTICAL;
        int exact, inputModified;
        double decodeMs, convertMs;
        final List<Double> gopMinY = new ArrayList<>();
        final List<Integer> gopStart = new ArrayList<>();
    }

    /** Decodes with JCodec and compares every frame with ffmpeg's decode of the same Annex-B stream. */
    static Compare compare(Srv s) throws IOException, InterruptedException {
        int w = s.width, h = s.height, cw = w / 2, ch = h / 2;
        Path annexB = Files.createTempFile("srvverify", ".h264");
        Process p = null;
        try {
            try (OutputStream o = Files.newOutputStream(annexB)) {
                for (int i = 0; i < s.frames; i++) o.write(s.data, s.off[i], s.size[i]);
            }
            p = new ProcessBuilder(ffmpeg, "-nostdin", "-v", "error", "-f", "h264", "-i", annexB.toString(),
                    "-f", "rawvideo", "-pix_fmt", "yuv420p", "-")
                    .redirectError(ProcessBuilder.Redirect.INHERIT).start();
            p.getOutputStream().close();
            Compare c = new Compare();
            byte[][] buf = planeBuffers(w, h);
            byte[] ref = new byte[w * h + 2 * cw * ch];
            int[] rgba = new int[w * h];
            long dec = 0, conv = 0;
            try (InputStream in = new BufferedInputStream(p.getInputStream(), 1 << 20)) {
                H264Decoder d = null;
                double gopMin = PSNR_IDENTICAL;
                for (int i = 0; i < s.frames; i++) {
                    if (s.key[i] || d == null) {
                        if (i > 0) c.gopMinY.add(gopMin);
                        c.gopStart.add(i);
                        gopMin = PSNR_IDENTICAL;
                        d = newDecoder();
                    }
                    ByteBuffer au = accessUnit(s, i);
                    long t0 = System.nanoTime();
                    Frame f = d.decodeFrame(au, buf);
                    long t1 = System.nanoTime();
                    if (f == null) throw new IllegalStateException("decoder returned no picture for frame " + i);
                    toRgba(f, w, h, rgba);
                    conv += System.nanoTime() - t1;
                    dec += t1 - t0;
                    if (!java.util.Arrays.equals(au.array(), 0, s.size[i], s.data, s.off[i], s.off[i] + s.size[i])) {
                        c.inputModified++;
                    }
                    readFully(in, ref, "ffmpeg ended after " + i + " of " + s.frames + " frames");
                    double py = psnr(f.getPlaneData(0), f.getPlaneWidth(0), ref, 0, w, w, h);
                    double pu = psnr(f.getPlaneData(1), f.getPlaneWidth(1), ref, w * h, cw, cw, ch);
                    double pv = psnr(f.getPlaneData(2), f.getPlaneWidth(2), ref, w * h + cw * ch, cw, cw, ch);
                    if (py >= PSNR_IDENTICAL && pu >= PSNR_IDENTICAL && pv >= PSNR_IDENTICAL) c.exact++;
                    c.sumY += py;
                    c.minY = Math.min(c.minY, py);
                    c.minC = Math.min(c.minC, Math.min(pu, pv));
                    gopMin = Math.min(gopMin, py);
                }
                c.gopMinY.add(gopMin);
                if (in.read() >= 0) s.errors.add("ffmpeg decoded more frames than the index lists");
            }
            if (p.waitFor() != 0) s.errors.add("ffmpeg could not decode the Annex-B stream");
            c.decodeMs = dec / 1e6 / s.frames;
            c.convertMs = conv / 1e6 / s.frames;
            return c;
        } finally {
            if (p != null) p.destroy();
            Files.deleteIfExists(annexB);
        }
    }

    private static void readFully(InputStream in, byte[] b, String eofMessage) throws IOException {
        int n = 0;
        while (n < b.length) {
            int r = in.read(b, n, b.length - n);
            if (r < 0) throw new EOFException(eofMessage);
            n += r;
        }
    }

    /** PSNR of a JCodec plane (signed samples) against an unsigned reference plane. */
    private static double psnr(byte[] a, int strideA, byte[] ref, int offRef, int strideRef, int w, int h) {
        long se = 0;
        for (int r = 0; r < h; r++) {
            int pa = r * strideA, pr = offRef + r * strideRef;
            for (int c = 0; c < w; c++) {
                int dl = ((a[pa + c] + 128) & 0xFF) - (ref[pr + c] & 0xFF);
                se += (long) dl * dl;
            }
        }
        if (se == 0) return PSNR_IDENTICAL;
        double mse = se / (double) (w * h);
        return Math.min(PSNR_IDENTICAL - 0.01, 10.0 * Math.log10(255.0 * 255.0 / mse));
    }

    // ------------------------------------------------------------------ report

    private static String db(double v) {
        return v >= PSNR_IDENTICAL ? "inf" : String.format(Locale.ROOT, "%.2f", v);
    }

    private static String json(String s) {
        StringBuilder b = new StringBuilder("\"");
        for (char ch : s.toCharArray()) {
            if (ch == '"' || ch == '\\') b.append('\\').append(ch);
            else if (ch < 0x20) b.append(String.format(Locale.ROOT, "\\u%04x", (int) ch));
            else b.append(ch);
        }
        return b.append('"').toString();
    }

    static int workerThreads() {
        int n = 0;
        for (Thread t : Thread.getAllStackTraces().keySet()) {
            if (t.isAlive() && t.getName().matches("pool-\\d+-thread-\\d+")) n++;
        }
        return n;
    }

    static boolean verify(Path path) {
        Srv s;
        try {
            s = parse(path);
        } catch (IOException e) {
            System.out.println(path.getFileName() + ": " + e.getMessage());
            System.out.println("RESULT {\"file\":" + json(path.toString()) + ",\"ok\":false,\"errors\":[" + json(e.getMessage()) + "]}");
            return false;
        }
        int keyframes = 0;
        StringBuilder keyList = new StringBuilder();
        for (int i = 0; i < s.frames; i++) {
            if (!s.key[i]) continue;
            keyframes++;
            if (keyList.length() > 0) keyList.append(',');
            keyList.append(i);
        }
        System.out.printf(Locale.ROOT, "%s  %dx%d %d/%d fps  %d frames  %d keyframes [%s]  gop %d  %.1f KB  %s%n",
                path.getFileName(), s.width, s.height, s.fpsNum, s.fpsDen, s.frames, keyframes, keyList, s.gop,
                s.data.length / 1024.0, s.profile);
        for (String n : s.notes) System.out.println("  note: " + n);
        Compare c = null;
        double bestDecode = Double.NaN, bestConvert = Double.NaN;
        if (s.errors.isEmpty()) {
            try {
                c = compare(s);
                bestDecode = c.decodeMs;
                bestConvert = c.convertMs;
                for (int k = 1; k < passes; k++) {
                    double[] t = timedDecode(s);
                    bestDecode = Math.min(bestDecode, t[0]);
                    bestConvert = Math.min(bestConvert, t[1]);
                }
            } catch (Exception e) {
                s.errors.add("decode failed: " + e);
            }
        }
        if (c != null) {
            StringBuilder gops = new StringBuilder();
            for (int g = 0; g < c.gopMinY.size(); g++) {
                if (g > 0) gops.append(' ');
                gops.append(c.gopStart.get(g)).append(':').append(db(c.gopMinY.get(g)));
            }
            System.out.printf(Locale.ROOT, "  PSNR-Y vs ffmpeg: min %s dB, avg %s dB, chroma min %s dB, bit-exact %d/%d frames%n",
                    db(c.minY), db(c.sumY / s.frames), db(c.minC), c.exact, s.frames);
            System.out.println("  min PSNR-Y per GOP (start:dB): " + gops);
            if (c.inputModified > 0) {
                System.out.printf(Locale.ROOT, "  note: decodeFrame rewrote its input buffer for %d/%d access units (in-place NAL unescaping)%n",
                        c.inputModified, s.frames);
            }
            System.out.printf(Locale.ROOT, "  JCodec decode %.2f ms/frame (best of %d passes, first %.2f), YUV->RGBA %.2f ms/frame%n",
                    bestDecode, passes, c.decodeMs, bestConvert);
            if (c.minY < minPsnr) s.errors.add(String.format(Locale.ROOT, "luma PSNR %.2f dB below %.1f dB", c.minY, minPsnr));
            if (c.minC < minPsnr) s.errors.add(String.format(Locale.ROOT, "chroma PSNR %.2f dB below %.1f dB", c.minC, minPsnr));
        }
        boolean ok = s.errors.isEmpty();
        for (String e : s.errors) System.out.println("  ERROR " + e);
        System.out.println("  " + (ok ? "OK" : "FAILED"));
        StringBuilder r = new StringBuilder("RESULT {");
        r.append("\"file\":").append(json(path.toString()));
        r.append(",\"ok\":").append(ok);
        r.append(String.format(Locale.ROOT, ",\"width\":%d,\"height\":%d,\"frames\":%d,\"keyframes\":%d,\"bytes\":%d,\"refs\":%d",
                s.width, s.height, s.frames, keyframes, s.data.length, s.refs));
        if (c != null) {
            r.append(String.format(Locale.ROOT, ",\"minPsnrY\":%.2f,\"avgPsnrY\":%.2f,\"minPsnrC\":%.2f,\"exactFrames\":%d,\"inputModified\":%d",
                    c.minY, c.sumY / s.frames, c.minC, c.exact, c.inputModified));
            r.append(String.format(Locale.ROOT, ",\"decodeMs\":%.3f,\"firstPassDecodeMs\":%.3f,\"convertMs\":%.3f",
                    bestDecode, c.decodeMs, bestConvert));
            r.append(",\"gopMinPsnrY\":[");
            for (int g = 0; g < c.gopMinY.size(); g++) r.append(g > 0 ? "," : "").append(String.format(Locale.ROOT, "%.2f", c.gopMinY.get(g)));
            r.append(']');
        }
        r.append(",\"errors\":[");
        for (int k = 0; k < s.errors.size(); k++) r.append(k > 0 ? "," : "").append(json(s.errors.get(k)));
        r.append("]}");
        System.out.println(r);
        return ok;
    }

    public static void main(String[] args) {
        List<Path> files = new ArrayList<>();
        boolean warmup = false;
        try {
            for (int i = 0; i < args.length; i++) {
                switch (args[i]) {
                    case "--ffmpeg" -> ffmpeg = args[++i];
                    case "--min-psnr" -> minPsnr = Double.parseDouble(args[++i]);
                    case "--passes" -> passes = Math.max(1, Integer.parseInt(args[++i]));
                    case "--warmup" -> warmup = true;
                    default -> {
                        if (args[i].startsWith("--")) throw new IllegalArgumentException("unknown option " + args[i]);
                        files.add(Path.of(args[i]));
                    }
                }
            }
        } catch (RuntimeException e) {
            System.err.println("SrvVerify: " + e.getMessage());
            files.clear();
        }
        if (files.isEmpty()) {
            System.err.println("usage: SrvVerify [--ffmpeg PATH] [--min-psnr DB] [--passes N] [--warmup] file.srv...");
            System.exit(2);
        }
        System.out.printf(Locale.ROOT, "SrvVerify: JCodec %s, Java %s, %d cpus, min PSNR %.1f dB%n",
                H264Decoder.class.getName(), System.getProperty("java.version"), Runtime.getRuntime().availableProcessors(), minPsnr);
        if (warmup) {
            // JIT warm-up so the ms/frame figures are not dominated by interpretation of the first frames.
            try {
                Srv s = parse(files.get(0));
                if (s.errors.isEmpty()) timedDecode(s);
            } catch (Exception ignored) {
            }
        }
        boolean all = true;
        for (Path f : files) all &= verify(f);
        int threads = workerThreads();
        System.out.println("decoder worker threads alive: " + threads);
        if (threads > 0) all = false;
        System.exit(all ? 0 : 1);
    }
}
