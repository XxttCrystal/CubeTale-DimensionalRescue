package com.xxttcrystal.cube_tale_dimensional_rescue.lanmao.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.*;
import com.xxttcrystal.cube_tale_dimensional_rescue.DimensionalRescue;
import com.xxttcrystal.cube_tale_dimensional_rescue.lanmao.Lanmao;
import java.io.IOException;
import java.util.ArrayDeque;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterShadersEvent;
import net.neoforged.neoforge.client.event.RenderGuiLayerEvent;

import static java.lang.Math.*;

@EventBusSubscriber(modid = DimensionalRescue.MOD_ID, value = Dist.CLIENT)
public final class MelodyHud {
    private MelodyHud() {}
    private static final ResourceLocation BAR = ResourceLocation.fromNamespaceAndPath("cube_tale_magic_lib", "mana_bar");
    private static final ResourceLocation FRAME = DimensionalRescue.id("hud/melody_frame");
    private static final ResourceLocation NOTE = ResourceLocation.withDefaultNamespace("textures/particle/note.png");
    private static final int W = 12, H = 82, FILL = H - 6;
    private record Spend(long tick, int before, int units) {}
    private static final ArrayDeque<Spend> sparks = new ArrayDeque<>();
    private static int previous = 1000;

    private static ShaderInstance shader;

    @SubscribeEvent public static void shaders(RegisterShadersEvent event) throws IOException {
        event.registerShader(new ShaderInstance(event.getResourceProvider(), DimensionalRescue.id("melody_fill"),
                DefaultVertexFormat.POSITION_TEX), program -> shader = program);
    }

    private static void fill(GuiGraphics g, int x, int top, int bottom, double time, int step, int fallback) {
        if (shader == null) {
            g.fill(x, top, x+6, bottom, fallback);
            return;
        }
        RenderSystem.setShader(() -> shader);
        shader.safeGetUniform("Beat").set((float)(time % 2400) / 20);
        shader.safeGetUniform("Voice").set((float)step);
        RenderSystem.enableBlend();
        var pose = g.pose().last().pose();
        float v = 1 - (bottom - top) / (float)FILL;
        var buffer = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX);
        buffer.addVertex(pose, x, top, 0).setUv(0, v);
        buffer.addVertex(pose, x, bottom, 0).setUv(0, 1);
        buffer.addVertex(pose, x+6, bottom, 0).setUv(1, 1);
        buffer.addVertex(pose, x+6, top, 0).setUv(1, v);
        BufferUploader.drawWithShader(buffer.buildOrThrow());
        RenderSystem.disableBlend();
    }

    static void reset() { sparks.clear(); previous = 1000; }
    static void spend(int units) {
        var mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) return;
        if (sparks.size() >= 5) sparks.removeFirst();
        sparks.add(new Spend(mc.level.getGameTime(), max(previous, Lanmao.melody(mc.player)), units));
    }

    @SubscribeEvent public static void render(RenderGuiLayerEvent.Pre event) {
        if (!event.getName().equals(BAR)) return;
        var mc = Minecraft.getInstance();
        if (mc.player == null || !Lanmao.owner(mc.player)) return;
        event.setCanceled(true);
        if (mc.options.hideGui || mc.getCameraEntity() != mc.player || mc.player.isSpectator() || !mc.player.isAlive()) return;
        draw(event.getGuiGraphics(), mc.player, mc.getTimer().getGameTimeDeltaPartialTick(false));
    }

    private static void tint(int color, float alpha) {
        RenderSystem.setShaderColor((color >> 16 & 255) / 255f, (color >> 8 & 255) / 255f, (color & 255) / 255f, alpha);
    }

    private static void note(GuiGraphics g, int x, int y, int rgb, boolean dark, float alpha) {
        if (alpha < .05f) return;
        tint(dark ? 0x090617 : 0xFCF8FF, alpha);
        for (int i = -1; i <= 1; i += 2) {
            g.blit(NOTE, x+i, y, 0, 0, 8, 8, 8, 8);
            g.blit(NOTE, x, y+i, 0, 0, 8, 8, 8, 8);
        }
        tint(rgb, alpha);
        g.blit(NOTE, x, y, 0, 0, 8, 8, 8, 8);
        RenderSystem.setShaderColor(1, 1, 1, 1);
    }

    private static int pixels(int units) { return (int)round(FILL * units / 1000d); }

    private static void draw(GuiGraphics g, Player p, float partial) {
        var mc = Minecraft.getInstance();
        int units = Lanmao.melody(p), time = Lanmao.finaleTicks(p), rest = Lanmao.restTicks(p);
        boolean red = time > 0, dark = Lanmao.dark(p);
        // The walnut frame has the same pixels, margins, insets and anchor as the core mana frame.
        int left = g.guiWidth() - W - 4, y = (g.guiHeight() - H) / 2, x = left + 3;
        int bottom = y + H - 3, top = bottom - pixels(units);
        double now = p.level().getGameTime() + partial;
        int bright = red ? 0xFFFF756D : dark ? 0xFFC191FF : 0xFFFFD96E;
        int gleam = red ? 0xFFFFAA92 : dark ? 0xFFD3B2FF : 0xFFFFE8A1;
        g.blitSprite(FRAME, left, y, W, H);
        if (top < bottom) fill(g, x, top, bottom, now, red ? 2 : dark ? 1 : 0, bright);
        sparks.removeIf(s -> now < s.tick || now - s.tick > 14);
        for (var s : sparks) {
            double fade = clamp(1 - (now - s.tick) / 14, 0, 1);
            int h = bottom - pixels(max(0, s.before - s.units));
            int a = (int)(fade * 210);
            if (a > 4 && !Lanmao.burst(p))
                g.fill(x, h - (int)ceil(fade * pixels(s.units)), x+6, h, (a << 24) | 0xFFECA6);
        }
        RenderSystem.enableBlend();
        for (var s : sparks) {
            double age = now - s.tick;
            for (int i = 0; i < (s.units > 50 ? 3 : 1); i++) {
                int u = x - 8 - (int)(age * (.9 + i * .6));
                int v = top - 4 + (int)(sin(i * 2 + age * .18) * 7 - age * .9);
                note(g, u, v, (i & 1) == 0 ? bright : 0xFFF196, dark, (float)clamp(1 - age / 14, 0, 1));
            }
        }
        RenderSystem.disableBlend();
        int edge = g.guiWidth()-3;
        String percent = units / 10 + "%";
        int textX = min(left + W/2 - mc.font.width(percent)/2, edge - mc.font.width(percent));
        g.drawString(mc.font, percent, textX, y + H + 3, rest > 0 ? 0xFFBBB3C6 : gleam);
        previous = units;
    }
}
