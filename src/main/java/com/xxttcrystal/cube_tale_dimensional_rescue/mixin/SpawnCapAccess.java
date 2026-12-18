package com.xxttcrystal.cube_tale_dimensional_rescue.mixin;

import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.NaturalSpawner;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(NaturalSpawner.SpawnState.class)
public interface SpawnCapAccess {
    @Invoker("canSpawnForCategory") boolean rescue$allows(MobCategory category, ChunkPos pos);
}
