package com.xxttcrystal.cube_tale_dimensional_rescue.client.menu;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.xxttcrystal.cube_tale_dimensional_rescue.DimensionalRescue;
import java.io.IOException;
import java.util.List;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterShadersEvent;

@EventBusSubscriber(modid = DimensionalRescue.MOD_ID, value = Dist.CLIENT)
public final class MenuPortraits {
    private static final List<Portrait> PLAYLIST = List.of(new Portrait("crown", 941f / 1160));
    static final long INTRO = 2400;
    private static final long LOOP = 8000;
    private static final long SLOT = INTRO + 3 * LOOP;
    private static final long FADE = 800;

    private MenuPortraits() {}

    private static final class Portrait {
        final ResourceLocation mask;
        final ResourceLocation program;
        final float aspect;
        ShaderInstance shader;

        Portrait(String name, float aspect) {
            this.mask = DimensionalRescue.id("textures/gui/menu/" + name + ".png");
            this.program = DimensionalRescue.id("portrait_" + name);
            this.aspect = aspect;
        }
    }

    @SubscribeEvent
    public static void shaders(RegisterShadersEvent event) throws IOException {
        for (var portrait : PLAYLIST) {
            event.registerShader(new ShaderInstance(event.getResourceProvider(), portrait.program,
                    DefaultVertexFormat.POSITION_TEX), loaded -> portrait.shader = loaded);
        }
    }

    static void paint(GuiGraphics gui, long elapsed, int boundary) {
        int count = PLAYLIST.size();
        if (count == 0 || boundary >= gui.guiWidth()) return;
        // A single portrait never fades out or replays its introduction.
        long local = count == 1 ? elapsed : elapsed % SLOT;
        var portrait = PLAYLIST.get((int)(elapsed / SLOT % count));
        if (portrait.shader == null) return;
        float opacity = count == 1 ? 1 : Math.min(1, (SLOT - local) / (float) FADE);
        long time = local < INTRO ? local : INTRO + (local - INTRO) % LOOP;
        float available = gui.guiWidth() - boundary;
        float width = Math.min(gui.guiHeight() * .863f * portrait.aspect, Math.min(gui.guiWidth() * .439f, available * .92f));
        float height = width / portrait.aspect;
        float left = Math.max(boundary, gui.guiWidth() * .744f - width / 2);
        float top = gui.guiHeight() * .498f - height / 2;
        gui.flush();
        var pose = gui.pose().last().pose();
        var previous = RenderSystem.getShader();
        int texture = RenderSystem.getShaderTexture(0);
        try {
            RenderSystem.enableBlend();
            RenderSystem.blendFuncSeparate(GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA,
                    GlStateManager.SourceFactor.ZERO, GlStateManager.DestFactor.ONE);
            RenderSystem.setShader(() -> portrait.shader);
            RenderSystem.setShaderTexture(0, portrait.mask);
            portrait.shader.safeGetUniform("Seconds").set(time / 1000f);
            portrait.shader.safeGetUniform("Opacity").set(opacity);
            var quad = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX);
            quad.addVertex(pose, left, top, 0).setUv(0, 0);
            quad.addVertex(pose, left, top + height, 0).setUv(0, 1);
            quad.addVertex(pose, left + width, top + height, 0).setUv(1, 1);
            quad.addVertex(pose, left + width, top, 0).setUv(1, 0);
            BufferUploader.drawWithShader(quad.buildOrThrow());
        } finally {
            RenderSystem.setShaderTexture(0, texture);
            RenderSystem.setShader(() -> previous);
            RenderSystem.defaultBlendFunc();
            RenderSystem.disableBlend();
        }
    }
}
