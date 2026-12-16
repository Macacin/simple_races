package net.simpleraces.client.model;

import net.minecraft.client.model.HierarchicalModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.simpleraces.SimpleracesMod;
import net.simpleraces.entity.mechari.ClockworkMouseEntity;

public class ClockworkMouseModel extends HierarchicalModel<ClockworkMouseEntity> {
    public static final ModelLayerLocation LAYER_LOCATION = new ModelLayerLocation(
            ResourceLocation.fromNamespaceAndPath(SimpleracesMod.MODID, "clockwork_mouse"), "main");

    private final ModelPart root;
    private final ModelPart head;
    private final ModelPart leftWheel;
    private final ModelPart rightWheel;
    private final ModelPart tail;
    private final ModelPart springKey;

    public ClockworkMouseModel(ModelPart root) {
        this.root = root;
        this.head = root.getChild("head");
        this.leftWheel = root.getChild("left_wheel");
        this.rightWheel = root.getChild("right_wheel");
        this.tail = root.getChild("tail");
        this.springKey = root.getChild("spring_key");
    }

    public static LayerDefinition createBodyLayer() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition root = mesh.getRoot();

        root.addOrReplaceChild("body",
                CubeListBuilder.create()
                        .texOffs(0, 0).addBox(-3.0F, -3.0F, -3.5F, 6.0F, 3.0F, 7.0F)
                        .texOffs(30, 0).addBox(-1.0F, -4.0F, -1.0F, 2.0F, 1.0F, 2.0F),
                PartPose.offset(0.0F, 23.0F, 0.5F));

        PartDefinition head = root.addOrReplaceChild("head",
                CubeListBuilder.create()
                        .texOffs(0, 12).addBox(-2.0F, -2.5F, -3.0F, 4.0F, 3.0F, 4.0F)
                        .texOffs(58, 48).addBox(-1.55F, -1.35F, -3.12F, 1.0F, 1.0F, 0.25F)
                        .texOffs(60, 48).addBox(0.55F, -1.35F, -3.12F, 1.0F, 1.0F, 0.25F),
                PartPose.offset(0.0F, 22.3F, -3.4F));
        head.addOrReplaceChild("left_ear",
                CubeListBuilder.create().texOffs(20, 12).addBox(-0.5F, -2.0F, -0.4F, 1.0F, 2.0F, 1.0F),
                PartPose.offset(1.35F, -2.1F, -0.1F));
        head.addOrReplaceChild("right_ear",
                CubeListBuilder.create().texOffs(24, 12).addBox(-0.5F, -2.0F, -0.4F, 1.0F, 2.0F, 1.0F),
                PartPose.offset(-1.35F, -2.1F, -0.1F));

        root.addOrReplaceChild("left_wheel",
                CubeListBuilder.create().texOffs(34, 24).addBox(-0.25F, -1.5F, -1.5F, 1.0F, 3.0F, 3.0F),
                PartPose.offset(3.0F, 22.0F, 0.8F));
        root.addOrReplaceChild("right_wheel",
                CubeListBuilder.create().texOffs(34, 24).mirror().addBox(-0.75F, -1.5F, -1.5F, 1.0F, 3.0F, 3.0F),
                PartPose.offset(-3.0F, 22.0F, 0.8F));
        root.addOrReplaceChild("tail",
                CubeListBuilder.create().texOffs(16, 22).addBox(-0.5F, -0.5F, 0.0F, 1.0F, 1.0F, 6.0F),
                PartPose.offsetAndRotation(0.0F, 21.8F, 3.7F, -0.12F, 0.0F, 0.0F));
        root.addOrReplaceChild("spring_key",
                CubeListBuilder.create()
                        .texOffs(32, 48).addBox(-0.5F, -2.0F, -0.5F, 1.0F, 3.0F, 1.0F)
                        .texOffs(36, 48).addBox(-2.0F, -2.6F, -0.5F, 4.0F, 1.0F, 1.0F),
                PartPose.offset(0.0F, 19.0F, 0.7F));

        return LayerDefinition.create(mesh, 64, 64);
    }

    @Override
    public ModelPart root() {
        return root;
    }

    @Override
    public void setupAnim(ClockworkMouseEntity entity, float limbSwing, float limbSwingAmount,
                          float ageInTicks, float netHeadYaw, float headPitch) {
        root.getAllParts().forEach(ModelPart::resetPose);
        head.yRot = netHeadYaw * Mth.DEG_TO_RAD;
        head.xRot = headPitch * Mth.DEG_TO_RAD;
        float roll = limbSwing * 1.8F * Math.min(1.0F, limbSwingAmount + 0.15F);
        leftWheel.xRot = roll;
        rightWheel.xRot = roll;
        tail.yRot = Mth.sin(ageInTicks * 0.32F) * 0.28F;
        springKey.yRot = ageInTicks * (entity.isSpringNetworkMode() ? 1.8F : 0.3F);
        if (entity.isSpringNetworkMode()) {
            springKey.yScale = 1.25F;
        }
    }
}
