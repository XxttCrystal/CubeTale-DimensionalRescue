package com.xxttcrystal.cube_tale_dimensional_rescue.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.vertex.PoseStack;
import com.xxttcrystal.cube_tale_dimensional_rescue.client.GhostBody;
import com.xxttcrystal.cube_tale_dimensional_rescue.client.ReaperRenderer;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.Model;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.entity.layers.HumanoidArmorLayer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.core.Holder;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FastColor;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ArmorMaterial;
import net.minecraft.world.item.armortrim.ArmorTrim;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(HumanoidArmorLayer.class)
abstract class GhostArmorMixin {
    @Shadow @Final private TextureAtlas armorTrimAtlas;

    private static final String ARMOR_PIECE="renderArmorPiece(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/entity/EquipmentSlot;ILnet/minecraft/client/model/HumanoidModel;FFFFFF)V";

    // Skip all lower armor passes, including glint, trims and custom leggings with a waist overlay.
    @Inject(method=ARMOR_PIECE,at=@At("HEAD"),cancellable=true)
    private void rescue$noLegs(PoseStack pose,MultiBufferSource buffers,LivingEntity wearer,EquipmentSlot slot,
                                int light,HumanoidModel<?> model,float walk,float amount,float partial,float age,
                                float yaw,float pitch,CallbackInfo ci) {
        if ((slot==EquipmentSlot.LEGS || slot==EquipmentSlot.FEET) && wearer instanceof Player p
                && ReaperRenderer.apparitionTint(p)!=-1) ci.cancel();
    }

    // Use the actual animated model, dye and texture selected by NeoForge for this slot.
    // Vanilla's armor cutout shader discards partial alpha, so tinting alone is insufficient.
    @WrapOperation(method=ARMOR_PIECE,
            at=@At(value="INVOKE", target="Lnet/minecraft/client/renderer/entity/layers/HumanoidArmorLayer;renderModel(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;ILnet/minecraft/client/model/Model;ILnet/minecraft/resources/ResourceLocation;)V"))
    private void rescue$ghostArmor(HumanoidArmorLayer<?,?,?> layer, PoseStack pose, MultiBufferSource buffers,
            int light, Model model, int dye, ResourceLocation texture, Operation<Void> original,
            @Local(argsOnly=true) LivingEntity wearer) {
        int tint=wearer instanceof Player p ? ReaperRenderer.apparitionTint(p) : -1;
        if (tint==-1) {
            original.call(layer,pose,buffers,light,model,dye,texture);
            return;
        }
        model.renderToBuffer(pose,GhostBody.mask(model,buffers.getBuffer(RenderType.entityTranslucent(texture))),light,
                OverlayTexture.NO_OVERLAY,FastColor.ARGB32.multiply(dye,tint));
    }

    @WrapOperation(method=ARMOR_PIECE,
            at=@At(value="INVOKE", target="Lnet/minecraft/client/renderer/entity/layers/HumanoidArmorLayer;renderTrim(Lnet/minecraft/core/Holder;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;ILnet/minecraft/world/item/armortrim/ArmorTrim;Lnet/minecraft/client/model/Model;Z)V"))
    private void rescue$ghostTrim(HumanoidArmorLayer<?,?,?> layer, Holder<ArmorMaterial> material, PoseStack pose,
            MultiBufferSource buffers, int light, ArmorTrim trim, Model model, boolean inner, Operation<Void> original,
            @Local(argsOnly=true) LivingEntity wearer) {
        int tint=wearer instanceof Player p ? ReaperRenderer.apparitionTint(p) : -1;
        if (tint==-1) {
            original.call(layer,material,pose,buffers,light,trim,model,inner);
            return;
        }
        var sprite=armorTrimAtlas.getSprite(inner ? trim.innerTexture(material) : trim.outerTexture(material));
        var buffer=buffers.getBuffer(RenderType.entityTranslucent(Sheets.ARMOR_TRIMS_SHEET));
        model.renderToBuffer(pose,GhostBody.mask(model,sprite.wrap(buffer)),light,OverlayTexture.NO_OVERLAY,tint);
    }
}
