package com.xxttcrystal.cube_tale_dimensional_rescue.worldgen;

import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.feature.SpikeFeature;
import net.minecraft.server.level.WorldGenRegion;

import static com.xxttcrystal.cube_tale_dimensional_rescue.worldgen.SkyLayout.*;

final class SkyTerrain {
    static final int FLOOR = -64;
    static final int GRASS = 64;
    static final Column EMPTY = new Column(FLOOR,FLOOR-1,FLOOR-1,0,Blocks.AIR,Blocks.AIR,Blocks.AIR,Blocks.AIR);
    record Column(int bottom, int top, int water, int soil, Block surface, Block sub, Block rock, Block fluid) {
        boolean frozen() { return water>top && surface==PhaseBlocks.ICE.sand.get(); }
        BlockState block(int y) {
            if (y < bottom || y > water) return Blocks.AIR.defaultBlockState();
            if (y > top) return (y==water && frozen() ? Blocks.ICE : fluid).defaultBlockState();
            if (y == top) return surface.defaultBlockState();
            return (y >= top-soil ? sub : rock).defaultBlockState();
        }
    }

    static Column column(SkyLayout map, int x, int z, Plan plan) {
        return column(map,x,z,plan,true);
    }

    private static Column column(SkyLayout map, int x, int z, Plan plan, boolean pools) {
        if (plan.phase() == Phase.VOID) return EMPTY;
        boolean home = plan.phase() == Phase.HOME;
        double r = Math.hypot(x,z);
        double fine = map.detail.getValue(x,0,z), edge = map.coast.getValue(x,0,z);
        double relief = map.peaks.getValue(x,0,z);
        double thickness, h, density;
        double town = plan.village() == null ? Double.POSITIVE_INFINITY : villageRadius(plan.village(),x,z);
        String b = map.biome(x & ~3,z & ~3,plan);
        if (home) {
            double reach = Math.min(119,110 + edge*14 + fine*5);
            density = Math.min(1,(reach-r)/26);
            if (density <= 0) return EMPTY;
            h = GRASS + Mth.clamp((r-23)/42,0,1)*(relief*9+edge*4+fine*2);
            thickness = (9 + 42*Math.pow(Math.max(0,1-r/119),.85) + 26*Math.max(0,1-r/28)
                    + 18*Math.max(0,1-Math.abs(edge)*4)*Math.max(0,1-Math.abs(fine)*3)) * Math.sqrt(density);
        } else {
            double lane = (r-FIRST*16) % (2*BAND*16);
            double diagonal = Math.abs(Math.abs((double)x)-Math.abs((double)z))/Math.sqrt(2)-BAND*8;
            double border = Math.min(diagonal,Math.min(lane,BAND*16-lane));
            double mass = map.mass.getValue(x,0,z);
            density = .54*mass + .32*edge + .14*fine - .075 - Math.max(0,24-border)/42;
            // One reliable landing at the midpoint of each cardinal entrance.
            double landing = Math.hypot(Math.abs(r)-(FIRST*16+55), Math.min(Math.abs(x),Math.abs(z)));
            density = Math.max(density,.55-landing/75);
            // Keep the entire accepted jigsaw footprint solid. Blend its outskirts back into the islands.
            if (town < 128) density = Math.max(density,Math.min(.58,(117+8*edge+3*fine-town)/34.0));
            if (town <= 103) density = Math.max(density,.20);
            if (density <= 0) return EMPTY;
            double fullness = Math.min(1,density*2.3);
            h = switch (plan.phase()) {
                case ICE -> 115 + 38*relief + 36*Math.max(0,mass);
                case FIRE -> 94 + 25*relief;
                case STRANGE -> 105 + 49*relief;
                default -> 103 + 17*relief;
            };
            h += 6*edge+2*fine-9*(1-fullness);
            thickness = 3+Math.sqrt(fullness)*(22+23*fullness+13*map.strata.getValue(x,17,z))
                    + 16*fullness*Math.max(0,1-4*Math.abs(fine));
            if (town < 128) {
                double blend = Mth.clamp((town-75+edge*6)/53.0,0,1);
                h = Mth.lerp(blend*blend*(3-2*blend),98+2*relief+edge,h);
            }
        }
        int top = Mth.floor(h);
        int bottom = Math.max(FLOOR+1,Mth.floor(h - Math.max(3,thickness)));
        bottom += Mth.floor(map.strata.getValue(x,bottom,z)*Math.min(8,(top-bottom)*.28));
        int dirt = 3+Mth.floor(edge*1.8+1);
        Block rock = edge>.45 ? Blocks.ANDESITE : edge<-.46 ? Blocks.TUFF : Blocks.STONE;
        Block surface = Blocks.GRASS_BLOCK, sub = Blocks.DIRT, fluid = Blocks.WATER;
        boolean ocean = b.contains("ocean") || b.endsWith("river");
        boolean nether = NETHER.contains(b);
        if (nether) {
            rock = sub = Blocks.NETHERRACK;
            surface = switch (b) {
                case "crimson_forest" -> Blocks.CRIMSON_NYLIUM;
                case "warped_forest" -> Blocks.WARPED_NYLIUM;
                case "soul_sand_valley" -> fine > 0 ? Blocks.SOUL_SAND : Blocks.SOUL_SOIL;
                case "basalt_deltas" -> fine > 0 ? Blocks.BLACKSTONE : Blocks.BASALT;
                default -> Blocks.NETHERRACK;
            };
            if (b.equals("basalt_deltas")) sub = rock = Blocks.BASALT;
            if (b.equals("soul_sand_valley")) sub = Blocks.SOUL_SAND;
            fluid = Blocks.LAVA;
        } else if (b.contains("end_") || b.equals("the_end") || b.equals("small_end_islands")) {
            surface = sub = rock = Blocks.END_STONE;
        } else if (b.contains("badlands") || b.equals("desert")) {
            surface = Blocks.RED_SAND;
            sub = rock = Blocks.RED_SANDSTONE;
        } else if (b.equals("deep_dark")) {
            surface = Blocks.SCULK;
            sub = rock = Blocks.DEEPSLATE;
        } else if (b.equals("mushroom_fields")) surface = Blocks.MYCELIUM;
        else if (b.equals("mangrove_swamp")) surface = Blocks.MUD;
        else if (b.equals("dripstone_caves")) surface = sub = Blocks.DRIPSTONE_BLOCK;
        else if (b.equals("lush_caves")) surface = Blocks.MOSS_BLOCK;
        else if (b.equals("ice_spikes") || b.contains("frozen_peak") || b.equals("snowy_slopes")) surface = Blocks.SNOW_BLOCK;
        else if (b.startsWith("stony") || b.equals("jagged_peaks")) surface = sub = Blocks.STONE;
        else if (b.contains("beach") || ocean) { surface = Blocks.SAND; sub = rock = Blocks.SANDSTONE; }

        boolean hot = plan.phase()==Phase.FIRE;
        if (hot || plan.phase()==Phase.ICE) {
            var palette = hot ? PhaseBlocks.FIRE : PhaseBlocks.ICE;
            if (hot) fluid = Blocks.LAVA;
            if (surface==Blocks.SAND || surface==Blocks.RED_SAND) {
                surface = palette.sand.get();
                sub = rock = palette.sandstone.get();
            } else {
                double vein = map.strata.getValue(x,top,z);
                if (hot) rock = vein>.47 ? Blocks.MAGMA_BLOCK : vein<-.27 ? palette.stone.get() : Blocks.NETHERRACK;
                else rock = vein>.26 ? palette.stone.get() : Blocks.BLUE_ICE;
                if (surface==Blocks.GRASS_BLOCK) surface = palette.turf.get();
                if (surface==Blocks.STONE) surface = hot && vein>.24 ? Blocks.MAGMA_BLOCK : palette.stone.get();
                if (sub==Blocks.DIRT) sub = palette.dirt.get();
                if (sub==Blocks.STONE) sub = rock;
            }
        }

        if (ocean && town>110) {
            top = (plan.phase()==Phase.ICE ? 116 : 104) + Math.max(0,Mth.floor(3*edge+fine+1));
            bottom = Math.min(bottom,top-8);
        }
        // Closed pools carved into the surface. Each neighbour is checked against the same fixed waterline.
        int water = top;
        if (pools && town > 110 && (ocean || hot || home)) {
            int line = home ? 64 : hot ? 94 : plan.phase()==Phase.ICE ? 116 : 104;
            double depression = home ? 1-Math.hypot(x-61,z-24)/12 : ocean ? .5-edge : edge-.38;
            if (density > (ocean ? .14 : .25) && depression>0 && top >= line && top <= line+5 && bottom<line-8
                    && rim(map,x+1,z,line) && rim(map,x-1,z,line) && rim(map,x,z+1,line) && rim(map,x,z-1,line)) {
                int depth = 1+Mth.floor(Math.min(1,depression)*(home?2:5));
                top = line-depth;
                water = line;
                if (home) surface = Blocks.DIRT;
            }
        }
        return new Column(Math.min(bottom,top-2),top,water,dirt,surface,sub,rock,fluid);
    }

