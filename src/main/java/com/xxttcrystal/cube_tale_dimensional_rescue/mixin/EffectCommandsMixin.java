package com.xxttcrystal.cube_tale_dimensional_rescue.mixin;

import com.xxttcrystal.cube_tale_dimensional_rescue.character.Bingtang;
import java.util.Collection;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.Holder;
import net.minecraft.server.commands.EffectCommands;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(EffectCommands.class)
abstract class EffectCommandsMixin {
    @Inject(method = "clearEffects", at = @At("HEAD"))
    private static void rescue$clearAll(CommandSourceStack source, Collection<? extends Entity> targets,
                                        CallbackInfoReturnable<Integer> ci) {
        for (var target : targets) if (target instanceof ServerPlayer p) Bingtang.releaseExhaustion(p);
    }

    @Inject(method = "clearEffect", at = @At("HEAD"))
    private static void rescue$clearOne(CommandSourceStack source, Collection<? extends Entity> targets,
                                        Holder<MobEffect> effect, CallbackInfoReturnable<Integer> ci) {
        if (effect.is(Bingtang.EXHAUSTION.getKey()))
            for (var target : targets) if (target instanceof ServerPlayer p) Bingtang.releaseExhaustion(p);
    }
}
