package com.xxttcrystal.cube_tale_dimensional_rescue.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.xxttcrystal.cube_tale_dimensional_rescue.DimensionalRescue;
import com.xxttcrystal.cube_tale_dimensional_rescue.item.RescueItems;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidArmorModel;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.Model;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.client.extensions.common.IClientItemExtensions;

/** End-dragon themed armor for the Black Dragon Boss. */
public final class DragonGodArmorModel extends HumanoidArmorModel<LivingEntity> {
    public static final ModelLayerLocation OUTER_LAYER =
            new ModelLayerLocation(DimensionalRescue.id("dragon_god_armor"), "outer");
    public static final ModelLayerLocation INNER_LAYER =
            new ModelLayerLocation(DimensionalRescue.id("dragon_god_armor"), "inner");
    public static final float PAULDRON_INFLATION_PIXELS = 0.1F;
    private static final float WING_LENGTH = 21.0F;
    private static final RenderType CIPHER = RenderType.entityTranslucentEmissive(
            DimensionalRescue.id("textures/models/armor/dragon_god_roar_cipher.png"));

    private static DragonGodArmorModel outerInstance;
    private static DragonGodArmorModel innerInstance;
    private static net.minecraft.client.model.geom.EntityModelSet cachedModelSet;

    private final boolean inner;
    private final ModelPart leftHorn;
    private final ModelPart rightHorn;
    private final ModelPart leftPauldron;
    private final ModelPart rightPauldron;
    private final ModelPart leftWingHinge;
    private final ModelPart rightWingHinge;
    private final ModelPart wingsRoot;
    private final ModelPart leftWingInner;
    private final ModelPart leftWingOuter;
    private final ModelPart rightWingInner;
    private final ModelPart rightWingOuter;

    public DragonGodArmorModel(ModelPart root, boolean inner) {
        super(root);
        this.inner = inner;
        if (inner) {
            this.leftHorn = null;
            this.rightHorn = null;
            this.leftPauldron = null;
            this.rightPauldron = null;
            this.leftWingHinge = null;
            this.rightWingHinge = null;
            this.wingsRoot = null;
            this.leftWingInner = null;
            this.leftWingOuter = null;
            this.rightWingInner = null;
            this.rightWingOuter = null;
        } else {
            this.leftHorn = this.head.getChild("left_dragon_horn");
            this.rightHorn = this.head.getChild("right_dragon_horn");
            this.leftPauldron = this.leftArm.getChild("left_small_pauldron");
            this.rightPauldron = this.rightArm.getChild("right_small_pauldron");
            this.leftWingHinge = this.body.getChild("left_wing_hinge");
            this.rightWingHinge = this.body.getChild("right_wing_hinge");
            this.wingsRoot = this.body.getChild("wings_root");
            this.leftWingInner = this.wingsRoot.getChild("left_wing_inner");
            this.leftWingOuter = this.leftWingInner.getChild("left_wing_outer");
            this.rightWingInner = this.wingsRoot.getChild("right_wing_inner");
            this.rightWingOuter = this.rightWingInner.getChild("right_wing_outer");
        }
    }

