package com.xxttcrystal.cube_tale_dimensional_rescue.worldgen;

import com.google.common.cache.Cache;
import com.google.common.cache.CacheBuilder;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.levelgen.structure.placement.RandomSpreadStructurePlacement;
import net.minecraft.world.level.levelgen.synth.NormalNoise;

/** Immutable per-world fields. Only the bounded column-planning cache is shared by generation workers. */
public final class SkyLayout {
    public static final int HOME = 8, BAND = 16, FIRST = HOME + 3 * BAND;
    public enum Phase { HOME, VOID, ICE, FIRE, GREEN, STRANGE }
    private static final String[] ICE = ("snowy_plains ice_spikes snowy_taiga grove snowy_slopes jagged_peaks frozen_peaks snowy_beach " +
            "frozen_river frozen_ocean deep_frozen_ocean cold_ocean deep_cold_ocean taiga old_growth_pine_taiga " +
            "old_growth_spruce_taiga windswept_hills windswept_gravelly_hills windswept_forest stony_shore").split(" ");
    private static final String[] FIRE = ("desert badlands wooded_badlands eroded_badlands savanna savanna_plateau windswept_savanna " +
            "stony_peaks jungle sparse_jungle bamboo_jungle desert nether_wastes crimson_forest warped_forest soul_sand_valley basalt_deltas").split(" ");
    private static final String[] GREEN = ("plains sunflower_plains forest flower_forest birch_forest old_growth_birch_forest cherry_grove " +
            "meadow river beach ocean deep_ocean lukewarm_ocean deep_lukewarm_ocean").split(" ");
    private static final String[] STRANGE = ("the_end end_highlands end_midlands end_barrens small_end_islands deep_dark dark_forest swamp " +
            "mangrove_swamp mushroom_fields lush_caves dripstone_caves").split(" ");
    static final Set<String> NETHER = Set.of("nether_wastes","crimson_forest","warped_forest","soul_sand_valley","basalt_deltas");
    private static final String[] NORTH_TOWNS = {"snowy_plains", "taiga"};
    private static final String[] SOUTH_TOWNS = {"desert", "savanna"};
    final long seed;
    final NormalNoise mass, coast, detail, peaks, strata, wear, climate, moisture;
    private final RandomSpreadStructurePlacement villages;
    private final Cache<Long, Plan> plans = CacheBuilder.newBuilder().maximumSize(8192).build();

    SkyLayout(long seed, RandomSpreadStructurePlacement villages) {
        this.seed = seed;
        this.villages = villages;
        RandomSource random = RandomSource.create(seed);
        mass = NormalNoise.create(random.fork(), -7, 1, .5);
        coast = NormalNoise.create(random.fork(), -5, 1, .55);
        detail = NormalNoise.create(random.fork(), -3, 1, .45);
        peaks = NormalNoise.create(random.fork(), -6, 1, .6, .3);
        strata = NormalNoise.create(random.fork(), -4, 1, .65);
        wear = NormalNoise.create(random.fork(), -2, 1, .5);
        climate = NormalNoise.create(random.fork(), -8, 1, .4);
        moisture = NormalNoise.create(random.fork(), -7, 1, .35);
    }

    public static Phase phase(int cx, int cz) {
        double x = cx + .5, z = cz + .5, r = Math.hypot(x, z);
        if (r < HOME) return Phase.HOME;
        if (r < FIRST || (r - FIRST) % (2 * BAND) >= BAND
                || Math.abs(Math.abs(x) - Math.abs(z)) < BAND / Math.sqrt(2)) return Phase.VOID;
        if (Math.abs(x) > Math.abs(z)) return x > 0 ? Phase.GREEN : Phase.STRANGE;
        return z > 0 ? Phase.FIRE : Phase.ICE;
    }

    public static Phase at(BlockPos pos) { return phase(pos.getX() >> 4, pos.getZ() >> 4); }
    public static boolean outer(Phase p) { return p != Phase.HOME && p != Phase.VOID; }

