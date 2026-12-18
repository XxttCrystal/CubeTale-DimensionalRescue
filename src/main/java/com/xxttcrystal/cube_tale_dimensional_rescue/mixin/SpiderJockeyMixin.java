package com.xxttcrystal.cube_tale_dimensional_rescue.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.xxttcrystal.cube_tale_dimensional_rescue.monster.MonsterVariants;
import net.minecraft.util.RandomSource;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.entity.monster.Spider;
import net.minecraft.world.level.ServerLevelAccessor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(Spider.class)
abstract class SpiderJockeyMixin {
    @WrapOperation(method = "finalizeSpawn", at = @At(value = "INVOKE", target = "Lnet/minecraft/util/RandomSource;nextInt(I)I"))
    private int rescue$rollJockey(RandomSource random, int limit, Operation<Integer> original, ServerLevelAccessor level,
                                  DifficultyInstance difficulty, MobSpawnType type, SpawnGroupData group) {
        int vanilla = original.call(random, limit);
        Spider spider = (Spider) (Object) this;
        if (spider.getType() != EntityType.SPIDER || !MonsterVariants.eligible(level, type)) return vanilla;
        return spider.isVehicle() ? 1 : MonsterVariants.spiderJockeyRoll(vanilla, random, difficulty);
    }
}
