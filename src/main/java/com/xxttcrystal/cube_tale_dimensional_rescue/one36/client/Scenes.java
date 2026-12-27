package com.xxttcrystal.cube_tale_dimensional_rescue.one36.client;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.xxttcrystal.cube_tale_dimensional_rescue.DimensionalRescue;
import com.xxttcrystal.cube_tale_dimensional_rescue.one36.*;
import java.util.HashMap;
import java.util.Map;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.joml.Matrix4f;

import static java.lang.Math.*;

@EventBusSubscriber(modid = DimensionalRescue.MOD_ID, value = Dist.CLIENT)
public final class Scenes {
    private Scenes() {}
    private static final RenderType LIGHT = RenderType.create("one36_doors", DefaultVertexFormat.POSITION_COLOR,
            VertexFormat.Mode.QUADS, 131072, false, false, RenderType.CompositeState.builder()
                    .setShaderState(RenderStateShard.POSITION_COLOR_SHADER).setCullState(RenderStateShard.NO_CULL)
                    .setTransparencyState(RenderStateShard.TRANSLUCENT_TRANSPARENCY)
                    .setWriteMaskState(RenderStateShard.COLOR_WRITE).createCompositeState(false));
    private static final Vec3 UP = new Vec3(0, 1, 0);
    private record Key(int owner, int slot) {}
    private record Mark(Scene cue, long received) {}
    private static final Map<Key, Mark> live = new HashMap<>();
    private static ClientLevel level;

    static void tick(ClientLevel current) {
        if (current != level) { live.clear(); level = current; }
        if (level == null) return;
        live.values().removeIf(m -> level.getGameTime() >= m.received + min(12, m.cue.ticks()));
    }

    public static void accept(Scene scene) {
        tick(Minecraft.getInstance().level);
        if (level == null || !level.dimension().location().equals(scene.dimension())) return;
        var key = new Key(scene.owner(), scene.slot());
        if (scene.ticks() <= 0) live.remove(key);
        else live.put(key, new Mark(scene, level.getGameTime()));
    }

    static void hud(GuiGraphics g, Player p) {
        var font = Minecraft.getInstance().font;
        int y = 8;
        for (var m : live.values()) {
            var a = m.cue;
            if (a.slot() != 2 || a.at().distanceToSqr(p.position()) > 256) continue;
            long seconds = max(0, (a.ticks() + m.received - level.getGameTime() + 19) / 20);
            Component header = Component.translatable("one36.cube_tale_dimensional_rescue.rules", seconds);
            int width = font.width(header);
            for (var rule : Edicts.Rule.values()) if ((rule.bit() & a.detail()) != 0) width = max(width, font.width(rule.nameText()));
            g.fill(5, y - 3, width + 17, y + 44, 0xb4121220);
            g.fill(5, y - 3, 7, y + 44, 0xffe7b573);
            g.drawString(font, header, 11, y, 0xffffd78a);
            for (var rule : Edicts.Rule.values()) if ((rule.bit() & a.detail()) != 0) {
                y += 11;
                g.drawString(font, rule.nameText(), 11, y, 0xfff3f7ff);
            }
            y += 20;
        }
        if (Edicts.disarmed(p)) g.drawString(font, Component.translatable("one36.cube_tale_dimensional_rescue.disarm"), 10, y, 0xffff856f);
    }

