package com.xxttcrystal.cube_tale_dimensional_rescue.client.menu;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.*;
import com.mojang.logging.LogUtils;
import com.xxttcrystal.cube_tale_dimensional_rescue.DimensionalRescue;
import java.io.IOException;
import java.util.function.Consumer;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.*;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterShadersEvent;

@EventBusSubscriber(modid = DimensionalRescue.MOD_ID, value = Dist.CLIENT)
public final class EndMargin {
    private static ShaderInstance sky;
    private EndMargin() {}

    @SubscribeEvent public static void shaders(RegisterShadersEvent event) {
        registerOptional(event, DimensionalRescue.id("end_cosmos"), DefaultVertexFormat.POSITION, loaded -> sky = loaded);
    }

    static void registerOptional(RegisterShadersEvent event, ResourceLocation id, VertexFormat format,
                                 Consumer<ShaderInstance> assign) {
        try {
            event.registerShader(new ShaderInstance(event.getResourceProvider(), id, format), assign);
        } catch (IOException failure) {
            // The previous program is no longer usable after a resource reload.
            assign.accept(null);
            LogUtils.getLogger().warn("Could not load optional menu shader {}. Disabling this effect until the next resource reload.", id, failure);
        }
    }

    public static boolean ready() {
        return sky != null && GameRenderer.getRendertypeEndPortalShader() != null;
    }

    public static void paintPortal(GuiGraphics gui, int width, int height, long clock) {
        if (GameRenderer.getRendertypeEndPortalShader() == null) {
            gui.fill(0, 0, width, height, -90, 0xff091023);
            gui.flush();
            return;
        }
        gui.flush();
        float previousTime = RenderSystem.getShaderGameTime();
        var previousShader = RenderSystem.getShader();
        try {
            RenderSystem.setShaderGameTime(clock / 50, clock % 50 / 50f);
            gui.fillRenderType(RenderType.endPortal(), 0, 0, width, height, -90);
            gui.flush();
        } finally {
            RenderSystem.setShader(() -> previousShader);
            RenderSystem.setShaderGameTime(0, previousTime * 24000f);
        }
    }

    public static void paint(GuiGraphics gui) {
        var client = Minecraft.getInstance();
        int width = gui.guiWidth(), height = gui.guiHeight();
        long clock = client.options.screenEffectScale().get() > 0 ? Util.getMillis() : 0;
        if (!ready()) {
            gui.fill(0, 0, width, height, 0xff091023); return;
        }
        paintPortal(gui, width, height, clock);
        var pose = gui.pose().last().pose();
        var previousShader = RenderSystem.getShader();
        try {
            sky.safeGetUniform("CanvasSize").set((float)client.getWindow().getWidth(), (float)client.getWindow().getHeight());
            sky.safeGetUniform("Seconds").set((clock % 86400000L) / 1000f);
            RenderSystem.setShader(() -> sky);
            var quad = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION);
            quad.addVertex(pose, 0, height, -80); quad.addVertex(pose, width, height, -80);
            quad.addVertex(pose, width, 0, -80); quad.addVertex(pose, 0, 0, -80);
            BufferUploader.drawWithShader(quad.buildOrThrow());
        } finally {
            RenderSystem.setShader(() -> previousShader);
        }
    }
}
