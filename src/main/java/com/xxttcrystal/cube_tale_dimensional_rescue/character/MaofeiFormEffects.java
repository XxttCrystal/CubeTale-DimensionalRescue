package com.xxttcrystal.cube_tale_dimensional_rescue.character;

import com.xxttcrystal.cube_tale_dimensional_rescue.mixin.ParticleAlphaAccess;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;

/** One immutable world origin per switch. Only vanilla particles and positional sounds are used. */
@OnlyIn(Dist.CLIENT)
final class MaofeiFormEffects {
    private static final int EXPAND = 20, HOLD = 10, WAX_FADE = 6, FALL = 9;
    private static final int SPARKS = 20, WAX_RISE = 15, RUNE_RISE = 18;
    private static final int RUNES = 28, WAX_DOTS = 32;
    private static final List<MaofeiFormEffects> ACTIVE = new ArrayList<>();

    private record RingPoint(Particle particle, double dx, double dz, int fallAt) {}
    private record Spark(Particle particle, Vec3 origin, int waitTicks) {}
    private record Candidate(Vec3 pos, int waitTicks, double rank) {}
    private final List<RingPoint> ring = new ArrayList<>();
    private final List<Spark> sparks = new ArrayList<>();
    private final Vec3 center;
    private final boolean embers;
    private final long seed;
    private final int riseTicks;
    private int age;

    static void start(Vec3 origin, boolean embers, long seed) {
        ACTIVE.add(new MaofeiFormEffects(origin, embers, seed));
    }

    static void clear() { ACTIVE.clear(); }
    static void tick() { ACTIVE.removeIf(MaofeiFormEffects::advance); }

    private MaofeiFormEffects(Vec3 origin, boolean embers, long seed) {
        this.embers = embers;
        this.seed = seed;
        riseTicks = embers ? RUNE_RISE : WAX_RISE;
        center = origin.add(0, embers ? 1 : .055, 0);
        var engine = Minecraft.getInstance().particleEngine;
        var random = RandomSource.create(seed);
        double first = random.nextDouble() * Math.TAU;
        int count = embers ? RUNES : WAX_DOTS;
        for (int i = 0; i < count; i++) {
            // Looking down with north at the top, positive Z points down the screen.
            double angle = first - Math.TAU * i / count;
            var dot = engine.createParticle(embers ? ParticleTypes.ENCHANT : ParticleTypes.WAX_ON,
                    center.x, center.y, center.z, 0, 0, 0);
            if (dot == null) continue;
            int fallAt = EXPAND + HOLD + i;
            dot.setLifetime(embers ? fallAt + FALL : EXPAND + HOLD + WAX_FADE);
            dot.setParticleSpeed(0, 0, 0);
            if (embers) {
                dot.setColor(1, 1, 1);
                dot.scale(1.65f);
            }
            ring.add(new RingPoint(dot, .75 * Math.cos(angle), .75 * Math.sin(angle), fallAt));
        }
        var base = embers ? ParticleTypes.TRIAL_SPAWNER_DETECTED_PLAYER_OMINOUS : ParticleTypes.WAX_ON;
        var accent = embers ? ParticleTypes.SCRAPE : ParticleTypes.WAX_OFF;
        // Sample without replacement so every individual cast stays within the requested fractions.
        int accents = embers ? 4 + random.nextInt(3) : 7 + random.nextInt(7);
        var candidates = new ArrayList<Candidate>(SPARKS);
        for (int i = 0; i < SPARKS; i++) {
            double angle = random.nextDouble() * Math.TAU;
            double distance = .36 + random.nextDouble() * .64;
            double height = random.nextDouble();
            var pos = origin.add(distance * Math.cos(angle), .12 + 1.68 * height, distance * Math.sin(angle));
            // Lower ranks win. Bias white wax toward the ground while keeping the full height eligible.
            double rank = random.nextDouble() + (embers ? 0 : .75 * height);
            candidates.add(new Candidate(pos, 12 + random.nextInt(9), rank));
        }
        candidates.sort(Comparator.comparingDouble(Candidate::rank));
        for (int i = 0; i < SPARKS; i++) {
            var candidate = candidates.get(i);
            var pos = candidate.pos;
            var dot = engine.createParticle(i < accents ? accent : base, pos.x, pos.y, pos.z, 0, 0, 0);
            if (dot == null) continue;
            dot.setParticleSpeed(0, 0, 0);
            dot.setLifetime(candidate.waitTicks + riseTicks);
            sparks.add(new Spark(dot, pos, candidate.waitTicks));
        }
    }

    private void scatterLights() {
        var engine = Minecraft.getInstance().particleEngine;
        int lights = ring.size() / 6;
        for (int i = 0; i < lights; i++) {
            var point = ring.get(i * ring.size() / lights);
            var light = engine.createParticle(ParticleTypes.END_ROD,
                    center.x + point.dx, center.y, center.z + point.dz, point.dx * .045, .035, point.dz * .045);
            if (light != null) {
                light.scale(.65f);
                light.setLifetime(20);
            }
        }
    }

    private void sound(int index) {
        var event = embers ? SoundEvents.AMETHYST_CLUSTER_PLACE : SoundEvents.AXE_SCRAPE;
        float note = .94f + .06f * index;
        var sound = new SimpleSoundInstance(event, SoundSource.PLAYERS, .9f, note,
                RandomSource.create(seed + index), center.x, center.y, center.z) {
            // The vanilla scrape event randomizes pitch as well as sample choice.
            @Override public float getPitch() { return note; }
        };
        Minecraft.getInstance().getSoundManager().play(sound);
    }

    // After vanilla tick has saved the previous position, correct only the current one.
    // This preserves vanilla interpolation and cancels enchant homing and trial buoyancy.
    private boolean advance() {
        if (age == 0 || age == 5 || age == 10) sound(age / 5);
        if (embers && age == EXPAND) scatterLights();
        double radius = Math.min(1, age / (double)EXPAND);
        for (var point : ring) {
            if (!point.particle.isAlive()) continue;
            if (!embers && age > EXPAND + HOLD) {
                float alpha = 1 - (age - EXPAND - HOLD) / (float)WAX_FADE;
                ((ParticleAlphaAccess)point.particle).rescue$setAlpha(Math.max(0, alpha));
            }
            double drop = embers ? Math.clamp((age - point.fallAt) / (double)FALL, 0, 1) : 0;
            point.particle.setPos(center.x + point.dx * radius, center.y - drop, center.z + point.dz * radius);
        }
        for (var spark : sparks) {
            if (!spark.particle.isAlive()) continue;
            double t = Math.clamp((age - spark.waitTicks) / (double)riseTicks, 0, 1);
            var pos = spark.origin;
            spark.particle.setPos(pos.x, pos.y + 2.5 * t * t, pos.z);
        }
        return ++age > EXPAND + HOLD + (embers ? RUNES - 1 + FALL : WAX_FADE);
    }
}