    private static boolean rim(SkyLayout map, int x, int z, int line) {
        return column(map,x,z,map.plan(x>>4,z>>4),false).top()>=line;
    }

    static void set(ChunkAccess chunk, BlockPos.MutableBlockPos pos, BlockState block) {
        chunk.setBlockState(pos,block,false);
        int x = pos.getX() & 15, z = pos.getZ() & 15;
        chunk.getOrCreateHeightmapUnprimed(Heightmap.Types.OCEAN_FLOOR_WG).update(x,pos.getY(),z,block);
        chunk.getOrCreateHeightmapUnprimed(Heightmap.Types.WORLD_SURFACE_WG).update(x,pos.getY(),z,block);
    }

    static void pillars(WorldGenRegion region, ChunkAccess chunk, SkyLayout map) {
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        int minX = chunk.getPos().getMinBlockX(), minZ = chunk.getPos().getMinBlockZ();
        for (var spike : SpikeFeature.getSpikesForLevel(region)) {
            int cx = spike.getCenterX(), cz = spike.getCenterZ(), radius = spike.getRadius();
            int limit = radius*radius+1;
            for (int x=Math.max(minX,cx-radius);x<=Math.min(minX+15,cx+radius);x++)
                for (int z=Math.max(minZ,cz-radius);z<=Math.min(minZ+15,cz+radius);z++) {
                    int dx = Math.abs(x-cx), dz = Math.abs(z-cz);
                    if (dx*dx+dz*dz>limit) continue;
                    boolean skin = dx*dx+dz*dz+2*Math.max(dx,dz)+1>limit;
                    for (int y=0;y<spike.getHeight();y++) {
                        double noise = map.wear.getValue(x,y,z);
                        Block block = skin && noise>.73 ? Blocks.AIR
                                : noise<-.58 ? Blocks.MOSSY_STONE_BRICKS : noise<-.31 ? Blocks.MOSSY_COBBLESTONE
                                : noise>.43 ? Blocks.CRACKED_STONE_BRICKS : noise>.23 ? Blocks.STONE_BRICKS : Blocks.COBBLESTONE;
                        set(chunk,pos.set(x,y,z),block.defaultBlockState());
                    }
                    if (dx+dz==0) set(chunk,pos.set(cx,spike.getHeight(),cz),Blocks.BEDROCK.defaultBlockState());
                }
        }
    }

    static void crystal(ChunkAccess chunk, BlockPos center, SkyLayout map) {
        long h = map.hash(center.getX(),center.getZ());
        int up = 6+Math.floorMod(h,5), down = 8+Math.floorMod(h>>8,7);
        int rx = 3+Math.floorMod(h>>12,3), rz = 3+Math.floorMod(h>>16,3);
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int x=-rx;x<=rx;x++) for(int z=-rz;z<=rz;z++) for(int y=-down;y<=up;y++) {
            if ((x|y|z)==0) continue;
            pos.setWithOffset(center,x,y,z);
            double d = Math.abs(x)/(double)rx + Math.abs(z)/(double)rz + Math.abs(y)/(double)(y<0?down:up);
            if ((x==0 && z==0) || d+.14*map.wear.getValue(pos.getX(),pos.getY(),pos.getZ())<=1)
                set(chunk,pos,Blocks.BEDROCK.defaultBlockState());
        }
    }
}
