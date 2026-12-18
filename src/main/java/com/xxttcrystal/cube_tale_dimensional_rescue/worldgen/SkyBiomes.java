package com.xxttcrystal.cube_tale_dimensional_rescue.worldgen;

import com.mojang.serialization.MapCodec;
import java.util.Map;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderSet;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeSource;
import net.minecraft.world.level.biome.Climate;

public final class SkyBiomes extends BiomeSource {
    static final MapCodec<SkyBiomes> CODEC = Biome.LIST_CODEC.fieldOf("biomes").xmap(SkyBiomes::new, b -> b.palette);
    final HolderSet<Biome> palette;
    final Map<String, Holder<Biome>> entries;
    volatile SkyLayout layout = new SkyLayout(0L,null);

    SkyBiomes(HolderSet<Biome> palette) {
        this.palette = palette;
        entries = palette.stream().collect(Collectors.toUnmodifiableMap(h -> h.unwrapKey().orElseThrow().location().getPath(), h -> h));
    }

    @Override protected MapCodec<SkyBiomes> codec() { return CODEC; }
    @Override protected Stream<Holder<Biome>> collectPossibleBiomes() { return palette.stream(); }
    @Override public Holder<Biome> getNoiseBiome(int qx, int qy, int qz, Climate.Sampler sampler) {
        SkyLayout map = layout;
        return entries.get(map.biome(qx*4,qz*4,map.plan(qx>>2,qz>>2)));
    }
}
