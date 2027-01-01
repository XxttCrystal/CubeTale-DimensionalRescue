package com.xxttcrystal.cube_tale_dimensional_rescue.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.xxttcrystal.cube_tale_dimensional_rescue.client.GhostBody;
import net.minecraft.client.model.geom.ModelPart;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ModelPart.class)
abstract class GhostPartMixin {
    @Inject(method="render(Lcom/mojang/blaze3d/vertex/PoseStack;Lcom/mojang/blaze3d/vertex/VertexConsumer;III)V",
            at=@At("HEAD"),cancellable=true)
    private void rescue$fragments(PoseStack pose,VertexConsumer out,int light,int overlay,int color,CallbackInfo ci) {
        if (out instanceof GhostBody ghost && ghost.draw((ModelPart)(Object)this,pose,light,overlay,color)) ci.cancel();
    }
}
