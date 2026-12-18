package com.xxttcrystal.cube_tale_dimensional_rescue.client.menu;

import com.xxttcrystal.cube_tale_dimensional_rescue.DimensionalRescue;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.TextureAtlasStitchedEvent;

@EventBusSubscriber(modid = DimensionalRescue.MOD_ID, value = Dist.CLIENT)
public final class MenuTheme {
    private static final ResourceLocation GUI = ResourceLocation.withDefaultNamespace("textures/atlas/gui.png");
    private static final String PREFIX = "menu/";
    private static Map<ResourceLocation, ResourceLocation> skins = Map.of();

    private MenuTheme() {}

    public static boolean enabled() {
        return Minecraft.getInstance().level == null;
    }

    // Keep vanilla IDs intact, including when a resource pack supplies the in-world sprite.
    @SubscribeEvent
    public static void onStitch(TextureAtlasStitchedEvent event) {
        var atlas = event.getAtlas();
        if (!GUI.equals(atlas.location())) return;
        var replacements = new HashMap<ResourceLocation, ResourceLocation>();
        for (var id : atlas.getTextures().keySet()) {
            if (id.getNamespace().equals(DimensionalRescue.MOD_ID) && id.getPath().startsWith(PREFIX)) {
                replacements.put(ResourceLocation.withDefaultNamespace(id.getPath().substring(PREFIX.length())), id);
            }
        }
        skins = Map.copyOf(replacements);
    }

    public static ResourceLocation sprite(ResourceLocation original) {
        return enabled() ? skins.getOrDefault(original, original) : original;
    }
}
