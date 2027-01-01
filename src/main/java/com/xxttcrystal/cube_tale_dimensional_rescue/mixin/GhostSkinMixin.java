package com.xxttcrystal.cube_tale_dimensional_rescue.mixin;

import com.xxttcrystal.cube_tale_dimensional_rescue.fun.Fun10156;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import com.llamalad7.mixinextras.sugar.Local;

@Mixin(LivingEntityRenderer.class)
abstract class GhostSkinMixin {
    // PlayerModel already uses entityTranslucent. Preserve vanilla invisibility and the hurt overlay.
    @ModifyArg(method="render(Lnet/minecraft/world/entity/LivingEntity;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V",
            at=@At(value="INVOKE", target="Lnet/minecraft/client/model/EntityModel;renderToBuffer(Lcom/mojang/blaze3d/vertex/PoseStack;Lcom/mojang/blaze3d/vertex/VertexConsumer;III)V"),index=4)
    private int rescue$apparition(int color,@Local(argsOnly=true) LivingEntity actor) {
        if (color!=-1 || !(actor instanceof Player p) || !Fun10156.ghost(p)) return color;
        int alpha=132+(int)(18*Math.sin(p.tickCount*.17));
        return alpha<<24 | 0x81cbc9;
    }
}