    public static LayerDefinition createLayer(boolean inner) {
        MeshDefinition mesh = HumanoidArmorModel.createBodyLayer(
                new CubeDeformation(inner ? 0.5F : 1.0F));
        PartDefinition root = mesh.getRoot();

        if (!inner) {
            PartDefinition head = root.getChild("head");
            head.addOrReplaceChild("left_dragon_horn",
                    CubeListBuilder.create().texOffs(0, 32)
                            .addBox(2.0F, -12.0F, -2.0F, 2.0F, 4.0F, 6.0F),
                    PartPose.ZERO);
            head.addOrReplaceChild("right_dragon_horn",
                    CubeListBuilder.create().texOffs(0, 32)
                            .addBox(-4.0F, -12.0F, -2.0F, 2.0F, 4.0F, 6.0F),
                    PartPose.ZERO);

            CubeDeformation pauldronInflation = new CubeDeformation(PAULDRON_INFLATION_PIXELS);
            root.getChild("left_arm").addOrReplaceChild("left_small_pauldron",
                    CubeListBuilder.create().texOffs(32, 64)
                            .addBox(-1.9F, -3.6F, -3.0F, 6.0F, 2.0F, 6.0F, pauldronInflation),
                    PartPose.offsetAndRotation(0.0F, 0.0F, 0.0F, 0.0F, 0.0F, radians(8.0F)));
            root.getChild("right_arm").addOrReplaceChild("right_small_pauldron",
                    CubeListBuilder.create().texOffs(32, 64)
                            .addBox(-4.1F, -3.6F, -3.0F, 6.0F, 2.0F, 6.0F, pauldronInflation),
                    PartPose.offsetAndRotation(0.0F, 0.0F, 0.0F, 0.0F, 0.0F, radians(-8.0F)));

            PartDefinition body = root.getChild("body");
            body.addOrReplaceChild("left_wing_hinge",
                    CubeListBuilder.create().texOffs(32, 52).addBox(2.0F, 0.0F, 2.5F, 2.0F, 2.0F, 3.0F),
                    PartPose.ZERO);
            body.addOrReplaceChild("right_wing_hinge",
                    CubeListBuilder.create().texOffs(32, 52).addBox(-4.0F, 0.0F, 2.5F, 2.0F, 2.0F, 3.0F),
                    PartPose.ZERO);
            PartDefinition wingsRoot = body.addOrReplaceChild("wings_root",
                    CubeListBuilder.create(), PartPose.offset(0.0F, 1.0F, 5.0F));
            PartDefinition leftInner = wingsRoot.addOrReplaceChild("left_wing_inner",
                    CubeListBuilder.create().texOffs(18, 32)
                            .addBox(0.0F, -1.0F, -1.0F, WING_LENGTH, 2.0F, 2.0F),
                    PartPose.offsetAndRotation(3.0F, 0.0F, 0.0F, 0.0F, radians(-18.0F), radians(-25.0F)));
            leftInner.addOrReplaceChild("left_wing_outer",
                    CubeListBuilder.create().texOffs(18, 37)
                            .addBox(0.0F, -0.5F, -0.5F, WING_LENGTH, 1.0F, 1.0F),
                    PartPose.offsetAndRotation(WING_LENGTH, 0.0F, 0.0F, 0.0F, radians(12.0F), radians(60.0F)));

            PartDefinition rightInner = wingsRoot.addOrReplaceChild("right_wing_inner",
                    CubeListBuilder.create().texOffs(18, 32)
                            .addBox(-WING_LENGTH, -1.0F, -1.0F, WING_LENGTH, 2.0F, 2.0F),
                    PartPose.offsetAndRotation(-3.0F, 0.0F, 0.0F, 0.0F, radians(18.0F), radians(25.0F)));
            rightInner.addOrReplaceChild("right_wing_outer",
                    CubeListBuilder.create().texOffs(18, 37)
                            .addBox(-WING_LENGTH, -0.5F, -0.5F, WING_LENGTH, 1.0F, 1.0F),
                    PartPose.offsetAndRotation(-WING_LENGTH, 0.0F, 0.0F, 0.0F, radians(-12.0F), radians(-60.0F)));
        }

        return LayerDefinition.create(mesh, 64, inner ? 32 : 96);
    }

    public void applyTransformAndAnimations(LivingEntity entity, EquipmentSlot slot, float limbSwing,
                                            float limbSwingAmount, float ageInTicks) {
        boolean roar = RescueItems.isRoarActive(entity);
        setAllVisible(false);

        if (!inner) {
            leftHorn.visible = false;
            rightHorn.visible = false;
            leftPauldron.visible = false;
            rightPauldron.visible = false;
            leftWingHinge.visible = false;
            rightWingHinge.visible = false;
            wingsRoot.visible = false;
        }

        switch (slot) {
            case HEAD -> {
                this.head.visible = true;
                if (!inner) {
                    leftHorn.visible = true;
                    rightHorn.visible = true;
                }
            }
            case CHEST -> {
                this.body.visible = true;
                this.rightArm.visible = true;
                this.leftArm.visible = true;
                if (!inner) {
                    leftPauldron.visible = true;
                    rightPauldron.visible = true;
                    leftWingHinge.visible = roar;
                    rightWingHinge.visible = roar;
                    wingsRoot.visible = roar;
                    if (roar) {
                        animateWings(entity, limbSwingAmount, ageInTicks);
                    }
                }
            }
            case LEGS -> {
                this.body.visible = true;
                this.rightLeg.visible = true;
                this.leftLeg.visible = true;
            }
            case FEET -> {
                this.rightLeg.visible = true;
                this.leftLeg.visible = true;
            }
            default -> {
            }
        }
    }

    private void animateWings(LivingEntity entity, float limbSwingAmount, float ageInTicks) {
        boolean airborne = !entity.onGround() || entity.isFallFlying();
        float speed = airborne ? 0.28F : radians(4.5F);
        float amplitude = airborne ? 0.36F : 0.14F + limbSwingAmount * 0.18F;
        float flap = net.minecraft.util.Mth.sin(ageInTicks * speed);
        float distalFlap = net.minecraft.util.Mth.sin(ageInTicks * speed - 0.65F);

        leftWingInner.yRot = radians(-18.0F) - flap * amplitude;
        leftWingInner.zRot = radians(-25.0F) + flap * amplitude * 0.45F;
        leftWingOuter.yRot = radians(12.0F) - distalFlap * amplitude * 0.85F;
        rightWingInner.yRot = radians(18.0F) + flap * amplitude;
        rightWingInner.zRot = radians(25.0F) - flap * amplitude * 0.45F;
        rightWingOuter.yRot = radians(-12.0F) + distalFlap * amplitude * 0.85F;
    }

