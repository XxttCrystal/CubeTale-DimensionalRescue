package com.xxttcrystal.cube_tale_dimensional_rescue.mixin;

import com.xxttcrystal.cube_tale_dimensional_rescue.worldgen.SkyLayout;
import com.xxttcrystal.cube_tale_dimensional_rescue.worldgen.PhaseBlocks;
import com.xxttcrystal.cube_tale_dimensional_rescue.worldgen.SkyWorld;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Shadow;

@Mixin(WorldGenRegion.class)
abstract class SkyDecorationMixin {
    @Shadow public abstract net.minecraft.server.level.ServerLevel getLevel();

    // Restrict generation writes only. Players can still build in the gaps.
    @WrapMethod(method="setBlock")
    private boolean rescue$protectAir(BlockPos pos, BlockState state, int flags, int depth, Operation<Boolean> original) {
        if (SkyWorld.active(getLevel())) {
            SkyLayout.Phase phase = SkyLayout.at(pos);
            if (phase==SkyLayout.Phase.VOID) return false;
            if (phase==SkyLayout.Phase.HOME && pos.getY()>64 && pos.getX()*pos.getX()+pos.getZ()*pos.getZ()<18*18
                    && (state.is(net.minecraft.tags.BlockTags.LOGS) || state.is(net.minecraft.tags.BlockTags.LEAVES))) return false;
            if (phase==SkyLayout.Phase.FIRE) state = PhaseBlocks.FIRE.decorate(state);
            if (phase==SkyLayout.Phase.ICE) state = PhaseBlocks.ICE.decorate(state);
            if (state.is(net.neoforged.neoforge.common.Tags.Blocks.ORES) || state.is(Blocks.ANCIENT_DEBRIS)) return false;
        }
        return original.call(pos,state,flags,depth);
    }
}
