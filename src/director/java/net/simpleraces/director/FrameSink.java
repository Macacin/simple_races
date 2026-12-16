package net.simpleraces.director;

import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;

import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.ImageWriteParam;
import javax.imageio.ImageWriter;
import javax.imageio.stream.ImageOutputStream;
import java.awt.image.BufferedImage;
import java.awt.image.DataBufferInt;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Grabs the final framebuffer (after shaders and GUI), centre-crops it to 16:9, supersamples it to the output
 * size with a separable Lanczos-3 filter and writes high quality JPEGs on worker threads.
 */
final class FrameSink implements AutoCloseable {
    private final Path dir;
    private final int outW;
    private final int outH;
    private final float quality;
    private final ExecutorService pool;
    private final Semaphore slots;
    final AtomicInteger written = new AtomicInteger();
    final AtomicReference<String> error = new AtomicReference<>();

    /** Calibration sink: does all the work (read-back, resample, JPEG) but writes nothing. */
    private final boolean discard;

    FrameSink(Path dir, int outW, float quality) throws java.io.IOException {
        this(dir, outW, quality, false);
    }

    FrameSink(Path dir, int outW, float quality, boolean discard) throws java.io.IOException {
        this.discard = discard;
        this.dir = dir;
        this.outW = outW;
        this.outH = Math.round(outW * 9 / 16.0F);
        this.quality = quality;
        Files.createDirectories(dir);
        int threads = Math.max(2, Math.min(5, Runtime.getRuntime().availableProcessors() / 2 - 1));
        this.pool = Executors.newFixedThreadPool(threads, r -> {
            Thread t = new Thread(r, "SR-Director-Encoder");
            t.setDaemon(true);
            t.setPriority(Thread.NORM_PRIORITY - 1);
            return t;
        });
        this.slots = new Semaphore(threads + 3);
    }

    int outWidth() {
        return outW;
    }

    int outHeight() {
        return outH;
    }

    /** Reads back the current main render target. Render thread only. */
    static int[] grab(int[] size) {
        NativeImage img = Screenshot.takeScreenshot(Minecraft.getInstance().getMainRenderTarget());
        try {
            size[0] = img.getWidth();
            size[1] = img.getHeight();
            return img.getPixelsRGBA();
        } finally {
            img.close();
        }
    }

    /** Captures the current frame and queues it as {@code <name>.jpg}. Render thread only. */
    void capture(String name) {
        int[] size = new int[2];
        int[] px = grab(size);
        submit(name, px, size[0], size[1]);
    }

    void submit(String name, int[] abgr, int w, int h) {
        slots.acquireUninterruptibly();
        pool.execute(() -> {
            try {
                write(name, abgr, w, h);
                written.incrementAndGet();
            } catch (Throwable t) {
                error.compareAndSet(null, name + ": " + t);
                DirectorIo.log("ERROR encoding " + name + ": " + t);
            } finally {
                slots.release();
            }
        });
    }

