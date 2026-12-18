package com.xxttcrystal.cube_tale_dimensional_rescue.character.trace;

import com.google.gson.JsonParser;
import com.mojang.logging.LogUtils;
import com.mojang.serialization.JsonOps;
import com.xxttcrystal.cube_tale_dimensional_rescue.DimensionalRescue;
import com.xxttcrystal.cube_tale_dimensional_rescue.api.Characters;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.resources.FileToIdConverter;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimplePreparableReloadListener;
import net.minecraft.util.profiling.ProfilerFiller;

final class TraceDefinitions extends SimplePreparableReloadListener<Map<ResourceLocation, TraceTree>> {
    private static final FileToIdConverter FILES = FileToIdConverter.json(DimensionalRescue.MOD_ID + "/trace_tree");
    private static volatile Map<ResourceLocation, TraceTree> trees = Map.of();

    static TraceTree get(ResourceLocation role) { return trees.getOrDefault(role, TraceTree.EMPTY); }
    static void clear() { trees = Map.of(); }

    @Override
    protected Map<ResourceLocation, TraceTree> prepare(ResourceManager resources, ProfilerFiller profiler) {
        Map<ResourceLocation, TraceTree> next = new HashMap<>();
        FILES.listMatchingResources(resources).forEach((file, resource) -> {
            var role = FILES.fileToId(file);
            try (var reader = resource.openAsReader()) {
                if (role.equals(Characters.EMPTY) || !Characters.REGISTRY.containsKey(role))
                    throw new IllegalArgumentException("Unknown or empty character " + role);
                next.put(role, TraceTree.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseReader(reader)).getOrThrow());
            } catch (Exception failure) {
                LogUtils.getLogger().error("Invalid trace tree {}, retaining previous definition", file, failure);
                next.put(role, get(role));
            }
        });
        return Map.copyOf(next);
    }

    @Override
    protected void apply(Map<ResourceLocation, TraceTree> next, ResourceManager resources, ProfilerFiller profiler) {
        trees = next;
    }
}
