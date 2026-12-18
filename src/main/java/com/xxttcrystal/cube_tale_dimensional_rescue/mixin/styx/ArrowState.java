package com.xxttcrystal.cube_tale_dimensional_rescue.mixin.styx;
import net.minecraft.world.entity.projectile.AbstractArrow;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(value=AbstractArrow.class, remap=false)
public interface ArrowState {
    @Accessor("inGround") boolean styx$embedded();
}