    private void write(String name, int[] abgr, int w, int h) throws Exception {
        // centre crop to 16:9
        int cw = w, ch = h;
        if (w * 9 > h * 16) cw = h * 16 / 9;
        else ch = w * 9 / 16;
        int cx = (w - cw) / 2, cy = (h - ch) / 2;
        BufferedImage img = new BufferedImage(outW, outH, BufferedImage.TYPE_INT_RGB);
        int[] dst = ((DataBufferInt) img.getRaster().getDataBuffer()).getData();
        if (cw == outW && ch == outH) {
            for (int y = 0; y < outH; y++) {
                int s = (cy + y) * w + cx, d = y * outW;
                for (int x = 0; x < outW; x++) {
                    int p = abgr[s + x];
                    dst[d + x] = ((p & 0xFF) << 16) | (p & 0xFF00) | ((p >> 16) & 0xFF);
                }
            }
        } else {
            resample(abgr, w, cx, cy, cw, ch, dst, outW, outH);
        }
        ImageWriter writer = ImageIO.getImageWritersByFormatName("jpeg").next();
        ImageWriteParam param = writer.getDefaultWriteParam();
        param.setCompressionMode(ImageWriteParam.MODE_EXPLICIT);
        param.setCompressionQuality(quality);
        if (discard) {
            try (ImageOutputStream out = ImageIO.createImageOutputStream(java.io.OutputStream.nullOutputStream())) {
                writer.setOutput(out);
                writer.write(null, new IIOImage(img, null, null), param);
            } finally {
                writer.dispose();
            }
            return;
        }
        Path tmp = dir.resolve(name + ".jpg.tmp");
        try (ImageOutputStream out = ImageIO.createImageOutputStream(tmp.toFile())) {
            writer.setOutput(out);
            writer.write(null, new IIOImage(img, null, null), param);
        } finally {
            writer.dispose();
        }
        Files.move(tmp, dir.resolve(name + ".jpg"), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
    }

    // ------------------------------------------------------------------ Lanczos-3

    private record Contrib(int start, float[] w) {}

    private static Contrib[] contributions(int srcLen, int dstLen) {
        double scale = (double) srcLen / dstLen;
        double fscale = Math.max(1.0, scale);
        double support = 3.0 * fscale;
        Contrib[] out = new Contrib[dstLen];
        for (int i = 0; i < dstLen; i++) {
            double center = (i + 0.5) * scale - 0.5;
            int left = (int) Math.floor(center - support) + 1;
            int right = (int) Math.floor(center + support);
            left = Math.max(0, left);
            right = Math.min(srcLen - 1, right);
            float[] w = new float[right - left + 1];
            double sum = 0;
            for (int j = left; j <= right; j++) {
                double v = lanczos3((j - center) / fscale);
                w[j - left] = (float) v;
                sum += v;
            }
            for (int k = 0; k < w.length; k++) w[k] /= (float) sum;
            out[i] = new Contrib(left, w);
        }
        return out;
    }

    private static double lanczos3(double x) {
        x = Math.abs(x);
        if (x < 1e-8) return 1.0;
        if (x >= 3.0) return 0.0;
        double px = Math.PI * x;
        return 3.0 * Math.sin(px) * Math.sin(px / 3.0) / (px * px);
    }

    private static void resample(int[] src, int srcW, int cx, int cy, int cw, int ch, int[] dst, int dw, int dh) {
        Contrib[] xs = contributions(cw, dw);
        Contrib[] ys = contributions(ch, dh);
        float[] tr = new float[dw * ch], tg = new float[dw * ch], tb = new float[dw * ch];
        for (int y = 0; y < ch; y++) {
            int row = (cy + y) * srcW + cx;
            int o = y * dw;
            for (int x = 0; x < dw; x++) {
                Contrib c = xs[x];
                float r = 0, g = 0, b = 0;
                int base = row + c.start;
                float[] w = c.w;
                for (int k = 0; k < w.length; k++) {
                    int p = src[base + k];
                    float wk = w[k];
                    r += (p & 0xFF) * wk;
                    g += ((p >> 8) & 0xFF) * wk;
                    b += ((p >> 16) & 0xFF) * wk;
                }
                tr[o + x] = r;
                tg[o + x] = g;
                tb[o + x] = b;
            }
        }
        for (int y = 0; y < dh; y++) {
            Contrib c = ys[y];
            float[] w = c.w;
            int o = y * dw;
            for (int x = 0; x < dw; x++) {
                float r = 0, g = 0, b = 0;
                int idx = c.start * dw + x;
                for (int k = 0; k < w.length; k++, idx += dw) {
                    float wk = w[k];
                    r += tr[idx] * wk;
                    g += tg[idx] * wk;
                    b += tb[idx] * wk;
                }
                int ri = Math.min(255, Math.max(0, Math.round(r)));
                int gi = Math.min(255, Math.max(0, Math.round(g)));
                int bi = Math.min(255, Math.max(0, Math.round(b)));
                dst[o + x] = (ri << 16) | (gi << 8) | bi;
            }
        }
    }

    /** Waits for every queued frame to be written. */
    @Override
    public void close() {
        pool.shutdown();
        try {
            if (!pool.awaitTermination(120, TimeUnit.SECONDS)) {
                error.compareAndSet(null, "encoder timeout");
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    boolean idle() {
        return slots.availablePermits() == ((java.util.concurrent.ThreadPoolExecutor) pool).getMaximumPoolSize() + 3;
    }
}
