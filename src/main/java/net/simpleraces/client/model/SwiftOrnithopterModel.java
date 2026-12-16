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
import net.simpleraces.entity.mechari.SwiftOrnithopterEntity;

public class SwiftOrnithopterModel extends HierarchicalModel<SwiftOrnithopterEntity> {
    public static final ModelLayerLocation LAYER_LOCATION = new ModelLayerLocation(
            ResourceLocation.fromNamespaceAndPath(SimpleracesMod.MODID, "swift_ornithopter"), "main");

    private final ModelPart root;
    private final ModelPart body;
    private final ModelPart head;
    private final ModelPart leftWing;
    private final ModelPart rightWing;
    private final ModelPart tail;
    private final ModelPart flywheel;

    public SwiftOrnithopterModel(ModelPart root) {
        this.root = root;
        this.body = root.getChild("body");
        this.head = root.getChild("head");
        this.leftWing = root.getChild("left_wing");
        this.rightWing = root.getChild("right_wing");
        this.tail = root.getChild("tail");
        this.flywheel = root.getChild("flywheel");
    }

    public static LayerDefinition createBodyLayer() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition root = mesh.getRoot();

        root.addOrReplaceChild("body",
                CubeListBuilder.create()
                        .texOffs(0, 0).addBox(-2.5F, -1.5F, -3.0F, 5.0F, 3.0F, 6.0F)
                        .texOffs(22, 0).addBox(-1.5F, -2.2F, -1.0F, 3.0F, 1.0F, 3.0F),
                PartPose.offset(0.0F, 20.0F, 0.0F));
        root.addOrReplaceChild("head",
                CubeListBuilder.create()
                        .texOffs(0, 12).addBox(-1.75F, -1.5F, -2.5F, 3.5F, 3.0F, 3.5F)
                        .texOffs(16, 12).addBox(-0.6F, -0.5F, -4.2F, 1.2F, 1.0F, 2.0F),
                PartPose.offset(0.0F, 19.7F, -3.0F));
        root.addOrReplaceChild("left_wing",
                CubeListBuilder.create().texOffs(32, 24).addBox(0.0F, -0.35F, -2.0F, 8.0F, 1.0F, 5.0F),
                PartPose.offsetAndRotation(2.2F, 19.5F, -0.3F, 0.0F, 0.0F, -0.25F));
        root.addOrReplaceChild("right_wing",
                CubeListBuilder.create().texOffs(32, 24).mirror().addBox(-8.0F, -0.35F, -2.0F, 8.0F, 1.0F, 5.0F),
                PartPose.offsetAndRotation(-2.2F, 19.5F, -0.3F, 0.0F, 0.0F, 0.25F));
        root.addOrReplaceChild("tail",
                CubeListBuilder.create()
                        .texOffs(32, 38).addBox(-3.0F, -0.4F, 0.0F, 6.0F, 1.0F, 5.0F)
                        .texOffs(48, 44).addBox(-0.4F, -2.0F, 1.0F, 1.0F, 3.0F, 3.0F),
                PartPose.offset(0.0F, 20.0F, 2.8F));
        root.addOrReplaceChild("flywheel",
                CubeListBuilder.create()
                        .texOffs(48, 0).addBox(-0.5F, -2.5F, -2.5F, 1.0F, 5.0F, 5.0F)
                        .texOffs(48, 10).addBox(-1.0F, -0.5F, -0.5F, 2.0F, 1.0F, 1.0F),
                PartPose.offset(0.0F, 20.0F, 0.2F));

        return LayerDefinition.create(mesh, 64, 64);
    }

    @Override
    public ModelPart root() {
        return root;
    }

    @Override
    public void setupAnim(SwiftOrnithopterEntity entity, float limbSwing, float limbSwingAmount,
                          float ageInTicks, float netHeadYaw, float headPitch) {
        root.getAllParts().forEach(ModelPart::resetPose);
        head.yRot = netHeadYaw * Mth.DEG_TO_RAD * 0.55F;
        head.xRot = headPitch * Mth.DEG_TO_RAD * 0.55F;
        flywheel.xRot = ageInTicks * 1.45F;
        tail.yRot = Mth.sin(ageInTicks * 0.22F) * 0.16F;

        if (entity.isDiveMode()) {
            body.xRot = -0.55F;
            head.xRot = 0.35F;
            leftWing.zRot = -0.12F;
            rightWing.zRot = 0.12F;
            tail.xRot = 0.28F;
        } else {
            float flap = Mth.sin(ageInTicks * 1.75F) * 0.62F;
            leftWing.zRot = -0.28F - flap;
            rightWing.zRot = 0.28F + flap;
        }
    }
}
