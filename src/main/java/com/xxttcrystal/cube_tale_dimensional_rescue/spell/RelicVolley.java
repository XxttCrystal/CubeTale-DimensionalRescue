package com.xxttcrystal.cube_tale_dimensional_rescue.spell;

import com.xxttcrystal.cube_tale_dimensional_rescue.character.StariverPassives.Weapon;
import com.xxttcrystal.cube_tale_dimensional_rescue.spell.RelicFrames.Frame;
import com.xxttcrystal.cube_tale_dimensional_rescue.spell.RelicFrames.Style;
import com.xxttcrystal.cube_tale_magic_lib.api.attribute.AttributeMath;
import com.xxttcrystal.cube_tale_magic_lib.api.damage.DamageHelper;
import com.xxttcrystal.cube_tale_magic_lib.api.effect.ActionRestrictions;
import com.xxttcrystal.cube_tale_magic_lib.api.spell.SpellDamage;
import com.xxttcrystal.cube_tale_magic_lib.api.spell.SpellMovement;
import com.xxttcrystal.cube_tale_magic_lib.api.spell.TargetSelector;
import com.xxttcrystal.cube_tale_magic_lib.effect.Paralysis;
import com.xxttcrystal.cube_tale_magic_lib.registry.DamageBranches;
import com.xxttcrystal.cube_tale_magic_lib.registry.ModDamageTypes;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

final class RelicVolley {
    private static final int SCATTER_TICKS = 6, SWORD_LIFETIME = 80, SPEAR_STAGGER = 2, SPLASH_DELAY = 4,
            SPEAR_STICK_TICKS = 12, LIGHTNING_SEGMENTS = 5;
    private static final Vec3 DOWN = new Vec3(0, -1, 0);
    private final RelicSalvo.Strike strike;
    private final long cast;
    private final List<Flight> flights = new ArrayList<>();
    private final Set<UUID> splashed = new HashSet<>();

    private enum SwordPhase { FLIGHT, RETURNING, ORBITING }

    private static final class Flight {
        final int index;
        final Vec3 ray;
        final int delay;
        Vec3 pos;
        LivingEntity target;
        Vec3 lastAim;
        boolean detached;
        int impact = -1, nextSearch;
        double floor;
        boolean splashDone, acquired;
        SwordPhase swordPhase = SwordPhase.FLIGHT;

        Flight(int index, Vec3 pos, Vec3 ray, int delay) {
            this.index = index;
            this.pos = pos;
            this.ray = ray;
            this.delay = delay;
        }

        void step(Vec3 end, Style style, List<Frame> frames) {
            frames.add(new Frame(index, style, pos, end));
            pos = end;
        }
    }

    RelicVolley(ServerPlayer owner, RelicSalvo.Strike strike, long cast) {
        this.strike = strike;
        this.cast = cast;
        if (strike.weapon() == Weapon.SWORD) {
            double offset = owner.getRandom().nextDouble() * Math.PI * 2;
            for (int index = 0; index < 20; index++) {
                double angle = offset + 2 * Math.PI * index / 20;
                Vec3 ray = new Vec3(Math.cos(angle), .14 + .12 * (index % 3), Math.sin(angle)).normalize();
                flights.add(new Flight(index, owner.position().add(0, owner.getBbHeight() * .63, 0), ray, 0));
            }
        } else {
            Vec3 base = RelicSalvo.spearBase(owner);
            var targets = new ArrayList<>(owner.serverLevel().getEntitiesOfClass(LivingEntity.class,
                    RelicSalvo.SPEAR_BOX.bounds(base), entity -> BlackDragonSpells.enemy(owner, entity)
                            && TargetSelector.canLock(owner, entity) && !entity.isInvisibleTo(owner) && owner.hasLineOfSight(entity)));
            targets.sort(Comparator.comparingDouble(target -> target.distanceToSqr(base)));
            for (LivingEntity target : targets) {
                Vec3 crown = target.position().add(0, target.getBbHeight() + .05, 0);
                BlockHitResult ceiling = clip(owner, crown, crown.add(0, 3.25, 0));
                if (ceiling.isInside()) continue;
                Vec3 origin = ceiling.getLocation().add(0, -.04, 0);
                Flight flight = new Flight(flights.size(), origin, DOWN, flights.size() * SPEAR_STAGGER);
                BlockHitResult floor = clip(owner, origin, new Vec3(origin.x, owner.level().getMinBuildHeight(), origin.z));
                flight.floor = floor.getType() == HitResult.Type.BLOCK ? floor.getLocation().y : target.getY() - 8;
                flights.add(flight);
            }
        }
    }

