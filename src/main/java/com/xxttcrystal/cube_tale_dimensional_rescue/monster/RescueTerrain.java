package com.xxttcrystal.cube_tale_dimensional_rescue.monster;

import net.minecraft.core.BlockPos;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

public final class RescueTerrain {
    private RescueTerrain() {}

    public static boolean safe(LivingEntity mob, Vec3 feet) {
        var level = mob.level();
        var box = mob.getBoundingBox().move(feet.subtract(mob.position()));
        var min = BlockPos.containing(box.minX + 1.0E-5, box.minY + 1.0E-5, box.minZ + 1.0E-5);
        var max = BlockPos.containing(box.maxX - 1.0E-5, box.maxY - 1.0E-5, box.maxZ - 1.0E-5);
        if (min.getY() <= level.getMinBuildHeight() || max.getY() >= level.getMaxBuildHeight()
                || !level.getWorldBorder().isWithinBounds(box) || !level.hasChunksAt(min.below(), max)) return false;
        var below = BlockPos.containing(feet).below();
        var floor = level.getBlockState(below);
        if (dangerous(floor) || !floor.isFaceSturdy(level, below, net.minecraft.core.Direction.UP)) return false;
        for (var block : BlockPos.betweenClosed(min, max)) {
            if (dangerous(level.getBlockState(block))) return false;
        }
        return level.noCollision(mob, box);
    }

    private static boolean dangerous(BlockState state) {
        return !state.getFluidState().isEmpty() || state.is(BlockTags.FIRE) || state.is(Blocks.MAGMA_BLOCK)
                || state.is(Blocks.CACTUS) || state.is(Blocks.POWDER_SNOW) || state.is(Blocks.SWEET_BERRY_BUSH)
                || state.is(Blocks.CAMPFIRE) || state.is(Blocks.SOUL_CAMPFIRE) || state.is(Blocks.WITHER_ROSE)
                || state.is(Blocks.POINTED_DRIPSTONE);
    }
}
