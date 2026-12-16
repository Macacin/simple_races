package net.simpleraces.client.renderer;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import org.joml.Matrix4f;
import net.simpleraces.SimpleracesMod;
import net.simpleraces.entity.selenite.SeleniteStarEntity;

import java.util.UUID;

/**
 * Renders Selenite's floating golden 4-pointed star beacon (Selina aesthetic)
 * plus a subtle glowing 2-block empowerment ring on the ground for its owner.
 */
public final class SeleniteStarRenderer extends EntityRenderer<SeleniteStarEntity> {
    private static final ResourceLocation STAR_TEXTURE = ResourceLocation.fromNamespaceAndPath(
            SimpleracesMod.MODID, "textures/entities/selenite_star.png");
    private static final int FRAMES = 8;

    public SeleniteStarRenderer(EntityRendererProvider.Context context) {
        super(context);
    }

    @Override
    public void render(SeleniteStarEntity entity, float yaw, float partialTick, PoseStack pose,
                       MultiBufferSource buffers, int packedLight) {
        float time = (entity.tickCount + partialTick) / 20.0F;
        float bob = Mth.sin(time * 2.6F) * 0.10F;
        float pulse = 0.92F + 0.08F * Mth.sin(time * 4.2F);

        // Billboarded glowing golden star
        pose.pushPose();
        pose.translate(0.0D, 0.15D + bob, 0.0D);
        pose.mulPose(this.entityRenderDispatcher.cameraOrientation());
        pose.mulPose(Axis.ZP.rotationDegrees(Mth.sin(time * 1.4F) * 10.0F));
        float half = 0.34F * pulse;

        int frame = Math.floorMod(entity.tickCount / 3, FRAMES);
        float v0 = frame / (float) FRAMES;
        float v1 = (frame + 1) / (float) FRAMES;

        Matrix4f m = pose.last().pose();
        VertexConsumer vc = buffers.getBuffer(RenderType.entityTranslucentEmissive(STAR_TEXTURE));
        vc.addVertex(m, -half, -half, 0.0F).setColor(255, 240, 195, 245).setUv(0.0F, v1)
                .setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT).setNormal(0, 0, 1);
        vc.addVertex(m, half, -half, 0.0F).setColor(255, 240, 195, 245).setUv(1.0F, v1)
                .setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT).setNormal(0, 0, 1);
        vc.addVertex(m, half, half, 0.0F).setColor(255, 240, 195, 245).setUv(1.0F, v0)
                .setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT).setNormal(0, 0, 1);
        vc.addVertex(m, -half, half, 0.0F).setColor(255, 240, 195, 245).setUv(0.0F, v0)
                .setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT).setNormal(0, 0, 1);
        pose.popPose();

        // Subtle golden-indigo empowerment ring on the ground for the owning Selenite
        Player local = Minecraft.getInstance().player;
        UUID owner = entity.getOwnerUuid();
        if (local != null && owner != null && owner.equals(local.getUUID())) {
            float radius = entity.getEmpowerRadius();
            boolean inside = local.distanceToSqr(entity) <= (radius + 0.35F) * (radius + 0.35F);
            int rCol = inside ? 245 : 155;
            int gCol = inside ? 208 : 185;
            int bCol = inside ? 107 : 255;
            int alpha = inside ? 195 : 110;

            pose.pushPose();
            pose.translate(0.0D, -0.92D, 0.0D);
            Matrix4f rm = pose.last().pose();
            VertexConsumer line = buffers.getBuffer(RenderType.lines());
            int segs = 32;
            for (int i = 0; i < segs; i++) {
                float a0 = (float) (i * Math.PI * 2.0D / segs) + time * 0.35F;
                float a1 = (float) ((i + 1) * Math.PI * 2.0D / segs) + time * 0.35F;
                float x0 = Mth.cos(a0) * radius;
                float z0 = Mth.sin(a0) * radius;
                float x1 = Mth.cos(a1) * radius;
                float z1 = Mth.sin(a1) * radius;
                float nx = x1 - x0;
                float nz = z1 - z0;
                float len = Math.max(0.001F, Mth.sqrt(nx * nx + nz * nz));
                line.addVertex(rm, x0, 0.0F, z0).setColor(rCol, gCol, bCol, alpha).setNormal(nx / len, 0.0F, nz / len);
                line.addVertex(rm, x1, 0.0F, z1).setColor(rCol, gCol, bCol, alpha).setNormal(nx / len, 0.0F, nz / len);
            }
            pose.popPose();
        }
    }

    @Override
    public ResourceLocation getTextureLocation(SeleniteStarEntity entity) {
        return STAR_TEXTURE;
    }
}
