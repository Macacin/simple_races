package net.simpleraces.client.renderer;

import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.resources.ResourceLocation;
import net.simpleraces.SimpleracesMod;
import net.simpleraces.client.model.SwiftOrnithopterModel;
import net.simpleraces.entity.mechari.SwiftOrnithopterEntity;

public class SwiftOrnithopterRenderer extends MobRenderer<SwiftOrnithopterEntity, SwiftOrnithopterModel> {
    private static final ResourceLocation TEXTURE = ResourceLocation.fromNamespaceAndPath(
            SimpleracesMod.MODID, "textures/entity/mechari/swift_ornithopter.png");

    public SwiftOrnithopterRenderer(EntityRendererProvider.Context context) {
        super(context, new SwiftOrnithopterModel(context.bakeLayer(SwiftOrnithopterModel.LAYER_LOCATION)), 0.22F);
    }

    @Override
    public ResourceLocation getTextureLocation(SwiftOrnithopterEntity entity) {
        return TEXTURE;
    }
}
