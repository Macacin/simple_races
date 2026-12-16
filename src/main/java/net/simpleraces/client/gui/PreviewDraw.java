package net.simpleraces.client.gui;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.resources.ResourceLocation;
import org.joml.Matrix4f;

/**
 * Sub-pixel GUI drawing for the video previews: textured quads with float UVs and alpha (Ken Burns, crossfades),
 * and smooth vertex-coloured meshes (spotlight, vignette, focus ring, spinner, leader lines). Render thread only.
 */
final class PreviewDraw {
    private static final int SEGMENTS = 64;
    private static final float[] COS = new float[SEGMENTS + 1];
    private static final float[] SIN = new float[SEGMENTS + 1];
    /** Spotlight falloff: tighter cinematic smoothstep falloff from bright core to dramatic outer shadow. */
    private static final float[] SOFT_RADII = {0.96F, 1.06F, 1.18F, 1.34F, 1.54F, 1.80F};
    private static final float[] SOFT_ALPHA = {0.0F, 0.14F, 0.42F, 0.72F, 0.92F, 1.0F};

    static {
        for (int i = 0; i <= SEGMENTS; i++) {
            double a = Math.PI * 2.0 * i / SEGMENTS;
            COS[i] = (float) Math.cos(a);
            SIN[i] = (float) Math.sin(a);
        }
    }

    private PreviewDraw() {
    }

    static void texturedQuad(GuiGraphics g, ResourceLocation texture, float x0, float y0, float x1, float y1,
                             float u0, float v0, float u1, float v1, float alpha) {
        if (alpha <= 0.002F) {
            return;
        }
        g.flush();
        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
        RenderSystem.setShaderTexture(0, texture);
        RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        Matrix4f m = g.pose().last().pose();
        BufferBuilder bb = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
        float a = Math.min(1.0F, alpha);
        bb.addVertex(m, x0, y0, 0.0F).setUv(u0, v0).setColor(1.0F, 1.0F, 1.0F, a);
        bb.addVertex(m, x0, y1, 0.0F).setUv(u0, v1).setColor(1.0F, 1.0F, 1.0F, a);
        bb.addVertex(m, x1, y1, 0.0F).setUv(u1, v1).setColor(1.0F, 1.0F, 1.0F, a);
        bb.addVertex(m, x1, y0, 0.0F).setUv(u1, v0).setColor(1.0F, 1.0F, 1.0F, a);
        BufferUploader.drawWithShader(bb.buildOrThrow());
        RenderSystem.disableBlend();
    }

    static void rect(GuiGraphics g, float x0, float y0, float x1, float y1, int argb) {
        if ((argb >>> 24) == 0) {
            return;
        }
        BufferBuilder bb = beginColor(g);
        Matrix4f m = g.pose().last().pose();
        bb.addVertex(m, x0, y0, 0.0F).setColor(argb);
        bb.addVertex(m, x0, y1, 0.0F).setColor(argb);
        bb.addVertex(m, x1, y1, 0.0F).setColor(argb);
        bb.addVertex(m, x1, y0, 0.0F).setColor(argb);
        endColor(bb);
    }

    /** Vertical gradient rectangle with float coordinates. */
    static void verticalGradient(GuiGraphics g, float x0, float y0, float x1, float y1, int topArgb, int bottomArgb) {
        BufferBuilder bb = beginColor(g);
        Matrix4f m = g.pose().last().pose();
        bb.addVertex(m, x0, y0, 0.0F).setColor(topArgb);
        bb.addVertex(m, x0, y1, 0.0F).setColor(bottomArgb);
        bb.addVertex(m, x1, y1, 0.0F).setColor(bottomArgb);
        bb.addVertex(m, x1, y0, 0.0F).setColor(topArgb);
        endColor(bb);
    }

