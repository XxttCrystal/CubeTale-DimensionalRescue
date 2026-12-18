package com.xxttcrystal.cube_tale_dimensional_rescue.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.xxttcrystal.cube_tale_dimensional_rescue.DimensionalRescue;
import com.xxttcrystal.cube_tale_dimensional_rescue.spell.BlackDragonSpells;
import com.xxttcrystal.cube_tale_dimensional_rescue.spell.DragonScionFireball;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;

@EventBusSubscriber(modid = DimensionalRescue.MOD_ID, value = Dist.CLIENT)
public final class DragonScionFireballRenderer extends EntityRenderer<DragonScionFireball> {
    private static final ResourceLocation TEXTURE = ResourceLocation.withDefaultNamespace("textures/entity/enderdragon/dragon_fireball.png");

    private DragonScionFireballRenderer(EntityRendererProvider.Context context) { super(context); }

    @SubscribeEvent
    public static void register(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(BlackDragonSpells.DRAGON_SCION_FIREBALL.get(), DragonScionFireballRenderer::new);
    }

    @Override public ResourceLocation getTextureLocation(DragonScionFireball fireball) { return TEXTURE; }

    @Override public void render(DragonScionFireball fireball, float yaw, float partialTick, PoseStack poses,
                                 MultiBufferSource buffers, int light) {
        poses.pushPose();
        poses.translate(0, fireball.getBbHeight() / 2, 0);
        poses.mulPose(entityRenderDispatcher.cameraOrientation());
        VertexConsumer vertices = buffers.getBuffer(RenderType.entityCutoutNoCull(TEXTURE));
        quadVertex(vertices, poses.last(), 0, 1);
        quadVertex(vertices, poses.last(), 1, 1);
        quadVertex(vertices, poses.last(), 1, 0);
        quadVertex(vertices, poses.last(), 0, 0);
        poses.popPose();
        super.render(fireball, yaw, partialTick, poses, buffers, light);
    }

    private static void quadVertex(VertexConsumer vertices, PoseStack.Pose pose, float u, float v) {
        vertices.addVertex(pose, (u - 0.5f) * 1.25f, (0.5f - v) * 1.25f, 0)
                .setColor(-1).setUv(u, v).setOverlay(OverlayTexture.NO_OVERLAY)
                .setLight(LightTexture.FULL_BRIGHT).setNormal(pose, 0, 0, 1);
    }
}
