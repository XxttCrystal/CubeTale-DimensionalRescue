package com.xxttcrystal.cube_tale_dimensional_rescue.lanmao.client;

import com.mojang.math.Axis;
import com.xxttcrystal.cube_tale_dimensional_rescue.DimensionalRescue;
import com.xxttcrystal.cube_tale_dimensional_rescue.item.RescueItems;
import com.xxttcrystal.cube_tale_dimensional_rescue.lanmao.*;
import com.xxttcrystal.cube_tale_dimensional_rescue.lanmao.ScoreCue.Kind;
import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

import static com.xxttcrystal.cube_tale_dimensional_rescue.lanmao.client.ScorePen.*;
import static java.lang.Math.*;

@EventBusSubscriber(modid = DimensionalRescue.MOD_ID, value = Dist.CLIENT)
public final class ScoreScene {
    private ScoreScene() {}
    private record Mark(ScoreCue cue, long start, int length) {}
    private static final ArrayDeque<Mark> marks = new ArrayDeque<>();
    private static final Map<Integer, Mark> echoes = new HashMap<>();
    private static ClientLevel level;
    private static SoundInstance music;
    private static long musicUntil;
    private static final int MAX_MARKS = 128;

    static boolean playingScore() {
        return music != null && Minecraft.getInstance().getSoundManager().isActive(music);
    }

    private static void stopMusic() {
        if (music != null) Minecraft.getInstance().getSoundManager().stop(music);
        music = null;
    }

    private static void world() {
        var current = Minecraft.getInstance().level;
        if (current == level) return;
        level = current;
        marks.clear();
        echoes.clear();
        stopMusic();
        MelodyHud.reset();
    }

    private static void music(boolean burst) {
        stopMusic();
        if (LanmaoMusic.selected()) return;
        var event = ScoreSound.voice(burst ? "cadenza" : "finale");
        music = new SimpleSoundInstance(event.getLocation(), SoundSource.RECORDS, .78f, 1,
                RandomSource.create(), false, 0, SoundInstance.Attenuation.NONE, 0, 0, 0, true);
        musicUntil = level.getGameTime() + (burst ? 261 : 1200);
        Minecraft.getInstance().getSoundManager().play(music);
    }

    public static void show(ScoreCue cue) {
        world();
        var player = Minecraft.getInstance().player;
        if (level == null || player == null) return;
        boolean local = cue.actor() == player.getId();
        long tick = level.getGameTime();
        if (cue.kind() == Kind.CLEAR) {
            echoes.remove(cue.actor());
            marks.removeIf(mark -> mark.cue.actor() == cue.actor());
            if (local) stopMusic();
            return;
        }
        if (cue.kind() == Kind.FOLLOW) {
            echoes.put(cue.actor(), new Mark(cue, tick, min(13, cue.amount())));
            return;
        }
        if (local && (cue.kind() == Kind.FINALE || cue.kind() == Kind.BURST)) music(cue.kind() == Kind.BURST);
        if (cue.kind() == Kind.END) echoes.remove(cue.actor());
        if (cue.kind() == Kind.SPEND) {
            if (local) MelodyHud.spend(cue.amount());
            notes(cue, cue.amount() >= 150 ? 6 : 2);
            return;
        }
        if (cue.kind() != Kind.IMPACT && cue.kind() != Kind.RETURN) notes(cue, cue.kind() == Kind.END ? 14 : 4);
        int life = switch (cue.kind()) {
            case IMPACT -> 8;
            case RETURN -> 7;
            case FAN, GATHER, CHORD -> 13;
            case ASCENT, CADENCE, SWITCH, ECHO -> 20;
            case END -> 39;
            case FINALE, BURST, PULSE -> 32;
            default -> 10;
        };
        if (marks.size() >= MAX_MARKS) marks.removeFirst();
        marks.addLast(new Mark(cue, tick, life));
    }

    private static void notes(ScoreCue cue, int count) {
        var mc = Minecraft.getInstance();
        boolean localView = mc.options.getCameraType().isFirstPerson() && mc.player != null
                && mc.getCameraEntity() == mc.player && cue.actor() == mc.player.getId();
        if (localView) {
            // Spend already has a HUD animation. Avoid a second, near-camera burst over the aiming reticle.
            if (cue.kind() == Kind.SPEND) return;
            count = min(2, count);
        }
        for (int i = 0; i < count; i++) {
            var where = cue.at().add(radial(i * TAU / count + cue.yaw() * .01745).scale(.9 + .16 * (i % 3)));
            if (localView && where.distanceToSqr(mc.player.getEyePosition()) < 6) {
                Vec3 side = Vec3.directionFromRotation(0, mc.player.getYRot() + 90);
                where = cue.at().add(side.scale(i == 0 ? -2.22 : 2.16))
                        .add(Vec3.directionFromRotation(0, mc.player.getYRot()).scale(2.47));
            }
            double hue = cue.red() ? .0 : cue.dark() ? .68 : .55;
            level.addParticle(ParticleTypes.NOTE, where.x, where.y + .47 + .2 * (i % 4), where.z,
                    hue + (i % 3) / 24d, 0, 0);
        }
    }

