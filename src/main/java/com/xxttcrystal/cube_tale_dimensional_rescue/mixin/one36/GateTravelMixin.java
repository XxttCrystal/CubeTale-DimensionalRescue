package com.xxttcrystal.cube_tale_dimensional_rescue.mixin.one36;

import com.xxttcrystal.cube_tale_dimensional_rescue.one36.One36;
import com.xxttcrystal.cube_tale_magic_lib.api.spell.CastEndReason;
import com.xxttcrystal.cube_tale_magic_lib.api.spell.SpellCaster;
import com.xxttcrystal.cube_tale_magic_lib.spell.SpellEvents;
import com.xxttcrystal.cube_tale_magic_lib.spell.SpellPipeline;
import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.neoforged.neoforge.event.entity.EntityLeaveLevelEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = SpellEvents.class, remap = false)
abstract class GateTravelMixin {
    // Cross-world placement is the one character chain allowed to outlive a dimension change.
    @Inject(method = "leftLevel", at = @At("HEAD"), cancellable = true)
    private static void one36$leaving(EntityLeaveLevelEvent event, CallbackInfo ci) {
        if (!(event.getEntity() instanceof ServerPlayer p) || p.getRemovalReason() != Entity.RemovalReason.CHANGED_DIMENSION
                || !One36.owner(p)) return;
        SpellPipeline.cancelCharacterChain(p, One36.TOWER, CastEndReason.DIMENSION_CHANGE);
        if (SpellCaster.chainStatus(p).filter(s -> s.chain().value() == One36.GATES.get() && !s.casting()).isEmpty()) return;
        SpellCaster.activeCast(p).ifPresent(ctx -> SpellPipeline.end(ctx, CastEndReason.DIMENSION_CHANGE));
        ci.cancel();
    }

    @WrapWithCondition(method = "changedDimension", at = @At(value = "INVOKE",
            target = "Lcom/xxttcrystal/cube_tale_magic_lib/spell/SpellPipeline;cancelCharacterChain(Lnet/minecraft/world/entity/LivingEntity;Lcom/xxttcrystal/cube_tale_magic_lib/api/spell/CastEndReason;)V"))
    private static boolean one36$arriving(LivingEntity e, CastEndReason reason) {
        return SpellCaster.chainStatus(e).filter(s -> s.chain().value() == One36.GATES.get() && !s.casting()).isEmpty();
    }
}
