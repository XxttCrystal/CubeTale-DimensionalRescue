package com.xxttcrystal.cube_tale_dimensional_rescue.client.ice;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.xxttcrystal.cube_tale_dimensional_rescue.DimensionalRescue;
import com.xxttcrystal.cube_tale_dimensional_rescue.ice.IceEntities;
import com.xxttcrystal.cube_tale_dimensional_rescue.ice.IceStatue;
import static com.xxttcrystal.cube_tale_dimensional_rescue.client.ice.IceMesh.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.DefaultPlayerSkin;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;

@EventBusSubscriber(modid = DimensionalRescue.MOD_ID, value = Dist.CLIENT)
public final class StatueRenderer extends EntityRenderer<IceStatue> {
    private final PlayerModel<IceStatue> wide, slim;

    @SubscribeEvent
    public static void register(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(IceEntities.GUARD.get(), GuardRenderer::new);
        event.registerEntityRenderer(IceEntities.STATUE.get(), StatueRenderer::new);
    }

    private StatueRenderer(EntityRendererProvider.Context context) {
        super(context);
        wide = new PlayerModel<>(context.bakeLayer(ModelLayers.PLAYER), false);
        slim = new PlayerModel<>(context.bakeLayer(ModelLayers.PLAYER_SLIM), true);
        wide.young = slim.young = false;
        shadowRadius = .62f;
    }

    private static PlayerSkin skin(IceStatue statue) {
        var id = statue.soul();
        if (id == null) return DefaultPlayerSkin.get(statue.getUUID());
        var connection = Minecraft.getInstance().getConnection();
        var info = connection == null ? null : connection.getPlayerInfo(id);
        return info == null ? DefaultPlayerSkin.get(id) : info.getSkin();
    }

    @Override public ResourceLocation getTextureLocation(IceStatue statue) {
        return skin(statue).texture();
    }

    @Override public void render(IceStatue statue, float yaw, float partial, PoseStack poses,
                                 MultiBufferSource buffer, int light) {
        poses.pushPose();
        poses.mulPose(Axis.YP.rotationDegrees(180 - yaw));
        poses.pushPose();
        var skin = skin(statue);
        var model = skin.model() == PlayerSkin.Model.SLIM ? slim : wide;
        poses.translate(0, 1.58, 0);
        poses.scale(-.9f, -.9f, .9f);
        model.head.xRot = .22f;
        model.hat.copyFrom(model.head);
        model.rightArm.xRot = model.leftArm.xRot = -.29f;
        model.rightArm.zRot = -.31f;
        model.leftArm.zRot = .31f;
        model.rightSleeve.copyFrom(model.rightArm);
        model.leftSleeve.copyFrom(model.leftArm);
        model.renderToBuffer(poses, buffer.getBuffer(RenderType.entityCutoutNoCull(skin.texture())),
                0xf000f0, OverlayTexture.NO_OVERLAY, 0xffc0eaff);
        poses.popPose();

        var ward = new IceAtlas(poses, buffer.getBuffer(RenderType.entityTranslucent(
                DimensionalRescue.id("textures/ice/ward.png"))), 32, 0xf000f0);
        ward.floor(1.08f,.025f,0xe6ffffff);
        var texture = DimensionalRescue.id("textures/ice/statue.png");
        var ice = new IceAtlas(poses, buffer.getBuffer(RenderType.entityTranslucent(texture)),64,0xf000f0);
        poses.pushPose();
        poses.scale(1/16f,1/16f,1/16f);
        ice.block(-10,0,-8,20,3,16,12,48,12,51,12,32);
        ice.block(-8,3,-6,16,32,12,0,0,32,0,44,0,16,0);
        poses.pushPose();
        poses.translate(0,36,0);
        poses.mulPose(Axis.ZP.rotationDegrees(45));
        ice.block(-4,-4,-3,8,8,6,12,54,6,32,12,54);
        poses.popPose();
        for (int side : new int[]{-1,1}) {
            // The longer ice spikes behind the player fan apart, leaving their face unobstructed.
            poses.pushPose();
            poses.translate(6 * side,2,4);
            poses.mulPose(Axis.ZP.rotationDegrees(-7.5f * side));
            poses.mulPose(Axis.XP.rotationDegrees(7f));
            ice.block(-3,0,-3,6,32,6,0,32,6,32,56,12);
            tip(poses,ice,32);
            poses.popPose();
            poses.pushPose();
            poses.translate(6 * side,2,-5);
            poses.mulPose(Axis.ZP.rotationDegrees(-12f * side));
            poses.mulPose(Axis.XP.rotationDegrees(-6f));
            ice.block(-3,0,-3,6,20,6,44,12,50,12,56,12);
            tip(poses,ice,20);
            poses.popPose();
        }
        poses.pushPose();
        poses.translate(0,36,-5);
        poses.mulPose(Axis.ZP.rotationDegrees(45));
        ice.block(-2.5f,-2.5f,-2.5f,5,5,5,56,18,56,18,56,18);
        poses.popPose();
        ice.face(-6,2,-6.5f,12,10,20,54,-1,0xffffffff);
        float fraction = statue.getHealth() / statue.getMaxHealth();
        if (fraction < .999f) {
            int crack = fraction > .5f ? 32 : 48;
            ice.face(-8,3,-6.03f,16,32,crack,32,-1,0xffffffff);
            ice.face(-8,3,6.03f,16,32,crack,32,1,0xffffffff);
        }
        poses.popPose();
        var glow = new IceMesh(buffer.getBuffer(MIST), poses.last().pose());
        glow.ring(new Vec3(0,.038,0),1.135,.066,60,0,
                Math.PI*2*Math.max(0,(statue.remaining()-partial)/600),GOLD);
        poses.popPose();
        super.render(statue, yaw, partial, poses, buffer, light);
    }

    private static void tip(PoseStack poses, IceAtlas ice, int height) {
        poses.pushPose();
        poses.mulPose(Axis.YP.rotationDegrees(45));
        ice.face(-4,height-1,0,8,9,56,23,-1,0xffdef7ff);
        poses.mulPose(Axis.YP.rotationDegrees(90));
        ice.face(-4,height-1,0,8,9,56,23,1,0xffb6dffe);
        poses.popPose();
    }
}
