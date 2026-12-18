package com.xxttcrystal.cube_tale_dimensional_rescue.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.texture.OverlayTexture;

final class DragonCipherWheel {
    static final float DEPTH = 17.0F / 16;
    private static final int OUTER_PERIOD = 160;

    private DragonCipherWheel() {}

    static float degrees(long tick, float partialTick) {
        return (tick % OUTER_PERIOD + partialTick) * (360.0F / OUTER_PERIOD);
    }

    static void draw(PoseStack poses, VertexConsumer vertices, long tick, float partialTick) {
        float angle = degrees(tick, partialTick);
        for (int layer = 0; layer < 2; layer++) {
            poses.pushPose();
            poses.translate(0, 4.0F / 16, DEPTH + layer / 64.0F);
            poses.mulPose(Axis.ZP.rotationDegrees(layer == 0 ? -angle : 2 * angle));
            PoseStack.Pose pose = poses.last();
            for (int corner = 0; corner < 4; corner++) {
                float horizontal = corner == 1 || corner == 2 ? 1 : 0;
                float vertical = corner >= 2 ? 1 : 0;
                vertices.addVertex(pose, 2 * horizontal - 1, 2 * vertical - 1, 0)
                        .setColor(-1).setUv((layer + horizontal) * 0.5F, vertical)
                        .setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT)
                        .setNormal(pose, 0, 0, 1);
            }
            poses.popPose();
        }
    }
}