    @SubscribeEvent public static void tick(ClientTickEvent.Post event) {
        world();
        if (level == null) return;
        long tick = level.getGameTime();
        marks.removeIf(m -> tick - m.start > m.length);
        echoes.values().removeIf(m -> tick - m.start >= m.length || level.getEntity(m.cue.actor()) == null);
        var p = Minecraft.getInstance().player;
        if (music != null && (p == null || !p.isAlive() || !Lanmao.owner(p) || LanmaoMusic.selected()
                || tick >= musicUntil)) stopMusic();
    }

    @SubscribeEvent public static void render(RenderLevelStageEvent event) {
        if (level == null || event.getStage() != RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS
                || level != Minecraft.getInstance().level || marks.isEmpty() && echoes.isEmpty()) return;
        var mc = Minecraft.getInstance();
        var buffers = mc.renderBuffers().bufferSource();
        var camera = event.getCamera();
        var eye = camera.getPosition();
        float part = mc.getTimer().getGameTimeDeltaPartialTick(false);
        double time = level.getGameTime() + part;
        var pose = event.getPoseStack();
        for (var echo : echoes.values()) {
            if (!(level.getEntity(echo.cue.actor()) instanceof Player p) || !p.isAlive() || p.isInvisibleTo(mc.player)) continue;
            Vec3 pos = behind(p, part, time).subtract(eye);
            pose.pushPose();
            pose.translate(pos.x, pos.y, pos.z);
            pose.mulPose(camera.rotation());
            pose.mulPose(Axis.ZP.rotationDegrees((float)(-8 + 5 * sin(time * .13))));
            pose.scale(.78f, .78f, .78f);
            mc.getItemRenderer().renderStatic(RescueItems.LIUFENG.toStack(), ItemDisplayContext.FIXED, LightTexture.FULL_BRIGHT,
                    OverlayTexture.NO_OVERLAY, pose, buffers, level, p.getId());
            pose.popPose();
        }
        if (!echoes.isEmpty()) buffers.endLastBatch();
        var pen = new ScorePen(buffers.getBuffer(FX), pose.last().pose(), eye, eye,
                new Vec3(camera.getLeftVector()).scale(-1), new Vec3(camera.getUpVector()));
        for (var echo : echoes.values()) {
            if (!(level.getEntity(echo.cue.actor()) instanceof Player p) || !p.isAlive() || p.isInvisibleTo(mc.player)) continue;
            var pos = behind(p, part, time);
            boolean red = echo.cue.red(), dark = echo.cue.dark();
            pen.disc(pos, .9, tone(red, dark), .49, 0, 24);
            pen.orb(pos.add(pen.right.scale(.34)).add(0, .34, 0), .235, time, red, dark, 1);
            staff(pen, pos.add(0, -.32, 0), .73, .052, time * .055, TAU * .88, .13, red, dark, .81, 5);
        }
        for (Mark m : marks) draw(pen, m.cue, time - m.start, m.length, part);
        buffers.endBatch(FX);
    }

    private static Vec3 behind(Player p, float part, double time) {
        // Float the harp just off the left shoulder. The inner edge of its staff remains the replay origin.
        float yaw = p.getViewYRot(part);
        return p.getPosition(part).add(0, p.getBbHeight() * .86 + .055 * sin(time * .17), 0)
                .subtract(Vec3.directionFromRotation(0, yaw).scale(1.1))
                .add(Vec3.directionFromRotation(0, yaw - 90).scale(.79));
    }

