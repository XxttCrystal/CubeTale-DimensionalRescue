package com.xxttcrystal.cube_tale_dimensional_rescue.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.xxttcrystal.cube_tale_dimensional_rescue.client.GhostBody;
import com.xxttcrystal.cube_tale_dimensional_rescue.client.ReaperRenderer;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(LivingEntityRenderer.class)
abstract class GhostSkinMixin {
    // PlayerModel already uses entityTranslucent. Preserve vanilla invisibility and the hurt overlay.
    @WrapOperation(method="render(Lnet/minecraft/world/entity/LivingEntity;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V",
            at=@At(value="INVOKE", target="Lnet/minecraft/client/model/EntityModel;renderToBuffer(Lcom/mojang/blaze3d/vertex/PoseStack;Lcom/mojang/blaze3d/vertex/VertexConsumer;III)V"))
    private void rescue$apparition(EntityModel<?> model,PoseStack pose,VertexConsumer out,int light,int overlay,
                                     int color,Operation<Void> draw,@Local(argsOnly=true) LivingEntity actor) {
        if (actor instanceof Player p) {
            int tint=ReaperRenderer.apparitionTint(p);
            if (tint!=-1) {
                out=GhostBody.mask(model,out);
                if (color==-1) color=tint;
            }
        }
        draw.call(model,pose,out,light,overlay,color);
    }
}
