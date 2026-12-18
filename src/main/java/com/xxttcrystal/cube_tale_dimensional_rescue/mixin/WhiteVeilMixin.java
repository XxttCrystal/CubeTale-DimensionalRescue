package com.xxttcrystal.cube_tale_dimensional_rescue.mixin;

import com.xxttcrystal.cube_tale_dimensional_rescue.white.WhitePassives;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Cull the entire world render, including the shadow, flame and outline drawn outside RenderPlayerEvent. */
@Mixin(EntityRenderDispatcher.class)
abstract class WhiteVeilMixin {
    @Inject(method = "shouldRender", at = @At("HEAD"), cancellable = true)
    private void rescue$veil(Entity entity, Frustum frustum, double x, double y, double z,
                             CallbackInfoReturnable<Boolean> result) {
        if (WhitePassives.hidden(Minecraft.getInstance().player, entity)) result.setReturnValue(false);
    }
    // Portraits, preview screens and passengers can bypass the level frustum test.
    @Inject(method = "render", at = @At("HEAD"), cancellable = true)
    private void rescue$skipDraw(Entity target, double x, double y, double z, float yaw, float partial,
                                 PoseStack poses, MultiBufferSource buffers, int light, CallbackInfo ci) {
        if (WhitePassives.hidden(Minecraft.getInstance().player, target)) ci.cancel();
    }
}
