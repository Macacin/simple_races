package net.simpleraces.client.renderer;

import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.resources.ResourceLocation;
import net.simpleraces.SimpleracesMod;
import net.simpleraces.client.model.ClockworkMouseModel;
import net.simpleraces.entity.mechari.ClockworkMouseEntity;

public class ClockworkMouseRenderer extends MobRenderer<ClockworkMouseEntity, ClockworkMouseModel> {
    private static final ResourceLocation TEXTURE = ResourceLocation.fromNamespaceAndPath(
            SimpleracesMod.MODID, "textures/entity/mechari/clockwork_mouse.png");

    public ClockworkMouseRenderer(EntityRendererProvider.Context context) {
        super(context, new ClockworkMouseModel(context.bakeLayer(ClockworkMouseModel.LAYER_LOCATION)), 0.18F);
    }

    @Override
    public ResourceLocation getTextureLocation(ClockworkMouseEntity entity) {
        return TEXTURE;
    }
}
