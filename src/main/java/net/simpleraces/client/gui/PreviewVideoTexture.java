package net.simpleraces.client.gui;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.platform.TextureUtil;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.simpleraces.SimpleracesMod;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;
import org.lwjgl.opengl.GL30;

import java.util.concurrent.atomic.AtomicInteger;

/**
 * A GPU texture that receives decoded video frames, registered in the {@link net.minecraft.client.renderer.texture.TextureManager}
 * under a unique {@code simpleraces:dynamic/preview_video/...} id so GUI code can bind it by {@link ResourceLocation}.
 *
 * <p>Frames are uploaded straight from the decoder's {@code int[]} RGBA buffer with {@code glTexSubImage2D} (no
 * intermediate {@code NativeImage}, no per-frame allocation). The texture keeps a short mip chain that is regenerated
 * after every upload, with trilinear filtering and clamped edges, so small previews downscale smoothly instead of
 * shimmering. Render thread only.
 */
public final class PreviewVideoTexture extends AbstractTexture {
    private static final AtomicInteger COUNTER = new AtomicInteger();
    private static final int MAX_MIP_LEVEL = 3;

    private final ResourceLocation location;
    private final int width;
    private final int height;
    private final int mipLevel;
    private boolean released;

    private PreviewVideoTexture(ResourceLocation location, int width, int height) {
        this.location = location;
        this.width = width;
        this.height = height;
        int levels = 0;
        while (levels < MAX_MIP_LEVEL && (width >> (levels + 1)) >= 16 && (height >> (levels + 1)) >= 16) {
            levels++;
        }
        this.mipLevel = levels;
    }

    /** Creates and registers a texture of the given size (render thread). */
    public static PreviewVideoTexture create(String name, int width, int height) {
        RenderSystem.assertOnRenderThreadOrInit();
        String safe = name.toLowerCase(java.util.Locale.ROOT).replaceAll("[^a-z0-9_]", "_");
        ResourceLocation id = ResourceLocation.fromNamespaceAndPath(SimpleracesMod.MODID,
                "dynamic/preview_video/" + safe + "_" + COUNTER.incrementAndGet());
        PreviewVideoTexture texture = new PreviewVideoTexture(id, width, height);
        texture.allocate();
        Minecraft.getInstance().getTextureManager().register(id, texture);
        return texture;
    }

    private void allocate() {
        TextureUtil.prepareImage(getId(), mipLevel, width, height);
        GlStateManager._texParameter(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER,
                mipLevel > 0 ? GL11.GL_LINEAR_MIPMAP_LINEAR : GL11.GL_LINEAR);
        GlStateManager._texParameter(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_LINEAR);
        GlStateManager._texParameter(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_S, GL12.GL_CLAMP_TO_EDGE);
        GlStateManager._texParameter(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_T, GL12.GL_CLAMP_TO_EDGE);
        this.blur = true;
        this.mipmap = mipLevel > 0;
    }

    public ResourceLocation location() {
        return location;
    }

    public int width() {
        return width;
    }

    public int height() {
        return height;
    }

    public boolean matches(int w, int h) {
        return !released && width == w && height == h;
    }

    /** Uploads one frame of {@code width * height} RGBA pixels (render thread). */
    public void upload(int[] rgba) {
        RenderSystem.assertOnRenderThread();
        if (released) {
            return;
        }
        GlStateManager._bindTexture(getId());
        GlStateManager._pixelStore(GL11.GL_UNPACK_ROW_LENGTH, 0);
        GlStateManager._pixelStore(GL11.GL_UNPACK_SKIP_PIXELS, 0);
        GlStateManager._pixelStore(GL11.GL_UNPACK_SKIP_ROWS, 0);
        GlStateManager._pixelStore(GL11.GL_UNPACK_ALIGNMENT, 4);
        GL11.glTexSubImage2D(GL11.GL_TEXTURE_2D, 0, 0, 0, width, height, GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, rgba);
        if (mipLevel > 0) {
            GL30.glGenerateMipmap(GL11.GL_TEXTURE_2D);
        }
    }

    @Override
    public void load(ResourceManager resourceManager) {
        // Contents are streamed in by the player; nothing to load from resources.
    }

    @Override
    public void close() {
        released = true;
        releaseId();
    }

    /** Unregisters from the texture manager and frees the GPU memory (render thread). */
    public void release() {
        if (!released) {
            released = true;
            Minecraft.getInstance().getTextureManager().release(location);
        }
    }
}
