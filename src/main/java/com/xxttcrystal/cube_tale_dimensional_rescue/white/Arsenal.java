package com.xxttcrystal.cube_tale_dimensional_rescue.white;

import com.xxttcrystal.cube_magic_content.registry.ContentEffects;
import com.xxttcrystal.cube_tale_dimensional_rescue.DimensionalRescue;
import com.xxttcrystal.cube_tale_dimensional_rescue.ice.IceCombat;
import com.xxttcrystal.cube_tale_dimensional_rescue.ice.IceStatue;
import com.xxttcrystal.cube_tale_magic_lib.api.combat.OffensiveSnapshot;
import com.xxttcrystal.cube_tale_magic_lib.api.effect.ActionRestrictions;
import com.xxttcrystal.cube_tale_magic_lib.api.effect.ForcedEffects;
import com.xxttcrystal.cube_tale_magic_lib.api.spell.TargetSelector;
import com.xxttcrystal.cube_tale_magic_lib.registry.ModAttributes;
import java.util.*;
import java.util.function.Supplier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.RelativeMovement;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.EntityTickEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

/** Transient, per-owner formations. SpellChain alone owns recasts, costs, windows and cooldowns. */
final class Arsenal {
    private static final DeferredRegister<AttachmentType<?>> DATA =
            DeferredRegister.create(NeoForgeRegistries.Keys.ATTACHMENT_TYPES, DimensionalRescue.MOD_ID);
    private static final Supplier<AttachmentType<Arsenal>> ACTIVE =
            DATA.register("white_arsenal", () -> AttachmentType.builder(Arsenal::new).build());
    private static final Supplier<AttachmentType<Long>> STILL =
            DATA.register("sword_still", () -> AttachmentType.builder(() -> 0L).build());

    private final List<WhiteBlade> weapons = new ArrayList<>();
    private final List<Rain> rains = new ArrayList<>();
    private final List<Storm> storms = new ArrayList<>();
    private long petalsDue = Long.MAX_VALUE;

