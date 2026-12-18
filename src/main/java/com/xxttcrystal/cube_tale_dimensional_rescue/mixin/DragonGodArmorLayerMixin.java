package com.xxttcrystal.cube_tale_dimensional_rescue.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.xxttcrystal.cube_tale_dimensional_rescue.client.DragonGodArmorModel;
import com.xxttcrystal.cube_tale_dimensional_rescue.client.DragonGodClient;
import net.minecraft.client.model.Model;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.layers.HumanoidArmorLayer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(HumanoidArmorLayer.class)
public abstract class DragonGodArmorLayerMixin {
    @Inject(method = "renderModel(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;ILnet/minecraft/client/model/Model;ILnet/minecraft/resources/ResourceLocation;)V",
            at = @At("HEAD"), cancellable = true)
    private void cubeTaleRescue$renderDragonGodGlow(PoseStack poseStack, MultiBufferSource bufferSource, int packedLight,
                                                    Model model, int dyeColor, ResourceLocation textureLocation,
                                                    CallbackInfo ci) {
        if (model instanceof DragonGodArmorModel armor) {
            VertexConsumer consumer = bufferSource.getBuffer(DragonGodClient.armorRenderType(textureLocation));
            model.renderToBuffer(poseStack, consumer, packedLight, OverlayTexture.NO_OVERLAY, dyeColor);
            armor.renderCipher(poseStack, bufferSource);
            ci.cancel();
        }
    }
}
