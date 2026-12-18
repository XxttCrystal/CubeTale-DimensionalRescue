package com.xxttcrystal.cube_tale_dimensional_rescue.client.ice;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.math.Axis;
import com.xxttcrystal.cube_tale_dimensional_rescue.DimensionalRescue;
import com.xxttcrystal.cube_tale_dimensional_rescue.item.RescueItems;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimplePreparableReloadListener;
import net.minecraft.util.profiling.ProfilerFiller;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterClientReloadListenersEvent;
import net.neoforged.neoforge.client.extensions.common.IClientItemExtensions;
import net.neoforged.neoforge.client.extensions.common.RegisterClientExtensionsEvent;

import static com.xxttcrystal.cube_tale_dimensional_rescue.client.ice.SilverMesh.*;

@EventBusSubscriber(modid = DimensionalRescue.MOD_ID, value = Dist.CLIENT)
public final class SilverRenderer extends BlockEntityWithoutLevelRenderer {
    private static final RenderType BODY = RenderType.create("silver_ash",
            DefaultVertexFormat.NEW_ENTITY, VertexFormat.Mode.TRIANGLES, 1048576, false, false,
            RenderType.CompositeState.builder()
                    .setShaderState(RenderStateShard.RENDERTYPE_ENTITY_CUTOUT_NO_CULL_SHADER)
                    .setTextureState(new RenderStateShard.TextureStateShard(
                            DimensionalRescue.id("textures/ice/silver_ash.png"), false, false))
                    .setCullState(RenderStateShard.NO_CULL).setLightmapState(RenderStateShard.LIGHTMAP)
                    .setOverlayState(RenderStateShard.OVERLAY).createCompositeState(false));
    private static final RenderType FLAME = aura("silver_folds", RenderStateShard.TRANSLUCENT_TRANSPARENCY);
    private static final RenderType GLOW = aura("silver_radiance", RenderStateShard.LIGHTNING_TRANSPARENCY);
    private static SilverMesh mesh;
    private static LivingEntity holder;

    private static RenderType aura(String name, RenderStateShard.TransparencyStateShard blend) {
        return RenderType.create(name, DefaultVertexFormat.POSITION_COLOR, VertexFormat.Mode.TRIANGLES,
                524288, false, false, RenderType.CompositeState.builder()
                        .setShaderState(RenderStateShard.POSITION_COLOR_SHADER)
                        .setCullState(RenderStateShard.NO_CULL).setWriteMaskState(RenderStateShard.COLOR_WRITE)
                        .setTransparencyState(blend).createCompositeState(false));
    }

    private SilverRenderer(Minecraft mc) {
        super(mc.getBlockEntityRenderDispatcher(), mc.getEntityModels());
    }

    @SubscribeEvent public static void register(RegisterClientExtensionsEvent event) {
        event.registerItem(new IClientItemExtensions() {
            private SilverRenderer renderer;
            @Override public BlockEntityWithoutLevelRenderer getCustomRenderer() {
                if (renderer == null) renderer = new SilverRenderer(Minecraft.getInstance());
                return renderer;
            }
        }, RescueItems.SILVER_ASH.get());
    }

    @SubscribeEvent public static void reload(RegisterClientReloadListenersEvent event) {
        event.registerReloadListener(new SimplePreparableReloadListener<SilverMesh>() {
            @Override protected SilverMesh prepare(ResourceManager resources, ProfilerFiller profiler) {
                return new SilverMesh(resources);
            }
            @Override protected void apply(SilverMesh model, ResourceManager resources, ProfilerFiller profiler) {
                mesh = model;
            }
        });
    }

    public static boolean ready() { return mesh != null; }

    /** Scoped to ItemRenderer.renderStatic on the render thread. Nested renders restore their caller. */
    public static LivingEntity swapHolder(LivingEntity entity) {
        LivingEntity old = holder;
        holder = entity;
        return old;
    }

