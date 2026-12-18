package com.xxttcrystal.cube_tale_dimensional_rescue.worldgen;

import com.xxttcrystal.cube_tale_dimensional_rescue.DimensionalRescue;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.levelgen.presets.WorldPreset;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.FinalizeSpawnEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.level.LevelEvent;
import net.neoforged.neoforge.registries.RegisterEvent;

public final class SkyWorld {
    public static final ResourceKey<WorldPreset> PRESET = ResourceKey.create(Registries.WORLD_PRESET,DimensionalRescue.id("transcendence"));

    public static void register(IEventBus bus) {
        PhaseBlocks.register(bus);
        bus.addListener(SkyStatus::register);
        NeoForge.EVENT_BUS.addListener(SkyStatus::login);
        bus.addListener(SkyWorld::registerCodecs);
        var events = NeoForge.EVENT_BUS;
        events.addListener(SkyWorld::load);
        events.addListener(SkyWorld::spawn);
        events.addListener(SkyWorld::portal);
        events.addListener(SkyWorld::candidates);
        events.addListener(SkyWorld::specialSpawn);
    }

    private static void registerCodecs(RegisterEvent event) {
        event.register(Registries.CHUNK_GENERATOR,PRESET.location(),() -> SkyGenerator.CODEC);
        event.register(Registries.BIOME_SOURCE,PRESET.location(),() -> SkyBiomes.CODEC);
    }

    public static boolean active(LevelAccessor level) {
        return level instanceof ServerLevel server && server.getChunkSource().getGenerator() instanceof SkyGenerator;
    }

    private static void load(LevelEvent.Load event) {
        if (event.getLevel() instanceof ServerLevel server && active(server)) server.setDayTimePerTick(1f/3f);
    }

    private static void spawn(LevelEvent.CreateSpawnPosition event) {
        if (!(event.getLevel() instanceof ServerLevel server) || !active(server)) return;
        event.getSettings().setSpawn(new BlockPos(0,SkyTerrain.GRASS+1,0),0);
        if (!server.getServer().getWorldData().worldGenOptions().generateBonusChest()) event.setCanceled(true);
    }

    private static void portal(BlockEvent.PortalSpawnEvent event) {
        if (active(event.getLevel())) event.setCanceled(true);
    }

    private static void candidates(LevelEvent.PotentialSpawns event) {
        if (event.getMobCategory()!=MobCategory.MONSTER || !active(event.getLevel())) return;
        if (!SkyLayout.outer(SkyLayout.at(event.getPos()))) event.setCanceled(true);
        else if (event.getSpawnerDataList().isEmpty() && event.getLevel() instanceof ServerLevel level && level.isNight()) {
            var plains = level.registryAccess().registryOrThrow(Registries.BIOME)
                    .getHolderOrThrow(net.minecraft.world.level.biome.Biomes.PLAINS);
            plains.value().getMobSettings().getMobs(MobCategory.MONSTER).unwrap().forEach(event::addSpawnerData);
        }
    }

    private static void specialSpawn(FinalizeSpawnEvent event) {
        if (event.getEntity().getType().getCategory()!=MobCategory.MONSTER || !active(event.getLevel())) return;
        if ((event.getSpawnType()==MobSpawnType.NATURAL || event.getSpawnType()==MobSpawnType.PATROL)
                && !SkyLayout.outer(SkyLayout.at(BlockPos.containing(event.getX(),event.getY(),event.getZ()))))
            event.setSpawnCancelled(true);
    }

    public static int attempts(long dayTime) {
        int d = Math.abs(Math.floorMod(dayTime,24000)-18000);
        return d<=1000 ? 5 : d<=3000 ? 4 : d<=5000 ? 3 : 1;
    }
}