    static void register(IEventBus bus) {
        DATA.register(bus);
        NeoForge.EVENT_BUS.addListener((PlayerTickEvent.Post e) -> {
            if (e.getEntity() instanceof ServerPlayer p && p.hasData(ACTIVE)) of(p).advance(p);
        });
        NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerChangedDimensionEvent e) -> {
            if (e.getEntity() instanceof ServerPlayer p) clear(p);
        });
        NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerLoggedOutEvent e) -> {
            if (e.getEntity() instanceof ServerPlayer p) clear(p);
        });
        NeoForge.EVENT_BUS.addListener((EntityTickEvent.Post e) -> {
            if (e.getEntity() instanceof LivingEntity target && target.hasData(STILL)) {
                if (target.level().getGameTime() >= target.getData(STILL) || ActionRestrictions.controlImmune(target))
                    target.removeData(STILL);
                else stop(target);
            }
        });
    }

    static Arsenal of(ServerPlayer p) { return p.getData(ACTIVE); }

    static void clear(ServerPlayer p) {
        if (!p.hasData(ACTIVE)) return;
        for (WhiteBlade blade : of(p).weapons) blade.discard();
        p.removeData(ACTIVE);
    }

    private static void stop(LivingEntity target) {
        target.setDeltaMovement(Vec3.ZERO);
        target.hurtMarked = true;
    }

    private void advance(ServerPlayer p) {
        weapons.removeIf(weapon -> {
            if (weapon.isRemoved()) return true;
            if (weapon.level() == p.level() && p.level().getGameTime() < weapon.expires) return false;
            weapon.discard();
            return true;
        });
        if (p.level().getGameTime() >= petalsDue) releasePetals(p);
        storms.removeIf(storm -> storm.advance(p, this));
        rains.removeIf(rain -> rain.advance(p, this));
        if (weapons.isEmpty() && storms.isEmpty() && rains.isEmpty()) p.removeData(ACTIVE);
    }

    private WhiteBlade create(ServerPlayer p, Vec3 at) {
        WhiteBlade blade = new WhiteBlade(p, at);
        weapons.add(blade);
        return blade;
    }

    /** All knives of a wave share diminishing returns, but each launch samples current attributes. */
    static final class Hits {
        final double step, floor;
        private final Map<UUID, Integer> counts = new HashMap<>();
        private int accentCount;
        private long nextAccent;
        boolean accent(long now, int interval, int limit) {
            if (accentCount >= limit || now < nextAccent) return false;
            nextAccent = now + interval;
            accentCount++;
            return true;
        }
        Hits(double step, double floor) { this.step = step; this.floor = floor; }
        double factor(UUID target) { return Math.max(floor, 1 - step * counts.getOrDefault(target, 0)); }
        void record(UUID target) { if (step != 0) counts.merge(target, 1, Integer::sum); }
    }

    record Shot(OffensiveSnapshot stats, double constant, double velocity, Hits hits) {
        static Shot capture(ServerPlayer player, Hits hits) {
            OffensiveSnapshot raw = OffensiveSnapshot.capture(player);
            double velocity = raw.value("projectile_velocity_multiplier");
            double constant = raw.value("projectile_damage_bonus") + velocity
                    + ModAttributes.value(player, "dodge_chance") - 1;
            var values = new HashMap<>(raw.values());
            // Only this spell's attack snapshot has already consumed the fixed projectile bonus.
            values.put("projectile_damage_bonus", 0d);
            return new Shot(new OffensiveSnapshot(raw.owner(), values), Math.max(0, constant), velocity, hits);
        }
    }

    void storm(ServerPlayer p, boolean low) {
        Storm storm = new Storm(p, low);
        storm.move(p, 0);
        WhiteFx.leap(p, low);
        if (low) {
            Vec3 plunge = storm.forward.add(0, -Math.tan(Math.toRadians(55)), 0).normalize();
            for (int row = 0; row < 4; row++) {
                for (int slot = -2; slot <= 2; slot++) {
                    Vec3 start = storm.origin.add(storm.forward.scale(2 + row * 2))
                            .add(storm.side.scale(slot)).add(0, 2, 0);
                    create(p, start).slot(slot).suspend(plunge, storm.hits);
                }
            }
            storm.row = 5;
        } else {
            Echo.grant(p, Echo.FALL, 200);
        }
        storms.add(storm);
    }

    private static final class Storm {
        final Vec3 origin, forward, side;
        final boolean low;
        Vec3 first, heading, across;
        final Hits hits = new Hits(.04, .50);
        final long start;
        int row;

        Storm(ServerPlayer p, boolean low) {
            this.low = low;
            origin = p.position();
            forward = IceCombat.facing(p);
            side = forward.cross(new Vec3(0, 1, 0));
            start = p.level().getGameTime();
        }

        // Send a step of the curve, never the entire error to a stale client position. A delayed movement
        // packet must not make the next impulse repeat all the previous steps.
        void move(ServerPlayer p, int age) {
            int duration = low ? 6 : 8;
            int back = low ? 4 : 2;
            Vec3 offset = p.position().subtract(origin);
            if (offset.lengthSqr() > 100) return; // An external teleport supersedes the jump.
            Vec3 v = p.getDeltaMovement();
            double step = Math.max(0, 2.0 * (duration - age) - 1) / (duration * duration);
            if (age >= duration) {
                // Constrain only the two skill axes. Keep lateral movement, aim and terrain collision.
                Vec3 error = forward.scale(-back - offset.dot(forward)).add(0, low ? 0 : 4 - offset.y, 0);
                if (error.lengthSqr() > .04) {
                    var box = p.getBoundingBox();
                    Vec3 correction = Entity.collideBoundingBox(p, error, box, p.level(),
                            p.level().getEntityCollisions(p, box.expandTowards(error)));
                    if (correction.lengthSqr() > 1e-6) {
                        Vec3 at = p.position().add(correction);
                        p.connection.teleport(at.x, at.y, at.z, p.getYRot(), p.getXRot(), RelativeMovement.ROTATION);
                    }
                }
            }
            Vec3 flat = side.scale(v.dot(side)).subtract(forward.scale(back * step));
            p.setDeltaMovement(flat.x, low ? Math.min(0, v.y) : 4 * step, flat.z);
            p.hurtMarked = true;
        }

        void aim(ServerPlayer p) {
            heading = IceCombat.facing(p);
            across = heading.cross(new Vec3(0, 1, 0));
            Vec3 eye = p.getEyePosition();
            first = p.level().clip(new ClipContext(eye, eye.add(p.getLookAngle().scale(24)),
                    ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, p)).getLocation();
        }

        boolean advance(ServerPlayer p, Arsenal arsenal) {
            int age = (int)(p.level().getGameTime() - start);
            if (age > 0 && age <= (low ? 6 : 16)) move(p, age);
            if (low) return age >= 6;
            if (age >= 8 + row * 2) volley(p, arsenal, false);
            return row == 5;
        }

        void volley(ServerPlayer p, Arsenal arsenal, boolean immediateRecall) {
            if (first == null) aim(p);
            Shot shot = Shot.capture(p, hits);
            for (int i = -2; i <= 2; i++) {
                Vec3 point = first.add(heading.scale(row)).add(across.scale(i * .8));
                if (immediateRecall) arsenal.create(p, point.add(0, 1, 0));
                else {
                    Vec3 from = p.getEyePosition().add(across.scale(i * .22));
                    arsenal.create(p, from).slot(i).throwKnife(shot, point.subtract(from), true);
                }
            }
            if (!immediateRecall) WhiteFx.throwing(p, row);
            row++;
        }
    }

    void recall(ServerPlayer p) {
        petalsDue = Long.MAX_VALUE;
        for (Storm storm : storms) while (storm.row < 5) storm.volley(p, this, true);
        storms.clear();
        Vec3 origin = p.getBoundingBox().getCenter();
        Shot shot = Shot.capture(p, new Hits(.05, .40));
        for (WhiteBlade b : weapons) if (!b.isRemoved() && b.knife()) b.recall(shot, origin);
        WhiteFx.recall(p);
    }

    void petals(ServerPlayer p) {
        releasePetals(p);
        petalsDue = p.level().getGameTime() + 20;
        for (int i = -2; i <= 2; i++) create(p, WhiteBlade.shoulder(p, i)).hover(i);
        WhiteFx.petals(p);
    }

    static void releaseWaiting(ServerPlayer p) {
        if (p.hasData(ACTIVE)) of(p).releasePetals(p);
    }

    private void releasePetals(ServerPlayer p) {
        if (petalsDue == Long.MAX_VALUE) return;
        petalsDue = Long.MAX_VALUE;
        Shot shot = null;
        Vec3 aim = WhiteBlade.crosshair(p);
        for (WhiteBlade b : weapons) if (!b.isRemoved() && b.hovering()) {
            if (shot == null) shot = Shot.capture(p, new Hits(0, 1));
            b.release(aim, shot);
        }
        if (shot != null) WhiteFx.cue(p, WhiteFx.Kind.BLOOM);
    }

    void arrow(ServerPlayer p, Vec3 direction, int power) {
        create(p, p.getEyePosition()).shootArrow(Shot.capture(p, new Hits(0, 1)), direction, power);
        WhiteFx.shoot(p, direction, power == 50);
    }

    void swords(ServerPlayer p, LivingEntity target) {
        if (!(target instanceof IceStatue) && !ActionRestrictions.controlImmune(target)) {
            target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 40, 9, false, false, true), p);
            stun(p, target, 40, true);
            target.setData(STILL, target.level().getGameTime() + 40);
            stop(target);
        }
        rains.add(new Rain(p, target));
        WhiteFx.seal(target);
    }

    static void stun(ServerPlayer p, LivingEntity target, int ticks, boolean forced) {
        if (target instanceof IceStatue) return;
        var existing = target.getEffect(ContentEffects.STUN);
        if (ActionRestrictions.controlImmune(target) || (existing != null
                && (existing.isInfiniteDuration() || existing.getDuration() >= ticks))) return;
        var stun = new MobEffectInstance(ContentEffects.STUN, ticks, 0, false, false, true);
        if (forced) ForcedEffects.apply(target, stun, p);
        else target.addEffect(stun, p);
    }

    private static final class Rain {
        final Shot shot;
        LivingEntity target;
        int tick, left = 384, deviating = 192;
        Vec3 center;

        Rain(ServerPlayer p, LivingEntity target) {
            this.target = target;
            center = target.getBoundingBox().getCenter();
            shot = Shot.capture(p, new Hits(.01, .15));
        }

        boolean advance(ServerPlayer p, Arsenal arsenal) {
            if (target != null) {
                if (target.isAlive() && !target.isRemoved() && target.level() == p.level() && TargetSelector.canLock(p, target))
                    center = target.getBoundingBox().getCenter();
                else target = null; // Keep firing at the last known point, even after the veil ends.
            }
            RandomSource random = p.getRandom();
            int count = tick % 5 == 4 ? 4 : 5;
            for (int i = 0; i < count; i++) {
                double angle = left * 2.399963229728653;
                double y = .12 + random.nextDouble() * .88, r = Math.sqrt(1 - y * y);
                Vec3 radial = new Vec3(r * Math.cos(angle), y, r * Math.sin(angle));
                Vec3 from = center.add(radial.scale(5 + random.nextDouble() * 3));
                Vec3 direction = radial.reverse();
                // Sampling without replacement keeps exactly 192 deviations without grouping them.
                if (random.nextInt(left) < deviating) {
                    deviating--;
                    Vec3 side = new Vec3(-Math.sin(angle), 0, Math.cos(angle));
                    double theta = random.nextDouble() * Math.PI * 2;
                    double spread = Math.tan(Math.toRadians(12)) * Math.sqrt(random.nextDouble());
                    direction = direction.add(side.scale(Math.cos(theta) * spread))
                            .add(radial.cross(side).scale(Math.sin(theta) * spread)).normalize();
                }
                arsenal.create(p, from).slot(left % 24).sword(shot, direction);
                left--;
            }
            if (tick % 10 == 0) WhiteFx.rain(p.serverLevel(), center);
            return ++tick == 80;
        }
    }
}
