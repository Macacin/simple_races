package net.simpleraces.client.renderer;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.simpleraces.client.FirstMechanismClientRendering;

/**
 * Uses a deliberately compact sprite in inventory UIs and a high-detail
 * sprite everywhere the item has enough screen space to benefit from it.
 */
public final class FirstMechanismItemRenderer extends BlockEntityWithoutLevelRenderer {
    public FirstMechanismItemRenderer() {
        super(
                Minecraft.getInstance().getBlockEntityRenderDispatcher(),
                Minecraft.getInstance().getEntityModels()
        );
    }

    @Override
    public void renderByItem(
            ItemStack stack,
            ItemDisplayContext displayContext,
            PoseStack poseStack,
            MultiBufferSource bufferSource,
            int packedLight,
            int packedOverlay
    ) {
        Minecraft minecraft = Minecraft.getInstance();
        ItemRenderer itemRenderer = minecraft.getItemRenderer();
        ModelResourceLocation modelLocation = FirstMechanismClientRendering.modelFor(stack, displayContext);
        BakedModel model = minecraft.getModelManager().getModel(modelLocation);

        // The outer ItemRenderer has already applied the context transform from
        // the builtin/entity root model. Rendering these side-loaded generated
        // quads directly avoids applying a second camera transform.
        for (BakedModel pass : model.getRenderPasses(stack, true)) {
            for (var renderType : pass.getRenderTypes(stack, true)) {
                VertexConsumer consumer = ItemRenderer.getFoilBufferDirect(
                        bufferSource,
                        renderType,
                        true,
                        stack.hasFoil()
                );
                itemRenderer.renderModelLists(pass, stack, packedLight, packedOverlay, poseStack, consumer);
            }
        }
    }
}