    private static void draw(ScorePen pen, ScoreCue cue, double age, double length, float part) {
        var center = cue.at();
        if (age < 0 || age >= length || center.distanceToSqr(pen.eye) > 52 * 52) return;
        boolean dark = cue.dark(), red = cue.red();
        int color = tone(red, dark), rim = outline(dark);
        double t = age / length, ease = 1 - pow(1 - t, 3), alpha = min(1, (1 - t) * 2.25);
        double facing = PI / 2 + toRadians(cue.yaw());
        switch (cue.kind()) {
            case RETURN -> {
                var actor = level.getEntity(cue.actor());
                if (actor == null) return;
                Vec3 to = actor.getPosition(part).add(0, 1, 0);
                Vec3 pos = center.lerp(to, ease).add(0, sin(t * PI) * 1.5, 0);
                pen.gleaming(pos, center.lerp(pos, .73), .052, 0xFFB295, alpha);
                pen.orb(pos, .3 * (1 - t), age, true, dark, alpha);
            }
            case IMPACT, CHORD -> {
                boolean chord = cue.kind() == Kind.CHORD;
                int count = chord ? 9 : 4;
                double r = (.09 + .52 * ease) * (chord ? 1.8 : 1);
                pen.disc(center, r * 1.25, chord ? GOLD : color, alpha * .62, 0, 18);
                for (int i = 0; i < count; i++) {
                    double a = TAU * i / count + t * .75;
                    Vec3 b = center.add(pen.right.scale(cos(a) * r)).add(pen.up.scale(sin(a) * r));
                    pen.sparkle(b, (chord ? .17 : .095) * alpha, i % 2 == 0 ? PAPER : gleam(red), alpha);
                }
                if (chord) {
                    pen.note(center.subtract(pen.right.scale(.2)), .42, .18, color, INK, GOLD, alpha);
                    pen.note(center.add(pen.right.scale(.2)), .42, -.18, color, PEARL, GOLD, alpha);
                }
            }
            case FAN, GATHER -> {
                double arc = cue.kind() == Kind.FAN ? 1.5 : .9;
                staff(pen, center.add(0, .91 + t * .52, 0), .65 + 2.35 * ease, .069, facing - arc / 2,
                        arc, .11, red, dark, alpha, 7);
            }
            case SWITCH, ECHO, ASCENT, CADENCE -> {
                double r = cue.kind() == Kind.CADENCE ? 1 + 9 * ease : 1.05 + .75 * t;
                double angle = (dark ? -1 : 1) * (age * .083 + facing);
                staff(pen, center.add(0, .16 + t * 1.55, 0), r, .071, angle, TAU * .88, .16, red, dark, alpha, 9);
            }
            case FINALE, BURST, PULSE, END -> {
                boolean end = cue.kind() == Kind.END;
                if (end && age < 6) {
                    pen.disc(center.add(0, 1, 0), 1.6, GOLD, .77 * t * 6, 0, 32);
                    return;
                }
                if (end) {
                    t = (age - 6) / (length - 6);
                    ease = 1 - pow(1 - t, 3);
                }
                double radius = .9 + 15.1 * ease;
                boolean duet = end || cue.kind() == Kind.BURST || cue.amount() == 2;
                double angle = facing + (dark ? -1 : 1) * age * .022;
                staff(pen, center.add(0, .14 + .25 * t, 0), radius, .115, angle, TAU, .21, true, dark, alpha, 24);
                if (duet) staff(pen, center.add(0, .74 + .9 * t, 0), radius * .78, .104,
                        -angle, TAU, .24, true, !dark, alpha * .84, 19);
                if (cue.kind() != Kind.PULSE) {
                    staff(pen, center.add(0, .16 + 1.9 * t, 0), 1.34 + .94 * ease, .093,
                            angle + age * .08, TAU * .9, .21, true, !dark, alpha, 12);
                    for (int i = 0; i < 14; i++) {
                        Vec3 spot = center.add(radial(TAU * i / 14 - t).scale(2 + 2.8 * t)).add(0, t * (2 + i % 4), 0);
                        pen.sparkle(spot, .21 * alpha, i % 2 == 0 ? PAPER : GOLD, alpha);
                    }
                }
            }
            default -> {}
        }
    }

    /** Five independently curved lines with barlines and moving pitches, all in the same world-space plane. */
    private static void staff(ScorePen pen, Vec3 center, double r, double gap, double start, double arc, double bend,
                              boolean red, boolean dark, double alpha, int count) {
        int n = max(18, min(96, (int)(arc * (r + 3) * 2)));
        int body = tone(red, dark), rim = outline(dark);
        double width = .012 + min(.029, r * .003);
        Vec3 prev = null;
        for (int i = 0; i <= n; i++) {
            double a = start + i * arc / n;
            Vec3 point = center.add(radial(a).scale(r)).add(0, bend * sin(a * 2 + start), 0);
            if (prev != null) {
                double opacity = alpha * (arc >= TAU ? 1 : min(1, min(i, n - i + 1) * 4d / n));
                for (int j = -2; j <= 2; j++) {
                    pen.line(prev.add(0, j * gap, 0), point.add(0, j * gap, 0), width,
                            abs(j) == 2 ? gleam(red) : body, opacity * (abs(j) == 2 ? .9 : .72));
                }
            }
            if (i % max(4, n / 8) == 0)
                pen.line(point.add(0, -gap * 2.25, 0), point.add(0, gap * 2.25, 0), width * 1.4, GOLD, alpha * .79);
            prev = point;
        }
        for (int i = 0; i < count; i++) {
            double a = start + (i + .45) * arc / count;
            Vec3 point = center.add(radial(a).scale(r)).add(0, bend * sin(a * 2 + start) + gap * ((i * 3 % 5) - 2), 0);
            pen.note(point, gap * 2.8, -.2, body, rim, i % 3 == 0 ? GOLD : gleam(red), alpha);
            if (i % 4 == 0) pen.sparkle(point.add(0, .12, 0), gap * 1.22, GOLD, alpha);
        }
    }
}
