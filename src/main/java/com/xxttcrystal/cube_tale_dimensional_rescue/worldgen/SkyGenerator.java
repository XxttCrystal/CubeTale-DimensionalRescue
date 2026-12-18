package com.xxttcrystal.cube_tale_dimensional_rescue.worldgen;

import com.mojang.serialization.MapCodec;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.world.level.*;
import net.minecraft.world.level.biome.*;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.chunk.ChunkGeneratorStructureState;
import net.minecraft.world.level.levelgen.*;
import net.minecraft.world.level.levelgen.blending.Blender;
import net.minecraft.world.level.levelgen.structure.StructureSet;
import net.minecraft.world.level.levelgen.structure.placement.RandomSpreadStructurePlacement;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplateManager;
import static com.xxttcrystal.cube_tale_dimensional_rescue.worldgen.SkyLayout.*;

public final class SkyGenerator extends ChunkGenerator {
    static final MapCodec<SkyGenerator> CODEC = SkyBiomes.CODEC.xmap(SkyGenerator::new, g -> g.source);
    private static final Set<String> EXCLUDED = Set.of("monument","ocean_ruin_cold","ocean_ruin_warm",
            "shipwreck","ruined_portal_ocean","end_city","mineshaft","mineshaft_mesa","trial_chambers");
    private final SkyBiomes source;

    private SkyGenerator(SkyBiomes source) {
        super(source, filteredSettings(source));
        this.source = source;
    }

    private static java.util.function.Function<Holder<Biome>,BiomeGenerationSettings> filteredSettings(SkyBiomes source) {
        Map<Holder<Biome>,BiomeGenerationSettings> settings = new HashMap<>();
        for (Holder<Biome> biome : source.palette) {
            var builder = new BiomeGenerationSettings.PlainBuilder();
            var features = biome.value().getGenerationSettings().features();
            for (int i=0;i<features.size();i++) {
                for (var h : features.get(i)) {
                    if (h.unwrapKey().isEmpty()) continue;
                    var key = h.unwrapKey().get().location();
                    if (!key.getNamespace().equals("minecraft")) continue;
                    String name = key.getPath();
                    if (name.startsWith("monster_room") || name.startsWith("ore_") || name.startsWith("spring_") || name.startsWith("end_")) continue;
                    if (i==GenerationStep.Decoration.VEGETAL_DECORATION.ordinal() || name.equals("freeze_top_layer")
                            || name.equals("ice_spike") || name.equals("ice_patch") || name.equals("chorus_plant"))
                        builder.addFeature(i,h);
                }
            }
            settings.put(biome,builder.build());
        }
        return b -> settings.getOrDefault(b,BiomeGenerationSettings.EMPTY);
    }

    @Override protected MapCodec<SkyGenerator> codec() { return CODEC; }

    @Override public ChunkGeneratorStructureState createState(HolderLookup<StructureSet> sets, RandomState state, long seed) {
        var placement = sets.listElements().filter(h -> h.key().location().equals(ResourceLocation.withDefaultNamespace("villages")))
                .map(h -> h.value().placement()).filter(RandomSpreadStructurePlacement.class::isInstance)
                .map(RandomSpreadStructurePlacement.class::cast).findFirst().orElse(null);
        source.layout = new SkyLayout(seed,placement);
        if (!(sets instanceof HolderLookup.RegistryLookup<StructureSet> lookup)) return super.createState(sets,state,seed);
        var allowed = lookup.filterElements(set -> set.structures().stream().anyMatch(entry ->
                entry.structure().unwrapKey().map(key -> !EXCLUDED.contains(key.location().getPath())).orElse(true)));
        return super.createState(allowed,state,seed);
    }

    public SkyLayout layout() { return source.layout; }

    @Override public void createStructures(RegistryAccess access, ChunkGeneratorStructureState state, StructureManager manager,
            ChunkAccess chunk, StructureTemplateManager templates) {
        ChunkPos cp = chunk.getPos();
        var plan = layout().plan(cp.x,cp.z);
        if (!outer(plan.phase())) return;
        super.createStructures(access,state,manager,chunk,templates);
        var registry = access.registryOrThrow(Registries.STRUCTURE);
        var starts = new HashMap<>(chunk.getAllStarts());
        starts.entrySet().removeIf(entry -> {
            String path = registry.getKey(entry.getKey()).getPath();
            if (EXCLUDED.contains(path)) return true;
            if (!path.startsWith("village_")) return false;
            if (!cp.equals(plan.village()) || !entry.getValue().isValid()) return true;
            var box = entry.getValue().getBoundingBox();
            for (int x : new int[]{box.minX(),box.maxX()}) for (int z : new int[]{box.minZ(),box.maxZ()})
                if (villageRadius(cp,x,z)>103) return true;
            for (int x=box.minX()>>4;x<=box.maxX()>>4;x++) for (int z=box.minZ()>>4;z<=box.maxZ()>>4;z++)
                if (!cp.equals(layout().plan(x,z).village())) return true;
            return false;
        });
        chunk.setAllStarts(starts);
    }

    @Override public CompletableFuture<ChunkAccess> fillFromNoise(Blender blender, RandomState random, StructureManager manager, ChunkAccess chunk) {
        var cp = chunk.getPos();
        var map = layout();
        var plan = map.plan(cp.x,cp.z);
        if (plan.crystal()!=null) SkyTerrain.crystal(chunk,plan.crystal(),map);
        if (plan.phase()!=Phase.VOID) {
            var pos = new BlockPos.MutableBlockPos();
            for (int x=cp.getMinBlockX();x<=cp.getMaxBlockX();x++) for(int z=cp.getMinBlockZ();z<=cp.getMaxBlockZ();z++) {
                var col = SkyTerrain.column(map,x,z,plan);
                for (int y=col.bottom();y<=col.water();y++) SkyTerrain.set(chunk,pos.set(x,y,z),col.block(y));
            }
        }
        return CompletableFuture.completedFuture(chunk);
    }

