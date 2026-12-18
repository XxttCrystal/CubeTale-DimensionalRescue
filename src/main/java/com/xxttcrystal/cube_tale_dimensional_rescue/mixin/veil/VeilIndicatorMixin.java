package com.xxttcrystal.cube_tale_dimensional_rescue.mixin.veil;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.xxttcrystal.cube_tale_dimensional_rescue.white.WhitePassives;
import com.xxttcrystal.cube_tale_magic_lib.client.spell.SpellIndicatorRenderer;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(SpellIndicatorRenderer.class)
abstract class VeilIndicatorMixin {
    @ModifyExpressionValue(method="renderWorld", at=@At(value="INVOKE",
            target="Lnet/minecraft/client/multiplayer/ClientLevel;getEntity(I)Lnet/minecraft/world/entity/Entity;"))
    private static Entity rescue$caster(Entity caster) {
        return WhitePassives.hidden(Minecraft.getInstance().player,caster)?null:caster;
    }

    // Even a valid ally support spell must not reveal a hidden teammate through its ring or tether.
    @ModifyExpressionValue(method="targetPoint", at=@At(value="INVOKE",
            target="Lcom/xxttcrystal/cube_tale_magic_lib/api/spell/SpellTarget$EntityTarget;resolve(Lnet/minecraft/world/level/Level;)Lnet/minecraft/world/entity/Entity;"))
    private static Entity rescue$target(Entity target) {
        return WhitePassives.hidden(Minecraft.getInstance().player,target)?null:target;
    }
}
