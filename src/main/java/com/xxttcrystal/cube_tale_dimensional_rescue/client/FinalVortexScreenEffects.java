package com.xxttcrystal.cube_tale_dimensional_rescue.client;

import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.xxttcrystal.cube_tale_dimensional_rescue.DimensionalRescue;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.util.Mth;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.neoforge.client.event.RenderGuiEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.joml.Matrix4f;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL14;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL30;

/** Final-vortex-only world refraction. One current-frame GPU copy, no readback and no HUD feedback. */
@EventBusSubscriber(modid = DimensionalRescue.MOD_ID, value = Dist.CLIENT)
public final class FinalVortexScreenEffects {
    private static final int COLUMNS = 32, ROWS = 18, BORDER_STEPS = 12;
    private static final float MAX_DISPLACEMENT_PIXELS = 2.25f, MAX_EDGE_OPACITY = 0.26f;
    private static TextureTarget scene;
    private static ClientLevel level;
    private static boolean worldRendered, renderedThisFrame;
    private static long captures, renders, allocations, releases;
    private static FinalVortexEffects.Influence influence = new FinalVortexEffects.Influence(0, 0, 0, 0, 0);
    private static float scale, strength, maxOffset;

    private FinalVortexScreenEffects() {}

    /** Immutable last-frame observations. Counters are cumulative for before/after assertions. Client thread only. */
    public record State(int nearbyDomains, float strength, float screenEffectScale, float ageTicks,
                        float remainingTicks, double distanceToRange, float edgeOpacity,
                        float maxUvOffsetPixels, int meshQuads, int borderQuads,
                        boolean hasSnapshot, int width, int height, boolean renderedThisFrame,
                        long captures, long renders, long allocations, long releases) {}

    public static State state() {
        return new State(influence.domains(), strength, scale, influence.age(), influence.remaining(),
                influence.distanceToRange(), renderedThisFrame ? MAX_EDGE_OPACITY * strength : 0,
                maxOffset, renderedThisFrame ? COLUMNS * ROWS : 0,
                renderedThisFrame ? BORDER_STEPS * 4 : 0, scene != null,
                scene == null ? 0 : scene.width, scene == null ? 0 : scene.height,
                renderedThisFrame, captures, renders, allocations, releases);
    }

    @SubscribeEvent
    public static void beforeFrame(RenderFrameEvent.Pre event) {
        worldRendered = renderedThisFrame = false;
        maxOffset = 0;
        FinalVortexEffects.resetFrame();
        Minecraft minecraft = Minecraft.getInstance();
        if (level != minecraft.level) {
            clear();
            level = minecraft.level;
        }
        var main = minecraft.getMainRenderTarget();
        if (scene != null && (scene.width != main.width || scene.height != main.height)) releaseSnapshot();
        updateInfluence(event.getPartialTick().getGameTimeDeltaPartialTick(false));
        if (strength <= 0) releaseSnapshot();
    }

