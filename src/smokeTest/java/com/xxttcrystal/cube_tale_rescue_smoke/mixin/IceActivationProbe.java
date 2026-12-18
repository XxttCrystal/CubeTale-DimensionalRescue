package com.xxttcrystal.cube_tale_rescue_smoke.mixin;

import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(GameRenderer.class)
public interface IceActivationProbe {
    @Accessor("itemActivationItem") ItemStack smoke$activationItem();
}
