package com.xxttcrystal.cube_tale_dimensional_rescue.character;

import com.xxttcrystal.cube_tale_dimensional_rescue.ice.IceCombat;
import com.xxttcrystal.cube_tale_magic_lib.api.attribute.AttributeMath;
import com.xxttcrystal.cube_tale_magic_lib.api.combat.OffensiveSnapshot;
import com.xxttcrystal.cube_tale_magic_lib.api.damage.DamageHelper;
import com.xxttcrystal.cube_tale_magic_lib.api.spell.SpellDamage;
import com.xxttcrystal.cube_tale_magic_lib.registry.ModDamageTypes;
import java.util.ArrayList;
import java.util.List;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import java.util.function.Supplier;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.*;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

final class MaofeiFire {
    private MaofeiFire() {}
    static final int MAIN_RADIUS = 4, FOLLOW_RADIUS = 3, MAIN_HEIGHT = 16, FOLLOW_HEIGHT = 12;
    static final double FLAME_SIZE = 6;
    private static final int FLAME_TICKS = 40;
    private static final double STEP_DISTANCE = 1.35;
    private static final Supplier<AttachmentType<Flight>> FLIGHT = Maofei.TYPES.register("maofei_flight",
            () -> AttachmentType.builder(Flight::new).build());
    private static final Supplier<AttachmentType<Footstep>> STEP = Maofei.TYPES.register("candle_step",
            () -> AttachmentType.builder(() -> new Footstep(Vec3.ZERO, 0)).build());
    private record Footstep(Vec3 position, double distance) {}
    private record Release(OffensiveSnapshot snapshot, float damage, Vec3 direction, Set<UUID> hits) {
        boolean rain() { return direction == null; }
    }
    private static final class Flight {
        final List<Flame> flames = new ArrayList<>();
        final List<Drop> drops = new ArrayList<>();
        ServerLevel level;
    }

    static void register(IEventBus bus) {
        bus.addListener(MaofeiParticles::register);
        NeoForge.EVENT_BUS.addListener(MaofeiFire::tick);
    }

    static void clear(ServerPlayer p) { p.removeData(FLIGHT); }

    private static Flight flight(ServerPlayer p) {
        var flight = p.getData(FLIGHT);
        if (flight.level != p.level()) {
            flight.flames.clear();
            flight.drops.clear();
            flight.level = p.serverLevel();
        }
        return flight;
    }

    static List<LivingEntity> enemies(LivingEntity p, Vec3 center, double half) {
        var level = p.level();
        var bounds = new AABB(center.x - half, level.getMinBuildHeight(), center.z - half,
                center.x + half, level.getMaxBuildHeight(), center.z + half);
        return level.getEntitiesOfClass(LivingEntity.class, bounds, q -> Math.abs(q.getX() - center.x) <= half
                && Math.abs(q.getZ() - center.z) <= half && IceCombat.enemy(p, q));
    }

    static void launch(ServerPlayer p) {
        var release = new Release(OffensiveSnapshot.capture(p), AttributeMath.amount(1.2 * Maofei.fireAttack(p)),
                Vec3.directionFromRotation(0, p.getYRot()), null);
        flight(p).flames.add(new Flame(p.getEyePosition(), release));
        sound(p, p.position(), SoundEvents.FIRECHARGE_USE, .7f, 1.2f);
    }