    @Override public void renderByItem(ItemStack stack, ItemDisplayContext view, PoseStack pose,
                                       MultiBufferSource buffers, int light, int overlay) {
        if (mesh == null) return;
        var mc = Minecraft.getInstance();
        float partial = mc.getTimer().getGameTimeDeltaPartialTick(false);
        double tick = mc.level == null ? 0 : mc.level.getGameTime() + (double)partial;
        boolean icon = view == ItemDisplayContext.GUI;
        boolean first = view.firstPerson();
        boolean held = first || view == ItemDisplayContext.THIRD_PERSON_LEFT_HAND || view == ItemDisplayContext.THIRD_PERSON_RIGHT_HAND;
        boolean left = view == ItemDisplayContext.FIRST_PERSON_LEFT_HAND || view == ItemDisplayContext.THIRD_PERSON_LEFT_HAND;
        pose.pushPose();
        try {
            pose.translate(.5f,.5f,.5f);
            if (left) pose.scale(-1,1,1);
            double cut = held ? IceScenes.slashTime(holder, left, partial) : -1;
            float length;
            if (first) {
                FrostCut.firstPerson(pose, cut);
                length = 1.42f;
            } else if (held) {
                // ItemInHandLayer places the origin at the front edge of the fist, arm y=10.
                // Translate two pixels back and up to the palm before rotating around the grip.
                pose.translate(0, -2f / 16, 2f / 16);
                pose.mulPose(Axis.ZP.rotationDegrees(-6));
                pose.mulPose(Axis.XP.rotationDegrees(158 - (float)FrostCut.grip(cut)*61));
                pose.mulPose(Axis.YP.rotationDegrees(-90));
                length = 2.12f;
            } else {
                if (view == ItemDisplayContext.GROUND) {
                    pose.translate(0,.12f,0);
                    pose.mulPose(Axis.ZP.rotationDegrees(117));
                    length = .84f;
                } else {
                    pose.mulPose(Axis.ZP.rotationDegrees(135));
                    length = icon ? 1.23f : 1.08f;
                }
                pose.mulPose(Axis.YP.rotationDegrees(180));
            }
            float s = length / 715;
            // A little extra projected width keeps the supplied inlay and wing readable at 16 px.
            if (icon) pose.scale(1.94f,1,1.94f);
            pose.scale(s,s,s);
            // Mesh coordinates: guard 0, pommel 107. Pivot inside the wrapped handle.
            pose.translate(0,held ? -48 : 250.5,0);
            var m = pose.last().pose();
            var flow = SilverFlow.sample(holder, view, m, tick);
            var out = buffers.getBuffer(BODY);
            if (held) light = LightTexture.pack(Math.max(10,LightTexture.block(light)), LightTexture.sky(light));
            for (int group = 0; group < 4; group++)
                mesh.parts[group].draw(pose.last(), out, group == 0 ? LightTexture.FULL_BRIGHT : light, overlay);
            pose.pushPose();
            pose.translate(23,3,0);
            pose.mulPose(Axis.ZP.rotation(flow.pendant));
            pose.mulPose(Axis.XP.rotation(flow.swivel));
            pose.translate(-23,-3,0);
            mesh.parts[4].draw(pose.last(), out, light, overlay);
            pose.translate(34,-50,7.1f);
            pose.mulPose(Axis.ZP.rotation(flow.pendant*.64f));
            pose.translate(-34,50,-7.1f);
            mesh.parts[5].draw(pose.last(), out, light, overlay);
            pose.popPose();

            float clock = icon ? 0 : (float)(tick % 100 * .64);
            boolean far = !icon && m.m30()*m.m30()+m.m31()*m.m31()+m.m32()*m.m32() > 24 * 24;
            var flame = buffers.getBuffer(FLAME);
            if (!far) mesh.layers[PLUMES].draw(PLUMES, m, flame, clock, flow, icon ? .64f : .97f);
            mesh.layers[SHEATH].draw(SHEATH, m, flame, clock, flow, 1);
            if (!far && !icon) {
                mesh.layers[SILK].draw(SILK, m, flame, clock, flow, .95f);
                mesh.layers[FACETS].draw(FACETS, m, flame, clock, flow, first ? .78f : 1);
            }
            var glow = buffers.getBuffer(GLOW);
            if (!far && !icon) {
                mesh.layers[MIST].draw(MIST, m, glow, clock, flow, .55f + flow.heat*.18f);
                mesh.layers[FILAMENT].draw(FILAMENT, m, glow, clock, flow, 1);
                mesh.layers[SPARKS].draw(SPARKS, m, glow, clock, flow, 1);
                mesh.layers[INLAYS].draw(INLAYS, m, glow, clock, flow, 1);
                if (held) flow.cinders.draw(mc.gameRenderer.getMainCamera(), tick, glow, !first);
            }
            mesh.layers[CORE].draw(CORE, m, glow, clock, flow, 1);
        } finally {
            pose.popPose();
        }
    }
}
