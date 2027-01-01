package com.xxttcrystal.cube_tale_dimensional_rescue.mixin;

import com.llamalad7.mixinextras.sugar.Local;
import com.xxttcrystal.cube_tale_dimensional_rescue.client.GhostHands;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.ItemInHandRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.layers.ItemInHandLayer;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Mixin(ItemInHandRenderer.class)
abstract class GhostHandsMixin {
    // A custom hand event (including Eclipse) can consume the draw before vanilla renders either arm.
    @ModifyArg(method="renderHandsWithItems",at=@At(value="INVOKE",
            target="Lnet/neoforged/neoforge/client/ClientHooks;renderSpecificFirstPersonHand(Lnet/minecraft/world/InteractionHand;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;IFFFFLnet/minecraft/world/item/ItemStack;)Z"),index=2,require=2)
    private MultiBufferSource rescue$customHands(MultiBufferSource buffers,@Local(argsOnly=true) LocalPlayer p) {
        return GhostHands.wrap(buffers,p);
    }

    @ModifyVariable(method="renderArmWithItem",at=@At("HEAD"),argsOnly=true)
    private MultiBufferSource rescue$vanillaHands(MultiBufferSource buffers,@Local(argsOnly=true) AbstractClientPlayer p) {
        return GhostHands.wrap(buffers,p);
    }

    @Mixin(ItemInHandLayer.class)
    static abstract class ThirdPerson {
        @ModifyVariable(method="render(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;ILnet/minecraft/world/entity/LivingEntity;FFFFFF)V",
                at=@At("HEAD"),argsOnly=true)
        private MultiBufferSource rescue$heldItems(MultiBufferSource buffers,@Local(argsOnly=true) LivingEntity actor) {
            return GhostHands.wrap(buffers,actor);
        }
    }
}