    static void windup(ServerPlayer p) {
        // Vanilla selects charge1 with seed 0. Start the call before the 16-tick chant, not on release.
        p.serverLevel().playSeededSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.VEX_CHARGE,
                SoundSource.PLAYERS, 2f, 1f, 0L);
        sound(p, p.position(), SoundEvents.BAT_TAKEOFF, 1.4f, 1f);
        sound(p, p.position(), SoundEvents.ARROW_SHOOT, .35f, .5f);
    }

    static void rain(ServerPlayer p, Vec3 center) {
        var release = new Release(OffensiveSnapshot.capture(p), AttributeMath.amount(1.5 * Maofei.fireAttack(p)), null, new HashSet<>());
        var flight = flight(p);
        scatter(p, flight, release, center, 12, MAIN_RADIUS, MAIN_HEIGHT, 16);
        for (var q : enemies(p, center, MAIN_RADIUS))
            scatter(p, flight, release, q.position(), 8, FOLLOW_RADIUS, FOLLOW_HEIGHT, 8);
    }

    private static void scatter(ServerPlayer p, Flight flight, Release release, Vec3 at, int count, int radius,
                                int height, int ticks) {
        var random = p.getRandom();
        for (int i = 0; i < count; i++) {
            var start = at.add((random.nextDouble() * 2 - 1) * radius, height, (random.nextDouble() * 2 - 1) * radius);
            flight.drops.add(new Drop(start, release, random.nextInt(ticks)));
        }
    }

    private static void ring(ServerPlayer p, Vec3 at, float volume, long seed) {
        p.serverLevel().playSeededSound(null, at.x, at.y, at.z, SoundEvents.TRIDENT_RETURN,
                SoundSource.PLAYERS, volume, .5f, seed);
    }

    private static void sound(ServerPlayer p, Vec3 at, SoundEvent sound, float volume, float pitch) {
        p.serverLevel().playSound(null, at.x, at.y, at.z, sound, SoundSource.PLAYERS, volume, pitch);
    }

    static void circle(ServerPlayer p, Vec3 at, double radius, boolean fire) {
        MaofeiParticles.send(p, at, fire ? MaofeiParticles.Kind.IMPACT : MaofeiParticles.Kind.VIGIL, radius);
    }

    private static void steps(ServerPlayer p) {
        var last = p.getExistingDataOrNull(STEP);
        if (!p.hasEffect(Maofei.CANDLE) || !p.isAlive() || p.isSpectator()) {
            if (last != null) p.removeData(STEP);
            return;
        }
        Vec3 at = p.position();
        if (last == null || at.distanceToSqr(last.position) > 9) {
            p.setData(STEP, new Footstep(at, STEP_DISTANCE));
            return;
        }
        double stride = at.subtract(last.position).horizontalDistance();
        if (stride < .035) return;
        double distance = last.distance + stride;
        if (p.onGround() && !p.isPassenger() && distance >= STEP_DISTANCE) {
            MaofeiParticles.send(p, at, MaofeiParticles.Kind.STEP, .85);
            distance = 0;
        }
        p.setData(STEP, new Footstep(at, distance));
    }

    private static void tick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer p)) return;
        steps(p);
        var flight = p.getExistingDataOrNull(FLIGHT);
        if (flight == null) return;
        if (p.level() != flight.level || !p.isAlive() || !Maofei.owner(p)) { clear(p); return; }
        flight.flames.removeIf(flame -> flame.advance(p));
        // Keep every tick of the volley. Bound the number of simultaneous voices in large crowds.
        int early = 0;
        Vec3 first = null, last = null;
        for (var it = flight.drops.iterator(); it.hasNext();) {
            Drop drop = it.next();
            if (!drop.advance(p)) continue;
            it.remove();
            if (drop.surface == null) continue;
            if (first == null || (drop.delay < 8 && early == 0)) first = drop.surface;
            if (drop.delay < 8) early++;
            last = drop.surface;
        }
        if (first != null) {
            // Only the main rain can spawn in the last eight ticks. Keep its scattered
            // impacts under the fading return instead of restarting the entire burst.
            float gain = early == 0 ? .17f : early == 1 ? .72f : 1f;
            sound(p, first, SoundEvents.FIREWORK_ROCKET_BLAST, gain * 1.8f, .9f);
            sound(p, first, SoundEvents.ARROW_HIT, gain * .85f, 1.4f);
            // Seed 8 selects return2, seed 3 selects return3 in vanilla 1.21.1.
            // Their overlapping half-speed tails ring through the last impact.
            if (early > 0) ring(p, first, gain * 1.55f, 8L);
            if (early > 1) {
                sound(p, last, SoundEvents.ARROW_HIT, .5f, 1.4f);
                ring(p, last, 1.45f, 3L);
            }
        }
        if (flight.flames.isEmpty() && flight.drops.isEmpty()) clear(p);
    }

    // Sample terrain once at birth. The particle column and the single area hit share one clock.
    // No entity raycast, projectile simulation or damage in transit.
    private static final class Drop {
        final Vec3 start;
        final Release release;
        Vec3 surface, visualStart;
        final int delay;
        int age, duration;

        Drop(Vec3 start, Release release, int delay) {
            this.start = start;
            this.release = release;
            this.delay = delay;
            age = -delay;
        }

        boolean advance(ServerPlayer p) {
            if (age < 0) { age++; return false; }
            if (age == 0) {
                var hit = terrain(p, start);
                if (hit.getType() != HitResult.Type.BLOCK) return true;
                surface = hit.getLocation();
                double height = start.y - surface.y;
                duration = Math.max(1, (int)Math.ceil(height / 2.8));
                // Offset the visual origin only. The vertical terrain query and landing are immutable.
                var random = java.util.concurrent.ThreadLocalRandom.current();
                double yaw = random.nextDouble(2 * Math.PI);
                double offset = height * Math.tan(Math.toRadians(random.nextDouble(20, 32)));
                visualStart = start.add(offset * Math.cos(yaw), 0, offset * Math.sin(yaw));
            }
            Vec3 tip = visualStart.lerp(surface, (age + 1.0) / duration);
            MaofeiParticles.fall(p, tip, visualStart.subtract(surface).scale(1.0 / duration));
            if (++age < duration) return false;
            impact(p, surface, release);
            return true;
        }
    }

    static BlockHitResult terrain(LivingEntity p, Vec3 start) {
        var bottom = new Vec3(start.x, p.level().getMinBuildHeight() - 1, start.z);
        return p.level().clip(new ClipContext(start, bottom, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, p));
    }

    private static double speed(int tick) {
        double remaining = 1 - tick / (double)FLAME_TICKS;
        return 1.2 * remaining * remaining;
    }

    static Vec3 flameEnd(LivingEntity caster) {
        double distance = 0;
        for (int i = 0; i < FLAME_TICKS; i++) distance += speed(i);
        var eye = caster.getEyePosition();
        return trace(caster, eye, eye.add(Vec3.directionFromRotation(0, caster.getYRot()).scale(distance))).getLocation();
    }

    // The read-only preview and the live flame share the same block and enemy clipping.
    private static HitResult trace(LivingEntity p, Vec3 at, Vec3 next) {
        HitResult result = p.level().clip(new ClipContext(at, next, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, p));
        var sweep = new AABB(at, result.getLocation()).inflate(.12);
        for (var q : p.level().getEntitiesOfClass(LivingEntity.class, sweep, q -> IceCombat.enemy(p, q))) {
            var box = q.getBoundingBox().inflate(.12);
            var point = box.contains(at) ? at : box.clip(at, result.getLocation()).orElse(null);
            if (point != null) result = new EntityHitResult(q, point);
        }
        return result;
    }

    private static final class Flame {
        Vec3 at;
        final Release release;
        int age;

        Flame(Vec3 start, Release release) {
            at = start;
            this.release = release;
        }

        boolean advance(ServerPlayer p) {
            var contact = trace(p, at, at.add(release.direction.scale(speed(age))));
            Vec3 next = contact.getLocation();
            boolean hit = contact.getType() != HitResult.Type.MISS;
            var level = p.serverLevel();
            level.sendParticles(ParticleTypes.FLAME, next.x, next.y, next.z, 9, .09, .09, .09, .018);
            level.sendParticles(ParticleTypes.SMALL_FLAME, at.x, at.y, at.z, 4, .08, .08, .08, .01);
            at = next;
            if (++age < FLAME_TICKS && !hit) return false;
            impact(p, at, release);
            return true;
        }
    }

    private static void impact(ServerPlayer p, Vec3 at, Release release) {
        boolean rain = release.rain();
        double size = rain ? 2.5 : FLAME_SIZE;
        if (rain) MaofeiParticles.send(p, at, MaofeiParticles.Kind.SPLASH, size / 2);
        else circle(p, at, 1.5, true);
        var area = AABB.ofSize(at, size, size, size);
        for (var q : p.serverLevel().getEntitiesOfClass(LivingEntity.class, area, q -> IceCombat.enemy(p, q))) {
            var source = DamageHelper.source(p.level(), ModDamageTypes.FIRE, null, p, p, null, release.snapshot);
            boolean repeat = rain && release.hits.contains(q.getUUID());
            if (SpellDamage.hurt(q, source, release.damage * (repeat ? .2f : 1f)) && rain) release.hits.add(q.getUUID());
            if (!q.isAlive()) continue;
            if (rain) Maofei.mark(p, q, 200);
            else {
                var launch = Vec3.directionFromRotation(0, q.getYRot()).scale(-.25);
                q.setDeltaMovement(launch.x, 1, launch.z);
                q.hurtMarked = true;
            }
            q.setRemainingFireTicks(Math.max(q.getRemainingFireTicks(), rain ? 400 : 140));
        }
    }
}