    boolean empty() { return flights.isEmpty(); }

    boolean tick(ServerPlayer owner, long now) {
        int age = (int) (now - cast);
        if (age <= 0) return false;
        List<Frame> frames = new ArrayList<>();
        List<LivingEntity> candidates = new ArrayList<>();
        if (strike.weapon() == Weapon.SWORD && age > SCATTER_TICKS && age < SWORD_LIFETIME) {
            candidates = new ArrayList<>(owner.serverLevel().getEntitiesOfClass(LivingEntity.class,
                    owner.getBoundingBox().inflate(RelicSalvo.SEARCH_RADIUS), target -> valid(owner, target) && owner.hasLineOfSight(target)));
        }
        var iterator = flights.iterator();
        while (iterator.hasNext()) {
            Flight flight = iterator.next();
            if (strike.weapon() == Weapon.SPEAR) {
                if (age < flight.delay) continue;
                if (spear(owner, flight, age, frames)) iterator.remove();
            } else if (sword(owner, flight, age, candidates, frames)) {
                iterator.remove();
            }
        }
        RelicFrames.send(owner, cast, frames);
        return empty();
    }

    private static boolean valid(ServerPlayer owner, LivingEntity target) {
        return target.level() == owner.level() && !target.isRemoved() && target.isAlive() && !target.isInvisibleTo(owner)
                && TargetSelector.canLock(owner, target) && BlackDragonSpells.enemy(owner, target)
                && target.distanceToSqr(owner) <= RelicSalvo.SEARCH_RADIUS * RelicSalvo.SEARCH_RADIUS;
    }

    private boolean sword(ServerPlayer owner, Flight flight, int age, List<LivingEntity> candidates, List<Frame> frames) {
        if (age >= SWORD_LIFETIME) return true;
        Vec3 from = flight.pos;
        if (age <= SCATTER_TICKS) {
            Vec3 intended = from.add(flight.ray.scale(.46));
            if (!loaded(owner, intended)) return true;
            BlockHitResult block = clip(owner, from, intended);
            flight.step(block.getLocation(), Style.SCATTER, frames);
            if (block.getType() != HitResult.Type.MISS) flight.swordPhase = SwordPhase.RETURNING;
            return false;
        }

        if (flight.swordPhase == SwordPhase.FLIGHT) {
            if (flight.target == null && !flight.acquired) {
                candidates.removeIf(target -> !valid(owner, target));
                if (candidates.isEmpty()) {
                    flight.swordPhase = SwordPhase.RETURNING;
                } else {
                    flight.target = candidates.get(owner.getRandom().nextInt(candidates.size()));
                    flight.acquired = true;
                }
            } else if (flight.target != null && flight.lastAim != null && !TargetSelector.canLock(owner, flight.target)) {
                // Guidance is gone. The original target can still intersect the last flight segment.
                flight.detached = true;
            } else if (flight.target == null || (!flight.detached && !valid(owner, flight.target))) {
                flight.target = null;
                flight.swordPhase = SwordPhase.RETURNING;
            }
            if (flight.swordPhase == SwordPhase.FLIGHT) {
                if (!flight.detached) flight.lastAim = flight.target.getBoundingBox().getCenter();
                Vec3 aim = flight.lastAim.subtract(from);
                Vec3 intended = from.add(aim.normalize().scale(Math.min(1.05, aim.length())));
                if (!loaded(owner, intended)) {
                    flight.target = null;
                    flight.swordPhase = SwordPhase.RETURNING;
                } else {
                    BlockHitResult block = clip(owner, from, intended);
                    Vec3 end = block.getLocation();
                    AABB box = flight.target.getBoundingBox().inflate(.08);
                    Vec3 contact = box.contains(from) ? from : box.clip(from, end).orElse(null);
                    if (contact != null && (!flight.detached || flight.target.level() == owner.level()
                            && BlackDragonSpells.enemy(owner, flight.target))
                            && (block.getType() == HitResult.Type.MISS || from.distanceToSqr(contact) < from.distanceToSqr(end))) {
                        flight.step(contact, Style.CHASE, frames);
                        float amount = AttributeMath.amount(strike.power() * .16);
                        var wind = strike.source(owner, contact);
                        boolean hurt;
                        if (flight.target.getHealth() < 30 && amount > 0) {
                            var magic = DamageHelper.source(owner.level(), ModDamageTypes.MAGIC, DamageBranches.MAGIC.getKey(),
                                    owner, owner, contact, strike.offense());
                            hurt = SpellDamage.hurtWithOnHitDamage(flight.target, wind, amount, magic, 30);
                        } else {
                            hurt = SpellDamage.hurt(flight.target, wind, amount);
                        }
                        if (hurt) owner.serverLevel().sendParticles(ParticleTypes.SWEEP_ATTACK, contact.x, contact.y, contact.z, 1, 0, 0, 0, 0);
                        return true;
                    }
                    flight.step(end, Style.CHASE, frames);
                    if (block.getType() != HitResult.Type.MISS || flight.detached && aim.lengthSqr() <= 1.05 * 1.05) {
                        flight.target = null;
                        flight.swordPhase = SwordPhase.RETURNING;
                    }
                    return false;
                }
            }
        }

        if (flight.swordPhase == SwordPhase.RETURNING) {
            Vec3 home = owner.position().add(0, owner.getBbHeight() * .63, 0);
            Vec3 delta = home.subtract(from);
            if (delta.lengthSqr() <= 1.15 * 1.15) {
                flight.swordPhase = SwordPhase.ORBITING;
                flight.nextSearch = age + 8;
            } else {
                Vec3 end = from.add(delta.normalize().scale(Math.min(.72, delta.length())));
                if (!loaded(owner, end)) return true;
                BlockHitResult block = clip(owner, from, end);
                flight.step(block.getLocation(), Style.RETURN, frames);
                if (block.getType() != HitResult.Type.MISS) {
                    flight.swordPhase = SwordPhase.ORBITING;
                    flight.nextSearch = age + 4;
                }
                return false;
            }
        }

        if (flight.swordPhase == SwordPhase.ORBITING) {
            if (age >= flight.nextSearch) {
                candidates.removeIf(target -> !valid(owner, target));
                if (!candidates.isEmpty()) {
                    flight.target = candidates.get(owner.getRandom().nextInt(candidates.size()));
                    flight.acquired = true;
                    flight.detached = false;
                    flight.lastAim = null;
                    flight.swordPhase = SwordPhase.FLIGHT;
                    return sword(owner, flight, age, candidates, frames);
                }
                flight.nextSearch = age + 10;
            }
            Vec3 centre = owner.position().add(0, owner.getBbHeight() * .62, 0);
            double angle = age * .22 + flight.index * Math.PI * (3 - Math.sqrt(5));
            Vec3 orbit = centre.add(Math.cos(angle) * 1.05, Math.sin(angle * .7) * .24, Math.sin(angle) * 1.05);
            Vec3 delta = orbit.subtract(from);
            Vec3 end = from.add(delta.scale(Math.min(1, .52 / Math.max(.52, delta.length()))));
            flight.step(end, Style.ORBIT, frames);
        }
        return false;
    }