    @Override public void buildSurface(WorldGenRegion level, StructureManager manager, RandomState state, ChunkAccess chunk) {
        if (phase(chunk.getPos().x,chunk.getPos().z)==Phase.HOME) SkyTerrain.pillars(level,chunk,layout());
    }

    @Override public void applyCarvers(WorldGenRegion level, long seed, RandomState state, BiomeManager biomes,
                                       StructureManager structures, ChunkAccess chunk, GenerationStep.Carving step) {}

    @Override public void applyBiomeDecoration(WorldGenLevel level, ChunkAccess chunk, StructureManager manager) {
        var cp = chunk.getPos();
        Phase phase = phase(cp.x,cp.z);
        if (phase==Phase.VOID) return;
        super.applyBiomeDecoration(level,chunk,manager);
        if (phase==Phase.HOME) grove(level,cp);
        if (phase==Phase.ICE || phase==Phase.FIRE) {
            var palette = phase==Phase.ICE ? PhaseBlocks.ICE : PhaseBlocks.FIRE;
            var rng = net.minecraft.util.RandomSource.create(layout().hash(cp.x,cp.z));
            var pine = level.registryAccess().registryOrThrow(Registries.CONFIGURED_FEATURE).get(palette.pine);
            for (int i=0;i<12;i++) {
                int x=cp.getMinBlockX()+2+rng.nextInt(12), z=cp.getMinBlockZ()+2+rng.nextInt(12);
                var pos = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,new BlockPos(x,0,z));
                if (level.getBlockState(pos.below()).is(Blocks.SNOW)) pos=pos.below();
                if (!level.getBlockState(pos.below()).is(palette.turf.get()) || !(level.getBlockState(pos).isAir() || level.getBlockState(pos).is(Blocks.SNOW))) continue;
                if (i<2 && pine!=null && layout().plan(cp.x,cp.z).village()==null) pine.place(level,this,rng,pos);
                else level.setBlock(pos,palette.grass.get().defaultBlockState(),2);
            }
        }
    }

    private void grove(WorldGenLevel level, ChunkPos cp) {
        double radius = Math.hypot(cp.getMiddleBlockX(),cp.getMiddleBlockZ());
        if (radius<57 || radius>95) return;
        var rng = net.minecraft.util.RandomSource.create(layout().hash(cp.x,cp.z));
        if (rng.nextFloat()>.32 && !(cp.x==-5 && cp.z==0) && !(cp.x==0 && cp.z==-5)) return;
        var features = level.registryAccess().registryOrThrow(Registries.CONFIGURED_FEATURE);
        for (int i=0;i<4;i++) {
            int x=cp.getMinBlockX()+3+rng.nextInt(10), z=cp.getMinBlockZ()+3+rng.nextInt(10);
            BlockPos pos = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,new BlockPos(x,0,z));
            if (!level.getBlockState(pos.below()).is(Blocks.GRASS_BLOCK)) continue;
            var tree = features.get(ResourceLocation.withDefaultNamespace(rng.nextBoolean() ? "birch" : "oak"));
            if (tree!=null) tree.place(level,this,rng,pos);
        }
    }

    @Override public void spawnOriginalMobs(WorldGenRegion level) {
        ChunkPos cp = level.getCenter();
        if (phase(cp.x,cp.z)==Phase.VOID) return;
        var biome = level.getBiome(cp.getMiddleBlockPosition(SkyTerrain.GRASS));
        var rng = new WorldgenRandom(new LegacyRandomSource(level.getSeed()));
        rng.setDecorationSeed(level.getSeed(),cp.getMinBlockX(),cp.getMinBlockZ());
        NaturalSpawner.spawnMobsForChunkGeneration(level,biome,cp,rng);
    }

    @Override public int getSpawnHeight(LevelHeightAccessor level) { return SkyTerrain.GRASS+1; }
    @Override public int getGenDepth() { return 384; }
    @Override public int getSeaLevel() { return 32; }
    @Override public int getMinY() { return SkyTerrain.FLOOR; }

    @Override public int getBaseHeight(int x, int z, Heightmap.Types type, LevelHeightAccessor level, RandomState random) {
        var c = SkyTerrain.column(layout(),x,z,layout().plan(x>>4,z>>4));
        boolean floor = type==Heightmap.Types.OCEAN_FLOOR_WG || type==Heightmap.Types.OCEAN_FLOOR;
        return (floor && !c.frozen() ? c.top() : c.water())+1;
    }

    @Override public NoiseColumn getBaseColumn(int x, int z, LevelHeightAccessor level, RandomState random) {
        BlockState[] data = new BlockState[level.getHeight()];
        Arrays.fill(data,Blocks.AIR.defaultBlockState());
        var c = SkyTerrain.column(layout(),x,z,layout().plan(x>>4,z>>4));
        for (int y=Math.max(level.getMinBuildHeight(),c.bottom());y<=Math.min(level.getMaxBuildHeight()-1,c.water());y++)
            data[y-level.getMinBuildHeight()] = c.block(y);
        return new NoiseColumn(level.getMinBuildHeight(),data);
    }
    @Override public void addDebugScreenInfo(List<String> lines, RandomState random, BlockPos pos) {
        lines.add("CubeTale / " + at(pos));
    }
}