    /**
     * Darkens the viewport outside a soft ellipse centred at (cx, cy). {@code strength} is the darkness (0..1) of the
     * outer area. Clipped to the viewport with a scissor.
     */
    static void spotlight(GuiGraphics g, int vx0, int vy0, int vx1, int vy1, float cx, float cy, float rx, float ry,
                          float strength, int rgb) {
        if (strength <= 0.003F) {
            return;
        }
        g.flush();
        g.enableScissor(vx0, vy0, vx1, vy1);
        BufferBuilder bb = beginColor(g);
        Matrix4f m = g.pose().last().pose();
        int r = (rgb >> 16) & 0xFF;
        int gr = (rgb >> 8) & 0xFF;
        int b = rgb & 0xFF;
        for (int ring = 0; ring < SOFT_RADII.length - 1; ring++) {
            float rInX = rx * SOFT_RADII[ring];
            float rInY = ry * SOFT_RADII[ring];
            float rOutX = rx * SOFT_RADII[ring + 1];
            float rOutY = ry * SOFT_RADII[ring + 1];
            int aIn = alphaByte(SOFT_ALPHA[ring] * strength);
            int aOut = alphaByte(SOFT_ALPHA[ring + 1] * strength);
            for (int s = 0; s < SEGMENTS; s++) {
                bb.addVertex(m, cx + COS[s] * rInX, cy + SIN[s] * rInY, 0.0F).setColor(r, gr, b, aIn);
                bb.addVertex(m, cx + COS[s] * rOutX, cy + SIN[s] * rOutY, 0.0F).setColor(r, gr, b, aOut);
                bb.addVertex(m, cx + COS[s + 1] * rOutX, cy + SIN[s + 1] * rOutY, 0.0F).setColor(r, gr, b, aOut);
                bb.addVertex(m, cx + COS[s + 1] * rInX, cy + SIN[s + 1] * rInY, 0.0F).setColor(r, gr, b, aIn);
            }
        }
        // Solid darkness from the soft edge out to well beyond the viewport (the scissor trims it).
        float far = 4.0F * Math.max(vx1 - vx0, vy1 - vy0) + Math.abs(cx - vx0) + Math.abs(cy - vy0);
        float lastX = rx * SOFT_RADII[SOFT_RADII.length - 1];
        float lastY = ry * SOFT_RADII[SOFT_RADII.length - 1];
        int aFull = alphaByte(strength);
        for (int s = 0; s < SEGMENTS; s++) {
            bb.addVertex(m, cx + COS[s] * lastX, cy + SIN[s] * lastY, 0.0F).setColor(r, gr, b, aFull);
            bb.addVertex(m, cx + COS[s] * far, cy + SIN[s] * far, 0.0F).setColor(r, gr, b, aFull);
            bb.addVertex(m, cx + COS[s + 1] * far, cy + SIN[s + 1] * far, 0.0F).setColor(r, gr, b, aFull);
            bb.addVertex(m, cx + COS[s + 1] * lastX, cy + SIN[s + 1] * lastY, 0.0F).setColor(r, gr, b, aFull);
        }
        endColor(bb);
        g.disableScissor();
    }

    /**
     * Soft luminous radial highlight inside the spotlight focus ellipse so the key subject pops out of
     * the darkened surroundings with a warm arcane glow. Uses additive blending for true light bloom.
     */
    static void innerHighlight(GuiGraphics g, int vx0, int vy0, int vx1, int vy1,
                               float cx, float cy, float rx, float ry, float strength, int rgb) {
        if (strength <= 0.003F || rx <= 1.0F || ry <= 1.0F) {
            return;
        }
        g.flush();
        g.enableScissor(vx0, vy0, vx1, vy1);
        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        RenderSystem.disableCull();
        RenderSystem.disableDepthTest();
        RenderSystem.enableBlend();
        RenderSystem.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE);

        Matrix4f m = g.pose().last().pose();
        BufferBuilder bb = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        int r = (rgb >> 16) & 0xFF;
        int gr = (rgb >> 8) & 0xFF;
        int b = rgb & 0xFF;