    private boolean spear(ServerPlayer owner, Flight flight, int age, List<Frame> frames) {
        Vec3 from = flight.pos;
        if (flight.impact >= 0) {
            LivingEntity target = flight.target;
            if (target != null && target.level() == owner.level() && !target.isRemoved() && target.isAlive()
                    && TargetSelector.canLock(owner, target) && target.hasEffect(Paralysis.EFFECT) && !ActionRestrictions.controlImmune(target)
                    && Math.hypot(target.getX() - from.x, target.getZ() - from.z) < .9) {
                int elapsed = age - flight.impact;
                if (elapsed < SPLASH_DELAY) {
                    double descent = Math.max(0, target.getY() - flight.floor) / Math.max(1, SPLASH_DELAY - elapsed);
                    var path = SpellMovement.trace(target, DOWN, descent);
                    if (path.distance() > 1e-4) {
                        Vec3 feet = path.end();
                        if (target instanceof ServerPlayer player) player.connection.teleport(feet.x, feet.y, feet.z, player.getYRot(), player.getXRot());
                        else target.setPos(feet.x, feet.y, feet.z);
                        target.resetFallDistance();
                    }
                }
                flight.step(new Vec3(target.getX(), target.getY() + .12, target.getZ()), Style.STUCK, frames);
            } else {
                flight.target = null;
                flight.step(from, Style.STUCK, frames);
            }

            if (!flight.splashDone && age - flight.impact >= SPLASH_DELAY) {
                flight.splashDone = true;
                Vec3 pos = flight.pos;
                AABB cell = AABB.ofSize(new Vec3(pos.x, flight.floor + .5, pos.z), 3, 3, 3);
                for (LivingEntity enemy : owner.serverLevel().getEntitiesOfClass(LivingEntity.class, cell,
                        entity -> BlackDragonSpells.enemy(owner, entity)
                                && clip(owner, pos.add(0, .05, 0), entity.getBoundingBox().getCenter()).getType() == HitResult.Type.MISS)) {
                    if (splashed.add(enemy.getUUID())) strike.hit(owner, enemy, pos, .5);
                }
            }
            return age - flight.impact >= SPLASH_DELAY + SPEAR_STICK_TICKS;
        }

        Vec3 next = from.add(0, -1.35, 0);
        if (!loaded(owner, next) || next.y < flight.floor - 1.35) return true;
        BlockHitResult block = clip(owner, from, next);
        Vec3 end = block.getLocation(), contact = null;
        LivingEntity closest = null;
        AABB swept = new AABB(from, end).inflate(.5);
        for (LivingEntity enemy : owner.serverLevel().getEntitiesOfClass(LivingEntity.class, swept,
                entity -> BlackDragonSpells.enemy(owner, entity))) {
            AABB spearSweep = enemy.getBoundingBox().inflate(.5);
            Vec3 point = spearSweep.contains(from) ? from : spearSweep.clip(from, end).orElse(null);
            if (point != null && (closest == null || point.y > contact.y)
                    && (block.getType() == HitResult.Type.MISS || point.y > end.y)) {
                closest = enemy;
                contact = point;
            }
        }
        flight.step(contact == null ? end : contact, Style.SPEAR, frames);
        if (closest != null) {
            flight.impact = age;
            if (strike.hit(owner, closest, contact, 1.1) && closest.isAlive() && !ActionRestrictions.controlImmune(closest)
                    && (closest.addEffect(new MobEffectInstance(Paralysis.EFFECT, 40), owner) || closest.hasEffect(Paralysis.EFFECT))) {
                flight.target = closest;
                closest.stopRiding();
                closest.setDeltaMovement(Vec3.ZERO);
                closest.hurtMarked = true;
                BlockHitResult ground = clip(owner, closest.position().add(0, .02, 0),
                        new Vec3(closest.getX(), owner.level().getMinBuildHeight(), closest.getZ()));
                flight.floor = ground.getType() == HitResult.Type.BLOCK && !ground.isInside() ? ground.getLocation().y : closest.getY();
            }
            impact(owner, flight, frames);
        } else if (block.getType() != HitResult.Type.MISS) {
            flight.pos = end.add(0, .035, 0);
            flight.impact = age;
            impact(owner, flight, frames);
        }
        return false;
    }

