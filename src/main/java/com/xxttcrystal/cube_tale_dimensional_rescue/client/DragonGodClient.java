package com.xxttcrystal.cube_tale_dimensional_rescue.client;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.xxttcrystal.cube_tale_dimensional_rescue.DimensionalRescue;
import com.xxttcrystal.cube_tale_dimensional_rescue.item.RescueItems;
import java.io.IOException;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.RegisterNamedRenderTypesEvent;
import net.neoforged.neoforge.client.event.RegisterShadersEvent;
import net.neoforged.neoforge.client.extensions.common.RegisterClientExtensionsEvent;

/**
 * Registers the {@code dragon_glow} GLSL shader, the named item RenderType for Dragon God Sword's 3D model,
 * and the 3D transforming Dragon God Armor models.
 */
@EventBusSubscriber(modid = DimensionalRescue.MOD_ID, value = Dist.CLIENT)
public final class DragonGodClient {
    public static final ResourceLocation SHADER_ID = DimensionalRescue.id("dragon_glow");
    private static final Map<ResourceLocation, RenderType> ARMOR_RENDER_TYPES = new ConcurrentHashMap<>();
    private static ShaderInstance dragonGlowShader;

    private DragonGodClient() {}

    @SubscribeEvent
    public static void registerShaders(RegisterShadersEvent event) throws IOException {
        event.registerShader(new ShaderInstance(event.getResourceProvider(), SHADER_ID, DefaultVertexFormat.NEW_ENTITY),
                loaded -> {
                    dragonGlowShader = loaded;
                    ARMOR_RENDER_TYPES.clear();
                });
    }

    @SubscribeEvent
    public static void registerNamedRenderTypes(RegisterNamedRenderTypesEvent event) {
        RenderType itemEntityType = createItemGlowRenderType(TextureAtlas.LOCATION_BLOCKS);
        event.register(SHADER_ID, RenderType.cutout(), itemEntityType, itemEntityType);
    }

    @SubscribeEvent
    public static void registerLayerDefinitions(EntityRenderersEvent.RegisterLayerDefinitions event) {
        event.registerLayerDefinition(DragonGodArmorModel.OUTER_LAYER, () -> DragonGodArmorModel.createLayer(false));
        event.registerLayerDefinition(DragonGodArmorModel.INNER_LAYER, () -> DragonGodArmorModel.createLayer(true));
    }

    @SubscribeEvent
    public static void registerClientExtensions(RegisterClientExtensionsEvent event) {
        var extensions = DragonGodArmorModel.clientExtensions();
        event.registerItem(extensions,
                RescueItems.DRAGON_GOD_HELMET.get(),
                RescueItems.DRAGON_GOD_CHESTPLATE.get(),
                RescueItems.DRAGON_GOD_LEGGINGS.get(),
                RescueItems.DRAGON_GOD_BOOTS.get());
    }

    public static ShaderInstance shader() {
        return dragonGlowShader;
    }

    public static RenderType armorRenderType(ResourceLocation texture) {
        if (dragonGlowShader == null) {
            return RenderType.entityCutout(texture);
        }
        if (ARMOR_RENDER_TYPES.size() >= 64 && !ARMOR_RENDER_TYPES.containsKey(texture)) {
            ARMOR_RENDER_TYPES.clear();
        }
        return ARMOR_RENDER_TYPES.computeIfAbsent(texture, tex -> RenderType.create(
                DimensionalRescue.MOD_ID + "_dragon_god_armor",
                DefaultVertexFormat.NEW_ENTITY,
                VertexFormat.Mode.QUADS,
                1536,
                true,
                false,
                RenderType.CompositeState.builder()
                        .setShaderState(new RenderStateShard.ShaderStateShard(() -> dragonGlowShader))
                        .setTextureState(new RenderStateShard.TextureStateShard(tex, false, false))
                        .setTransparencyState(RenderStateShard.NO_TRANSPARENCY)
                        .setCullState(RenderStateShard.CULL)
                        .setLightmapState(RenderStateShard.LIGHTMAP)
                        .setOverlayState(RenderStateShard.OVERLAY)
                        .setLayeringState(RenderStateShard.VIEW_OFFSET_Z_LAYERING)
                        .setDepthTestState(RenderStateShard.LEQUAL_DEPTH_TEST)
                        .createCompositeState(true)));
    }

    private static RenderType createItemGlowRenderType(ResourceLocation atlas) {
        return RenderType.create(
                DimensionalRescue.MOD_ID + "_dragon_god_item",
                DefaultVertexFormat.NEW_ENTITY,
                VertexFormat.Mode.QUADS,
                1536,
                true,
                false,
                RenderType.CompositeState.builder()
                        .setShaderState(new RenderStateShard.ShaderStateShard(() ->
                                dragonGlowShader != null ? dragonGlowShader
                                        : net.minecraft.client.renderer.GameRenderer.getRendertypeEntityCutoutShader()))
                        .setTextureState(new RenderStateShard.TextureStateShard(atlas, false, false))
                        .setTransparencyState(RenderStateShard.NO_TRANSPARENCY)
                        .setCullState(RenderStateShard.NO_CULL)
                        .setLightmapState(RenderStateShard.LIGHTMAP)
                        .setOverlayState(RenderStateShard.OVERLAY)
                        .createCompositeState(true));
    }
}
