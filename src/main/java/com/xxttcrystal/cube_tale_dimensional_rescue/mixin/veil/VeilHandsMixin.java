package com.xxttcrystal.cube_tale_dimensional_rescue.mixin.veil;

import com.mojang.blaze3d.vertex.PoseStack;
import com.xxttcrystal.cube_tale_dimensional_rescue.white.WhitePassives;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.ItemInHandRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ItemInHandRenderer.class)
abstract class VeilHandsMixin {
    // Before either RenderHandEvent, including custom first-person bows and empty arms.
    @Inject(method="renderHandsWithItems",at=@At("HEAD"),cancellable=true)
    private void rescue$hideHands(float partial, PoseStack poses, MultiBufferSource.BufferSource buffers,
                                  LocalPlayer player, int light, CallbackInfo ci) {
        if (WhitePassives.hidden(player,player)) ci.cancel();
    }
}