    @SubscribeEvent
    public static void worldFinished(RenderLevelStageEvent event) {
        if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_LEVEL) worldRendered = true;
    }

    @SubscribeEvent
    public static void afterFrame(RenderFrameEvent.Post event) {
        // Also handle loading overlays / skipped world or GUI passes without retaining a stale capture.
        if (!renderedThisFrame) releaseSnapshot();
    }

    @SubscribeEvent
    public static void logout(ClientPlayerNetworkEvent.LoggingOut event) { clear(); }

    private static void updateInfluence(float partial) {
        Minecraft minecraft = Minecraft.getInstance();
        influence = FinalVortexEffects.influence(partial);
        scale = Mth.clamp(minecraft.options.screenEffectScale().get().floatValue(), 0, 1);
        strength = influence.strength() * scale;
    }

    private static void clear() {
        releaseSnapshot();
        level = null;
        influence = new FinalVortexEffects.Influence(0, 0, 0, 0, 0);
        scale = strength = maxOffset = 0;
        worldRendered = renderedThisFrame = false;
        FinalVortexEffects.resetFrame();
    }

    private static void releaseSnapshot() {
        if (scene == null) return;
        try (var saved = new SavedState()) {
            // RenderTarget.destroyBuffers binds texture/framebuffer zero; restore the caller's bindings too.
            RenderSystem.activeTexture(GL13.GL_TEXTURE0);
            scene.destroyBuffers();
            scene = null;
            releases++;
        }
    }

    // ScreenFlashRenderer captures at HIGHEST; HIGH then refracts before vanilla GUI layers are drawn.
    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void beforeGui(RenderGuiEvent.Pre event) {
        if (!worldRendered) return;
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.level == null || minecraft.level != level) return;
        updateInfluence(event.getPartialTick().getGameTimeDeltaPartialTick(false));
        if (strength <= 0) { releaseSnapshot(); return; }
        var main = minecraft.getMainRenderTarget();
        if (main.width <= 0 || main.height <= 0) { releaseSnapshot(); return; }
        GuiGraphics graphics = event.getGuiGraphics();
        graphics.flush();
        try (var saved = new SavedState()) {
            RenderSystem.activeTexture(GL13.GL_TEXTURE0);
            RenderSystem.disableScissor();
            if (scene != null && (scene.width != main.width || scene.height != main.height)) {
                scene.destroyBuffers();
                scene = null;
                releases++;
            }
            if (scene == null) {
                scene = new TextureTarget(main.width, main.height, false, Minecraft.ON_OSX);
                scene.setFilterMode(GL11.GL_LINEAR);
                allocations++;
            }
            GlStateManager._glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, main.frameBufferId);
            GlStateManager._glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, scene.frameBufferId);
            GlStateManager._glBlitFrameBuffer(0, 0, main.width, main.height, 0, 0, scene.width, scene.height,
                    GL11.GL_COLOR_BUFFER_BIT, GL11.GL_NEAREST);
            main.bindWrite(true);
            captures++;
            RenderSystem.disableDepthTest();
            RenderSystem.depthMask(false);
            RenderSystem.disableCull();
            RenderSystem.disableBlend();
            RenderSystem.setShaderColor(1, 1, 1, 1);
            drawRefraction(graphics);
            drawBorder(graphics);
            renders++;
            renderedThisFrame = true;
        }
    }

    private static void drawRefraction(GuiGraphics graphics) {
        RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
        RenderSystem.setShaderTexture(0, scene.getColorTextureId());
        BufferBuilder builder = RenderSystem.renderThreadTesselator().begin(VertexFormat.Mode.QUADS,
                DefaultVertexFormat.POSITION_TEX_COLOR);
        Matrix4f matrix = graphics.pose().last().pose();
        var window = Minecraft.getInstance().getWindow();
        // Match GameRenderer's fractional orthographic extents. guiWidth/Height round up, which
        // would stretch the whole captured image at window sizes not divisible by GUI scale.
        float width = (float) (window.getWidth() / window.getGuiScale());
        float height = (float) (window.getHeight() / window.getGuiScale());
        float amplitude = Math.min(MAX_DISPLACEMENT_PIXELS, Math.min(scene.width, scene.height) * 0.0018f) * strength;
        float phase = influence.age() * 0.075f;
        for (int y = 0; y < ROWS; y++) {
            for (int x = 0; x < COLUMNS; x++) {
                meshVertex(builder, matrix, width, height, x, y, amplitude, phase);
                meshVertex(builder, matrix, width, height, x, y + 1, amplitude, phase);
                meshVertex(builder, matrix, width, height, x + 1, y + 1, amplitude, phase);
                meshVertex(builder, matrix, width, height, x + 1, y, amplitude, phase);
            }
        }
        BufferUploader.drawWithShader(builder.buildOrThrow());
    }

    private static void meshVertex(BufferBuilder builder, Matrix4f matrix, float width, float height,
                                   int x, int y, float amplitude, float phase) {
        float u = x / (float) COLUMNS, v = y / (float) ROWS;
        // Exact zero displacement on the screen perimeter, softened centre for readable aiming.
        float envelope = (float) (Math.sin(Math.PI * u) * Math.sin(Math.PI * v));
        float radial = Math.min(1, 4 * ((u - 0.5f) * (u - 0.5f) + (v - 0.5f) * (v - 0.5f)));
        envelope *= 0.30f + 0.70f * radial;
        float dx = (float) Math.sin(v * Math.PI * 4 + phase) * amplitude * envelope;
        float dy = (float) Math.cos(u * Math.PI * 4 - phase * 0.83f) * amplitude * envelope;
        maxOffset = Math.max(maxOffset, Math.max(Math.abs(dx), Math.abs(dy)));
        // Framebuffer V starts at the bottom; GUI Y starts at the top. Clamp as a numerical guard.
        builder.addVertex(matrix, u * width, v * height, 0)
                .setUv(Mth.clamp(u + dx / scene.width, 0, 1), Mth.clamp(1 - v + dy / scene.height, 0, 1))
                .setColor(0xFFFFFFFF);
    }

    private static void drawBorder(GuiGraphics graphics) {
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        BufferBuilder builder = RenderSystem.renderThreadTesselator().begin(VertexFormat.Mode.QUADS,
                DefaultVertexFormat.POSITION_COLOR);
        Matrix4f matrix = graphics.pose().last().pose();
        var window = Minecraft.getInstance().getWindow();
        float width = (float) (window.getWidth() / window.getGuiScale());
        float height = (float) (window.getHeight() / window.getGuiScale());
        float band = Math.min(width, height) * 0.18f;
        // Nested rectangular strips share corners rather than stacking four opaque corner overlays.
        for (int i = 0; i < BORDER_STEPS; i++) {
            float a = i / (float) BORDER_STEPS, b = (i + 1f) / BORDER_STEPS;
            float outer = band * a, inner = band * b;
            int ca = edgeColor(a), cb = edgeColor(b);
            borderQuad(builder, matrix, outer, outer, width - outer, outer,
                    width - inner, inner, inner, inner, ca, cb);
            borderQuad(builder, matrix, width - outer, outer, width - outer, height - outer,
                    width - inner, height - inner, width - inner, inner, ca, cb);
            borderQuad(builder, matrix, width - outer, height - outer, outer, height - outer,
                    inner, height - inner, width - inner, height - inner, ca, cb);
            borderQuad(builder, matrix, outer, height - outer, outer, outer,
                    inner, inner, inner, height - inner, ca, cb);
        }
        BufferUploader.drawWithShader(builder.buildOrThrow());
    }

    private static int edgeColor(float inward) {
        float fade = 1 - inward;
        fade = fade * fade * (3 - 2 * fade);
        int alpha = Math.round(255 * MAX_EDGE_OPACITY * strength * fade);
        return alpha << 24 | 0x7136A6;
    }

    private static void borderQuad(BufferBuilder builder, Matrix4f matrix,
                                   float ax, float ay, float bx, float by,
                                   float cx, float cy, float dx, float dy, int outer, int inner) {
        builder.addVertex(matrix, ax, ay, 0).setColor(outer);
        builder.addVertex(matrix, bx, by, 0).setColor(outer);
        builder.addVertex(matrix, cx, cy, 0).setColor(inner);
        builder.addVertex(matrix, dx, dy, 0).setColor(inner);
    }

    /** Restore through Mojang's wrappers so their state cache remains consistent with OpenGL. */
    private static final class SavedState implements AutoCloseable {
        private final boolean depth = GL11.glIsEnabled(GL11.GL_DEPTH_TEST);
        private final boolean depthMask = GL11.glGetBoolean(GL11.GL_DEPTH_WRITEMASK);
        private final boolean blend = GL11.glIsEnabled(GL11.GL_BLEND);
        private final boolean cull = GL11.glIsEnabled(GL11.GL_CULL_FACE);
        private final boolean scissor = GL11.glIsEnabled(GL11.GL_SCISSOR_TEST);
        private final int srcRgb = GL11.glGetInteger(GL14.GL_BLEND_SRC_RGB);
        private final int dstRgb = GL11.glGetInteger(GL14.GL_BLEND_DST_RGB);
        private final int srcAlpha = GL11.glGetInteger(GL14.GL_BLEND_SRC_ALPHA);
        private final int dstAlpha = GL11.glGetInteger(GL14.GL_BLEND_DST_ALPHA);
        private final int readFramebuffer = GL11.glGetInteger(GL30.GL_READ_FRAMEBUFFER_BINDING);
        private final int drawFramebuffer = GL11.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING);
        private final int activeTexture = GlStateManager._getActiveTexture();
        private final int texture;
        private final int shaderTexture = RenderSystem.getShaderTexture(0);
        private final ShaderInstance shader = RenderSystem.getShader();
        private final int program = GL11.glGetInteger(GL20.GL_CURRENT_PROGRAM);
        private final float[] color = RenderSystem.getShaderColor().clone();
        private final float[] clearColor = new float[4];
        private final int[] viewport = new int[4];

        SavedState() {
            GL11.glGetIntegerv(GL11.GL_VIEWPORT, viewport);
            GL11.glGetFloatv(GL11.GL_COLOR_CLEAR_VALUE, clearColor);
            RenderSystem.activeTexture(GL13.GL_TEXTURE0);
            texture = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
            RenderSystem.activeTexture(activeTexture);
        }

        @Override public void close() {
            GlStateManager._glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, readFramebuffer);
            GlStateManager._glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, drawFramebuffer);
            RenderSystem.viewport(viewport[0], viewport[1], viewport[2], viewport[3]);
            RenderSystem.clearColor(clearColor[0], clearColor[1], clearColor[2], clearColor[3]);
            RenderSystem.setShader(() -> shader);
            RenderSystem.setShaderColor(color[0], color[1], color[2], color[3]);
            RenderSystem.setShaderTexture(0, shaderTexture);
            RenderSystem.activeTexture(GL13.GL_TEXTURE0);
            GlStateManager._bindTexture(texture);
            RenderSystem.activeTexture(activeTexture);
            GlStateManager._glUseProgram(program);
            RenderSystem.blendFuncSeparate(srcRgb, dstRgb, srcAlpha, dstAlpha);
            if (blend) RenderSystem.enableBlend(); else RenderSystem.disableBlend();
            if (depth) RenderSystem.enableDepthTest(); else RenderSystem.disableDepthTest();
            RenderSystem.depthMask(depthMask);
            if (cull) RenderSystem.enableCull(); else RenderSystem.disableCull();
            // We only change scissor enable, never the box itself.
            if (scissor) GlStateManager._enableScissorTest(); else RenderSystem.disableScissor();
        }
    }
}