    public record Plan(Phase phase, ChunkPos village, BlockPos crystal) {}
    public Plan plan(int cx, int cz) {
        long key = ChunkPos.asLong(cx, cz);
        Plan cached = plans.getIfPresent(key);
        if (cached != null) return cached;
        Phase phase = phase(cx, cz);
        Plan result = new Plan(phase, villageAt(cx, cz, phase), phase == Phase.VOID ? crystal(cx, cz) : null);
        plans.put(key, result);
        return result;
    }

    // Vanilla village pieces extend up to 80 blocks. Reserve terrain BEFORE jigsaw asks for heights.
    // A rejected start never spills a foundation into protected air chunks.
    private ChunkPos villageAt(int cx, int cz, Phase p) {
        if (villages == null || !outer(p) || p == Phase.STRANGE) return null;
        int step = villages.spacing();
        for (int i = Math.floorDiv(cx-6,step); i <= Math.floorDiv(cx+6,step); i++) {
            for (int j = Math.floorDiv(cz-6,step); j <= Math.floorDiv(cz+6,step); j++) {
                ChunkPos v = villages.getPotentialStructureChunk(seed, i*step, j*step);
                if (Math.abs(v.x-cx) > 6 || Math.abs(v.z-cz) > 6 || phase(v.x,v.z) != p) continue;
                double x = v.x+.5, z = v.z+.5, r = (Math.hypot(x,z)-FIRST) % (2*BAND);
                if (r >= 6 && r < BAND-6 && Math.abs(Math.abs(x)-Math.abs(z)) / Math.sqrt(2) >= BAND/2+6) return v;
            }
        }
        return null;
    }

    static double villageRadius(ChunkPos v, int x, int z) {
        return Math.hypot(x-v.getMiddleBlockX(),z-v.getMiddleBlockZ());
    }

    public String biome(int x, int z, Plan plan) {
        if (plan.phase == Phase.HOME) return "rebirth_plains";
        if (plan.phase == Phase.VOID) return "the_void";
        if (plan.village != null && villageRadius(plan.village,x,z) < 83 + coast.getValue(x,0,z)*13) {
            int type = (int)(hash(plan.village.x,plan.village.z) & 1);
            return switch (plan.phase) {
                case ICE -> NORTH_TOWNS[type];
                case FIRE -> SOUTH_TOWNS[type];
                default -> "plains";
            };
        }
        String[] group = switch (plan.phase) {
            case ICE -> ICE;
            case FIRE -> FIRE;
            case GREEN -> GREEN;
            default -> STRANGE;
        };
        // Warp climate cells with two independent original Minecraft normal-noise fields.
        double u = (x + climate.getValue(x,0,z)*92) / 118;
        double v = (z + moisture.getValue(x,0,z)*92) / 118;
        long closest = 0;
        double best = Double.POSITIVE_INFINITY;
        for (int i = Mth.floor(u)-1; i <= Mth.floor(u)+1; i++) {
            for (int j = Mth.floor(v)-1; j <= Mth.floor(v)+1; j++) {
                long h = hash(i,j);
                double dx = i+.2+((h>>>20)&1023)*.00058-u, dz = j+.2+((h>>>32)&1023)*.00058-v;
                if (dx*dx+dz*dz < best) { best = dx*dx+dz*dz; closest = h; }
            }
        }
        String biome = group[Math.floorMod(closest,group.length)];
        // Move warm seas east without reshuffling the other climate cells in existing seeds.
        return biome.equals("lukewarm_ocean") && (closest & 256)!=0 ? "warm_ocean" : biome;
    }

    long hash(int x, int z) {
        long h = seed ^ (x * 0x9e3779b97f4a7c15L) ^ (z * 0x632be59bd9b4e019L);
        h = (h ^ (h >>> 30)) * 0xbf58476d1ce4e5b9L;
        h = (h ^ (h >>> 27)) * 0x94d049bb133111ebL;
        return h ^ (h >>> 31);
    }

    private BlockPos crystal(int cx, int cz) {
        long h = hash(cx,cz) >>> 1;
        if (h % 1000 >= 4) return null;
        for (int i = -3; i <= 3; i++) for (int j = -3; j <= 3; j++) {
            long other = hash(cx+i,cz+j) >>> 1;
            if (other % 1000 < 4 && other < h) return null;
        }
        return new BlockPos(cx*16+8, 65+(int)((h>>>16)%81), cz*16+8);
    }
}