    @SubscribeEvent public static void render(RenderLevelStageEvent event) {
        var mc = Minecraft.getInstance();
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS || level == null
                || mc.level != level || mc.player == null) return;
        boolean preview = One36.owner(mc.player) && One36Client.aimingDoor(mc.player)
                && Poltergeist.distance(mc.player) == 0;
        if (live.isEmpty() && !preview) return;
        var buffers = mc.renderBuffers().bufferSource();
        var eye = event.getCamera().getPosition();
        float partial = mc.getTimer().getGameTimeDeltaPartialTick(false);
        var pen = new Pen(buffers.getBuffer(LIGHT), event.getPoseStack().last().pose(), eye, level.getGameTime() + partial);
        if (preview) pen.door(DoorMaker.aim(mc.player).pos(), mc.player.getYRot(), 0xffe4bc, true);
        for (var m : live.values()) {
            var s = m.cue;
            if (s.slot() < 2) pen.door(s.at(), s.yaw(), s.detail() == 0 ? 0xff905b : s.slot() == 0 ? 0x56eaff : 0xb9a0ff, false);
            if (s.slot() == 2) pen.dome(s.at(), s.yaw(), (s.detail() & Edicts.Rule.REVERSE.bit()) != 0);
            if (s.slot() == 3) {
                var e = level.getEntity(s.detail());
                if (e == null || e.isInvisibleTo(mc.player)) continue;
                var at = e.getPosition(partial).add(0, e.getBbHeight() * .5, 0);
                var caster = level.getEntity(s.owner());
                if (caster != null) {
                    var hand = caster.getEyePosition(partial).add(caster.getViewVector(partial).scale(.58)).add(0, -.32, 0);
                    pen.line(hand, at, .016, 0xb5f4ff, .6);
                }
                for (int i = 0; i < 2; i++) {
                    double t = pen.time / 15 + i * PI;
                    pen.ring(at, horizontal(t), horizontal(t + PI * .5).add(0, i == 0 ? .6 : -.6, 0).normalize(),
                            e.getBbWidth() * .65 + .26, 0x8de9ff, .8, 32);
                }
            }
        }
        buffers.endBatch(LIGHT);
    }

    private static Vec3 horizontal(double radians) { return new Vec3(cos(radians), 0, sin(radians)); }

    private record Pen(VertexConsumer out, Matrix4f pose, Vec3 eye, double time) {
        void vertex(Vec3 point, int rgb, double alpha) {
            out.addVertex(pose, (float)(point.x - eye.x), (float)(point.y - eye.y), (float)(point.z - eye.z))
                    .setColor(((int)(255 * clamp(alpha, 0, 1)) << 24) | rgb);
        }
        void quad(Vec3 a, Vec3 b, Vec3 c, Vec3 d, int color, double alpha) {
            vertex(a, color, alpha); vertex(b, color, alpha); vertex(c, color, alpha); vertex(d, color, alpha);
        }
        void line(Vec3 a, Vec3 b, double width, int color, double alpha) {
            Vec3 edge = a.subtract(eye).cross(b.subtract(eye)).normalize().scale(width / 2);
            quad(a.add(edge), b.add(edge), b.subtract(edge), a.subtract(edge), color, alpha);
        }
        void ring(Vec3 center, Vec3 x, Vec3 y, double radius, int color, double alpha, int steps) {
            Vec3 from = center.add(x.scale(radius));
            for (int i = 1; i <= steps; i++) {
                double angle = TAU * i / steps;
                Vec3 to = center.add(x.scale(radius * cos(angle))).add(y.scale(radius * sin(angle)));
                double width = radius < 2 ? .024 : clamp(from.distanceTo(eye) * .0026, .058, .135);
                line(from, to, width, color, alpha);
                from = to;
            }
        }
        void door(Vec3 base, float yaw, int color, boolean preview) {
            Vec3 side = Vec3.directionFromRotation(0, yaw + 90);
            var mid = base.add(0, 1.5, 0);
            Vec3 left = base.subtract(side.scale(1.2)), right = base.add(side.scale(1.2));
            if (!preview) {
                quad(left, right, right.add(0, 3, 0), left.add(0, 3, 0), 0x1c1734, .39);
                // Drifting slivers and two concentric rings distinguish a live doorway from its outline.
                for (int i = 0; i < 24; i++) {
                    double phase = (i * .381966 + time * .016) % 1;
                    var pos = base.add(side.scale((i % 13 - 6) * .174)).add(0, 3 * phase, 0);
                    line(pos, pos.add(0, .17, 0), .025, color, sin(phase * PI) * .68);
                }
                ring(mid, side, UP, .54, color, .84, 32);
                ring(mid, side, UP, .72, color, .35, 32);
                for (int i = 0; i < 12; i++) {
                    double phi = time * .026 + TAU * i / 12;
                    var radial = side.scale(cos(phi)).add(0, sin(phi), 0);
                    line(mid.add(radial.scale(.64)), mid.add(radial.scale(i % 3 == 0 ? .86 : .74)), .048, 0xfff5d6, .95);
                }
            }
            for (int sign : new int[]{-1, 1}) {
                var a = base.add(side.scale(sign * 1.2));
                var b = a.add(0, 3, 0);
                line(a, b, preview ? .028 : .18, color, preview ? .6 : .26);
                if (!preview) line(a, b, .0625, color, 1);
                for (var corner : List.of(a, b)) {
                    Vec3 d = side.scale(sign * .12), h = UP.scale(.11);
                    quad(corner.add(h), corner.add(d), corner.subtract(h), corner.subtract(d), 0xffefc5, .95);
                    line(corner, corner.add(side.scale(-sign * .32)), .075, color, .95);
                }
            }
            line(left.add(0, 3, 0), right.add(0, 3, 0), .05, color, .9);
            line(left.add(0, .025, 0), right.add(0, .025, 0), .05, color, .9);
        }
        void dome(Vec3 center, float yaw, boolean arrows) {
            Vec3 forward = Vec3.directionFromRotation(0, yaw), side = Vec3.directionFromRotation(0, yaw + 90);
            for (int i = -2; i <= 2; i++) {
                double dy = 5.5 * i + .03;
                ring(center.add(0, dy, 0), forward, side, sqrt(256 - dy * dy), 0xffdd95, i == 0 ? .94 : .42, 96);
            }
            for (int i = 0; i < 6; i++) ring(center, horizontal(i * PI / 6), UP, 16, 0xffb758, .50, 96);
            // Three wax seals circulate on the boundary, one for each active edict.
            for (int i = 0; i < 3; i++) {
                double phi = TAU * i / 3 + time * .006;
                double height = 2.6 + sin(time * .042 + i) * .32;
                Vec3 at = center.add(horizontal(phi).scale(sqrt(256 - height * height))).add(0, height, 0);
                Vec3 tangent = horizontal(phi + PI / 2);
                ring(at, tangent, UP, .96, 0xffc770, .94, 32);
                ring(at, tangent, UP, .82, 0xe86049, .8, 32);
                Vec3 top = at.add(0, .68, 0), bottom = at.add(0, -.68, 0);
                Vec3 left = at.subtract(tangent.scale(.46)), right = at.add(tangent.scale(.46));
                quad(top, right, bottom, left, 0x8e2236, .68);
                for (int k = 0; k <= i; k++) {
                    var mark = at.add(0, (k - i * .5) * .23, 0);
                    line(mark.subtract(tangent.scale(.21)), mark.add(tangent.scale(.21)), .085, 0xffefd0, 1);
                }
                line(top.add(0, .28, 0), top.add(0, .72, 0), .072, 0xffedba, 1);
                line(bottom.add(0, -.28, 0), bottom.add(0, -.72, 0), .072, 0xffedba, 1);
            }
            for (int i = 0; i < 48; i++) {
                var pt = center.add(horizontal(i * TAU / 48).scale(16));
                line(pt.add(0, -.4, 0), pt.add(0, i % 4 == 0 ? 1.6 : .45, 0), .1, 0xffe9b7, .8);
            }
            if (arrows) for (int n = -2; n <= 2; n++) for (int i = -3; i <= 3; i++) {
                var pt = center.add(forward.scale(4 * i + time * .055 % 4)).add(side.scale(n * 4)).add(0, .12, 0);
                if (pt.distanceToSqr(center) > 220) continue;
                var back = pt.subtract(forward.scale(.55));
                line(back.add(side.scale(.48)), pt, .11, 0xffecad, .9);
                line(back.subtract(side.scale(.48)), pt, .11, 0xffecad, .9);
            }
        }
    }
}
