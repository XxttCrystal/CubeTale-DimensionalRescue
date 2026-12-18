package com.xxttcrystal.cube_tale_dimensional_rescue.mixin;

import com.xxttcrystal.cube_tale_dimensional_rescue.client.PhaseSky;
import com.xxttcrystal.cube_tale_dimensional_rescue.worldgen.SkyLayout;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.block.ModelBlockRenderer;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ModelBlockRenderer.class)
abstract class PhasePlantMixin {
    // Bamboo and cactus have their green baked into the sprite, bypassing biome tints.
    @Inject(method="putQuadData",at=@At("HEAD"),cancellable=true)
    private void rescue$firePlants(BlockAndTintGetter level, BlockState state, BlockPos pos, VertexConsumer out,
            PoseStack.Pose pose, BakedQuad quad, float a, float b, float c, float d,
            int la, int lb, int lc, int ld, int overlay, CallbackInfo ci) {
        if (!(state.is(Blocks.BAMBOO) || state.is(Blocks.BAMBOO_SAPLING) || state.is(Blocks.CACTUS))) return;
        if (!PhaseSky.active() || SkyLayout.at(pos)!=SkyLayout.Phase.FIRE) return;
        out.putBulkData(pose,quad,new float[]{a,b,c,d},1f,.20f,.23f,1f,new int[]{la,lb,lc,ld},overlay,true);
        ci.cancel();
    }
}
