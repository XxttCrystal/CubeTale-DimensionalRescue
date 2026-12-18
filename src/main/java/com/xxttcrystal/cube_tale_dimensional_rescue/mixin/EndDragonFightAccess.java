package com.xxttcrystal.cube_tale_dimensional_rescue.mixin;

import net.minecraft.world.level.dimension.end.DragonRespawnAnimation;
import net.minecraft.world.level.dimension.end.EndDragonFight;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(EndDragonFight.class)
public interface EndDragonFightAccess {
    @Accessor("respawnStage") DragonRespawnAnimation rescue$respawnStage();
}
