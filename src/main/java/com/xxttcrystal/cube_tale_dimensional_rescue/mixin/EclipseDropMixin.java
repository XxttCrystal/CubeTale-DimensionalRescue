package com.xxttcrystal.cube_tale_dimensional_rescue.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import com.xxttcrystal.cube_tale_dimensional_rescue.client.EclipseRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.ItemEntityRenderer;
import net.minecraft.world.entity.item.ItemEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ItemEntityRenderer.class)
abstract class EclipseDropMixin extends EntityRenderer<ItemEntity> {
    protected EclipseDropMixin(EntityRendererProvider.Context ctx) { super(ctx); }

    @Inject(method = "render(Lnet/minecraft/world/entity/item/ItemEntity;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V",
            at = @At("HEAD"), cancellable = true)
    private void rescue$eclipseStand(ItemEntity item, float yaw, float partial, PoseStack pose,
                                     MultiBufferSource buffers, int light, CallbackInfo ci) {
        if (!EclipseRenderer.drop(item, pose, buffers, light)) return;
        // Keep the name tag, skip vanilla spinning and bobbing.
        super.render(item, yaw, partial, pose, buffers, light);
        ci.cancel();
    }
}
