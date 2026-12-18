package com.xxttcrystal.cube_tale_dimensional_rescue.mixin;

import com.xxttcrystal.cube_tale_dimensional_rescue.worldgen.SkyLayout;
import com.xxttcrystal.cube_tale_dimensional_rescue.worldgen.SkyWorld;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.level.NaturalSpawner;
import net.minecraft.world.level.chunk.LevelChunk;

@Mixin(NaturalSpawner.class)
abstract class SkySpawningMixin {
    @WrapOperation(method="spawnForChunk",at=@At(value="INVOKE",target="Lnet/minecraft/world/level/NaturalSpawner;spawnCategoryForChunk(Lnet/minecraft/world/entity/MobCategory;Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/level/chunk/LevelChunk;Lnet/minecraft/world/level/NaturalSpawner$SpawnPredicate;Lnet/minecraft/world/level/NaturalSpawner$AfterSpawnCallback;)V"))
    private static void rescue$extraAttempts(MobCategory category, ServerLevel level, LevelChunk chunk,
            NaturalSpawner.SpawnPredicate predicate, NaturalSpawner.AfterSpawnCallback callback, Operation<Void> original,
            ServerLevel server, LevelChunk current, NaturalSpawner.SpawnState state, boolean friendly, boolean enemies, boolean persistent) {
        int attempts = 1;
        if (category==MobCategory.MONSTER && SkyWorld.active(level)) {
            if (!SkyLayout.outer(SkyLayout.phase(chunk.getPos().x,chunk.getPos().z))) return;
            attempts = SkyWorld.attempts(level.getDayTime());
        }
        for (int i=0;i<attempts;i++) {
            if (i>0 && !((SpawnCapAccess)state).rescue$allows(category,chunk.getPos())) break;
            original.call(category,level,chunk,predicate,callback);
        }
    }
}