        // Soft glowing center lift fading smoothly to 0 at 1.12 * radius
        float[] radii = {0.0F, 0.55F, 0.92F, 1.12F};
        float[] alphas = {0.18F, 0.11F, 0.06F, 0.0F};
        for (int ring = 0; ring < radii.length - 1; ring++) {
            float rInX = rx * radii[ring];
            float rInY = ry * radii[ring];
            float rOutX = rx * radii[ring + 1];
            float rOutY = ry * radii[ring + 1];
            int aIn = alphaByte(alphas[ring] * strength);
            int aOut = alphaByte(alphas[ring + 1] * strength);
            for (int s = 0; s < SEGMENTS; s++) {
                bb.addVertex(m, cx + COS[s] * rInX, cy + SIN[s] * rInY, 0.0F).setColor(r, gr, b, aIn);
                bb.addVertex(m, cx + COS[s] * rOutX, cy + SIN[s] * rOutY, 0.0F).setColor(r, gr, b, aOut);
                bb.addVertex(m, cx + COS[s + 1] * rOutX, cy + SIN[s + 1] * rOutY, 0.0F).setColor(r, gr, b, aOut);
                bb.addVertex(m, cx + COS[s + 1] * rInX, cy + SIN[s + 1] * rInY, 0.0F).setColor(r, gr, b, aIn);
            }
        }
        BufferUploader.drawWithShader(bb.buildOrThrow());
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableBlend();
        RenderSystem.enableDepthTest();
        RenderSystem.enableCull();
        g.disableScissor();
    }

    /** Four ornate cardinal diamond pips placed along the focus ring perimeter (N/E/S/W) with dark outline. */
    static void reticleDiamonds(GuiGraphics g, float cx, float cy, float radius, float alpha, int rgb) {
        if (alpha <= 0.02F || radius <= 4.0F) return;
        int a = alphaByte(alpha);
        int shA = alphaByte(alpha * 0.85F);
        int core = (a << 24) | 0xFFF4D6;
        int rim = (a << 24) | (rgb & 0xFFFFFF);
        int dark = (shA << 24) | 0x0B0912;

        float[][] dirs = {{0, -1}, {1, 0}, {0, 1}, {-1, 0}};
        for (float[] d : dirs) {
            int dx = Math.round(cx + d[0] * radius);
            int dy = Math.round(cy + d[1] * radius);
            // Dark 5x5 diamond halo
            g.fill(dx - 2, dy - 1, dx + 3, dy + 2, dark);
            g.fill(dx - 1, dy - 2, dx + 2, dy + 3, dark);
            // Glowing gold/accent 3x3 diamond
            g.fill(dx - 1, dy, dx + 2, dy + 1, rim);
            g.fill(dx, dy - 1, dx + 1, dy + 2, rim);
            g.fill(dx, dy, dx + 1, dy + 1, core);
        }
    }

    /**
     * Thin ring with a soft outer glow; {@code sweep} (radians) places a brighter highlight that travels around it.
     */
    static void ring(GuiGraphics g, float cx, float cy, float radius, float thickness, int argb, float glow,
                     float sweep, float sweepStrength) {
        int baseA = (argb >>> 24) & 0xFF;
        if (baseA == 0 || radius <= 0.5F) {
            return;
        }
        int r = (argb >> 16) & 0xFF;
        int gr = (argb >> 8) & 0xFF;
        int b = argb & 0xFF;
        BufferBuilder bb = beginColor(g);
        Matrix4f m = g.pose().last().pose();
        float rIn = radius;
        float rOut = radius + thickness;
        float rGlow = rOut + glow;
        for (int s = 0; s < SEGMENTS; s++) {
            float a0 = segmentAlpha(s, sweep, sweepStrength);
            float a1 = segmentAlpha(s + 1, sweep, sweepStrength);
            int c0 = Math.min(255, Math.round(baseA * a0));
            int c1 = Math.min(255, Math.round(baseA * a1));
            bb.addVertex(m, cx + COS[s] * rIn, cy + SIN[s] * rIn, 0.0F).setColor(r, gr, b, c0);
            bb.addVertex(m, cx + COS[s] * rOut, cy + SIN[s] * rOut, 0.0F).setColor(r, gr, b, c0);
            bb.addVertex(m, cx + COS[s + 1] * rOut, cy + SIN[s + 1] * rOut, 0.0F).setColor(r, gr, b, c1);
            bb.addVertex(m, cx + COS[s + 1] * rIn, cy + SIN[s + 1] * rIn, 0.0F).setColor(r, gr, b, c1);
            if (glow > 0.0F) {
                int g0 = Math.round(c0 * 0.35F);
                int g1 = Math.round(c1 * 0.35F);
                bb.addVertex(m, cx + COS[s] * rOut, cy + SIN[s] * rOut, 0.0F).setColor(r, gr, b, g0);
                bb.addVertex(m, cx + COS[s] * rGlow, cy + SIN[s] * rGlow, 0.0F).setColor(r, gr, b, 0);
                bb.addVertex(m, cx + COS[s + 1] * rGlow, cy + SIN[s + 1] * rGlow, 0.0F).setColor(r, gr, b, 0);
                bb.addVertex(m, cx + COS[s + 1] * rOut, cy + SIN[s + 1] * rOut, 0.0F).setColor(r, gr, b, g1);
                // inner glow, half as wide
                bb.addVertex(m, cx + COS[s] * Math.max(0.0F, rIn - glow * 0.5F), cy + SIN[s] * Math.max(0.0F, rIn - glow * 0.5F), 0.0F).setColor(r, gr, b, 0);
                bb.addVertex(m, cx + COS[s] * rIn, cy + SIN[s] * rIn, 0.0F).setColor(r, gr, b, g0);
                bb.addVertex(m, cx + COS[s + 1] * rIn, cy + SIN[s + 1] * rIn, 0.0F).setColor(r, gr, b, g1);
                bb.addVertex(m, cx + COS[s + 1] * Math.max(0.0F, rIn - glow * 0.5F), cy + SIN[s + 1] * Math.max(0.0F, rIn - glow * 0.5F), 0.0F).setColor(r, gr, b, 0);
            }
        }
        endColor(bb);
    }

    private static float segmentAlpha(int s, float sweep, float strength) {
        if (strength <= 0.0F) {
            return 1.0F;
        }
        double angle = Math.PI * 2.0 * s / SEGMENTS;
        double d = Math.cos(angle - sweep);
        double highlight = d > 0.0 ? d * d * d * d : 0.0;
        return (float) ((1.0 - strength) + strength * (0.35 + 0.65 * highlight));
    }

    /** Loading spinner: a comet-like arc rotating with {@code phase} (radians). */
    static void spinner(GuiGraphics g, float cx, float cy, float radius, float thickness, int rgb, float alpha, float phase) {
        if (alpha <= 0.003F) {
            return;
        }
        int r = (rgb >> 16) & 0xFF;
        int gr = (rgb >> 8) & 0xFF;
        int b = rgb & 0xFF;
        BufferBuilder bb = beginColor(g);
        Matrix4f m = g.pose().last().pose();
        int arc = SEGMENTS * 3 / 4;
        for (int i = 0; i < arc; i++) {
            float t0 = i / (float) arc;
            float t1 = (i + 1) / (float) arc;
            double a0 = phase - Math.PI * 1.5 * (1.0 - t0);
            double a1 = phase - Math.PI * 1.5 * (1.0 - t1);
            int c0 = alphaByte(alpha * t0 * t0);
            int c1 = alphaByte(alpha * t1 * t1);
            float cos0 = (float) Math.cos(a0);
            float sin0 = (float) Math.sin(a0);
            float cos1 = (float) Math.cos(a1);
            float sin1 = (float) Math.sin(a1);
            bb.addVertex(m, cx + cos0 * radius, cy + sin0 * radius, 0.0F).setColor(r, gr, b, c0);
            bb.addVertex(m, cx + cos0 * (radius + thickness), cy + sin0 * (radius + thickness), 0.0F).setColor(r, gr, b, c0);
            bb.addVertex(m, cx + cos1 * (radius + thickness), cy + sin1 * (radius + thickness), 0.0F).setColor(r, gr, b, c1);
            bb.addVertex(m, cx + cos1 * radius, cy + sin1 * radius, 0.0F).setColor(r, gr, b, c1);
        }
        endColor(bb);
    }

    /** A straight line of the given width from (x0, y0) to (x1, y1), fading from {@code argb0} to {@code argb1}. */
    static void line(GuiGraphics g, float x0, float y0, float x1, float y1, float width, int argb0, int argb1) {
        float dx = x1 - x0;
        float dy = y1 - y0;
        float len = (float) Math.sqrt(dx * dx + dy * dy);
        if (len < 0.5F) {
            return;
        }
        float nx = -dy / len * width * 0.5F;
        float ny = dx / len * width * 0.5F;
        BufferBuilder bb = beginColor(g);
        Matrix4f m = g.pose().last().pose();
        bb.addVertex(m, x0 + nx, y0 + ny, 0.0F).setColor(argb0);
        bb.addVertex(m, x0 - nx, y0 - ny, 0.0F).setColor(argb0);
        bb.addVertex(m, x1 - nx, y1 - ny, 0.0F).setColor(argb1);
        bb.addVertex(m, x1 + nx, y1 + ny, 0.0F).setColor(argb1);
        endColor(bb);
    }

    private static BufferBuilder beginColor(GuiGraphics g) {
        g.flush();
        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        RenderSystem.disableCull();
        RenderSystem.disableDepthTest();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        return Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
    }

    private static void endColor(BufferBuilder bb) {
        BufferUploader.drawWithShader(bb.buildOrThrow());
        RenderSystem.disableBlend();
        RenderSystem.enableDepthTest();
        RenderSystem.enableCull();
    }

    static int alphaByte(float a) {
        return Math.max(0, Math.min(255, Math.round(a * 255.0F)));
    }

    static int withAlpha(int rgb, float alpha) {
        return (alphaByte(alpha) << 24) | (rgb & 0xFFFFFF);
    }
}