    @Override
    public void renderToBuffer(PoseStack poseStack, VertexConsumer buffer, int packedLight,
                               int packedOverlay, int color) {
        super.renderToBuffer(poseStack, buffer, packedLight, packedOverlay, color);
        if (inner || !this.body.visible || !this.wingsRoot.visible) return;

        poseStack.pushPose();
        this.body.translateAndRotate(poseStack);
        this.wingsRoot.translateAndRotate(poseStack);
        renderWing(poseStack, buffer, packedLight, packedOverlay, color,
                this.leftWingInner, this.leftWingOuter, true);
        renderWing(poseStack, buffer, packedLight, packedOverlay, color,
                this.rightWingInner, this.rightWingOuter, false);
        poseStack.popPose();
    }

    private static void renderWing(PoseStack poseStack, VertexConsumer buffer, int packedLight,
                                   int packedOverlay, int color, ModelPart innerWing,
                                   ModelPart outerWing, boolean left) {
        poseStack.pushPose();
        innerWing.translateAndRotate(poseStack);
        renderMembrane(poseStack, buffer, packedLight, packedOverlay, color, left, 0, 64);
        poseStack.pushPose();
        outerWing.translateAndRotate(poseStack);
        renderMembrane(poseStack, buffer, packedLight, packedOverlay, color, left, 42, 73);
        poseStack.popPose();
        poseStack.popPose();
    }

    private static void renderMembrane(PoseStack poseStack, VertexConsumer buffer, int packedLight,
                                       int packedOverlay, int color, boolean left, int startU, int reverseV) {
        PoseStack.Pose pose = poseStack.last();
        for (int face = 0; face < 2; face++) {
            boolean front = face == 0;
            int startV = front ? 42 : reverseV;
            for (int vertex = 0; vertex < 4; vertex++) {
                int corner = left == front ? 3 - vertex : vertex;
                float horizontal = corner == 1 || corner == 2 ? WING_LENGTH : 0;
                float vertical = corner >= 2 ? WING_LENGTH : 0;
                buffer.addVertex(pose, (left ? horizontal : -horizontal) / 16, vertical / 16, 0)
                        .setColor(color).setUv((startU + horizontal) / 64, (startV + vertical) / 96)
                        .setOverlay(packedOverlay).setLight(packedLight).setNormal(pose, 0, 0, front ? -1 : 1);
            }
        }
    }

    public void renderCipher(PoseStack poses, MultiBufferSource buffers) {
        if (inner || !body.visible || !wingsRoot.visible) return;
        Minecraft client = Minecraft.getInstance();
        if (client.level == null) return;
        poses.pushPose();
        body.translateAndRotate(poses);
        DragonCipherWheel.draw(poses, buffers.getBuffer(CIPHER), client.level.getGameTime(),
                client.getTimer().getGameTimeDeltaPartialTick(false));
        poses.popPose();
    }

    private static float radians(float degrees) {
        return (float) Math.toRadians(degrees);
    }

    private static DragonGodArmorModel get(boolean inner) {
        var modelSet = Minecraft.getInstance().getEntityModels();
        if (modelSet != cachedModelSet || outerInstance == null || innerInstance == null) {
            cachedModelSet = modelSet;
            outerInstance = new DragonGodArmorModel(modelSet.bakeLayer(OUTER_LAYER), false);
            innerInstance = new DragonGodArmorModel(modelSet.bakeLayer(INNER_LAYER), true);
        }
        return inner ? innerInstance : outerInstance;
    }

    public static IClientItemExtensions clientExtensions() {
        return new IClientItemExtensions() {
            @Override
            public HumanoidModel<?> getHumanoidArmorModel(LivingEntity livingEntity, ItemStack itemStack,
                                                          EquipmentSlot equipmentSlot, HumanoidModel<?> original) {
                return get(equipmentSlot == EquipmentSlot.LEGS);
            }

            @Override
            public void setupModelAnimations(LivingEntity livingEntity, ItemStack itemStack,
                                             EquipmentSlot equipmentSlot, Model model,
                                             float limbSwing, float limbSwingAmount, float partialTick,
                                             float ageInTicks, float netHeadYaw, float headPitch) {
                if (model instanceof DragonGodArmorModel dragonModel) {
                    dragonModel.applyTransformAndAnimations(
                            livingEntity, equipmentSlot, limbSwing, limbSwingAmount, ageInTicks);
                }
            }
        };
    }
}