    private static void impact(ServerPlayer owner, Flight flight, List<Frame> frames) {
        Vec3 pos = flight.pos;
        if (!(owner.level() instanceof net.minecraft.server.level.ServerLevel level)) return;
        Vec3 previous = pos.add(0, 3.4, 0);
        for (int segment = 0; segment < LIGHTNING_SEGMENTS; segment++) {
            boolean finalSegment = segment == LIGHTNING_SEGMENTS - 1;
            Vec3 next = finalSegment ? pos.add(0, .08, 0)
                    : pos.add((owner.getRandom().nextDouble() - .5) * .55, 3.4 * (1 - (segment + 1d) / LIGHTNING_SEGMENTS),
                    (owner.getRandom().nextDouble() - .5) * .55);
            frames.add(new Frame(1024 + flight.index * LIGHTNING_SEGMENTS + segment, Style.LIGHTNING, previous, next));
            previous = next;
        }
        level.sendParticles(ParticleTypes.FLASH, pos.x, pos.y + .15, pos.z, 1, 0, 0, 0, 0);
        level.sendParticles(ParticleTypes.ELECTRIC_SPARK, pos.x, pos.y + .2, pos.z, 28, .22, .48, .22, .16);
        level.sendParticles(ParticleTypes.END_ROD, pos.x, pos.y + .25, pos.z, 10, .18, .4, .18, .035);
        level.playSound(null, BlockPos.containing(pos), SoundEvents.TRIDENT_THUNDER.value(), SoundSource.PLAYERS, .72f, 1.25f);
        level.playSound(null, BlockPos.containing(pos), SoundEvents.TRIDENT_HIT_GROUND, SoundSource.PLAYERS, .72f, 1.05f);
    }

    private static BlockHitResult clip(ServerPlayer owner, Vec3 from, Vec3 to) {
        return owner.level().clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, owner));
    }

    private static boolean loaded(ServerPlayer owner, Vec3 pos) {
        BlockPos block = BlockPos.containing(pos);
        return !owner.level().isOutsideBuildHeight(block) && owner.level().hasChunkAt(block) && owner.level().getWorldBorder().isWithinBounds(block);
    }
}
