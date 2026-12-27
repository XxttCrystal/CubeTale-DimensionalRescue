package com.xxttcrystal.cube_tale_dimensional_rescue.one36;

import com.xxttcrystal.cube_magic_content.registry.ContentEffects;
import com.xxttcrystal.cube_tale_magic_lib.api.effect.ForcedEffects;
import com.xxttcrystal.cube_tale_magic_lib.api.spell.*;
import com.xxttcrystal.cube_tale_magic_lib.mana.Mana;
import java.util.*;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.portal.DimensionTransition;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.attachment.AttachmentType;

public final class DoorMaker extends One36.Skill {
    private static final Supplier<AttachmentType<Integer>> RANGE = One36.TYPES.register("gate_range",
            () -> AttachmentType.builder(() -> 8).sync((h, p) -> h == p, ByteBufCodecs.VAR_INT).build());
    private static final TargetRule RULE = TargetRule.of(TargetingSpec.position(48),
            SpellIndicator.ring(SpellIndicator.Anchor.TARGET, 1.2F, 0xF0F1A951))
            .withSelector(ctx -> stage(ctx) == 2 ? SpellTarget.NONE : aim(ctx.caster()));

    static final Supplier<Spell> FACTORY = DoorMaker::new;

    private DoorMaker() { super(136, 1.36); }
    @Override public TargetRule targetRule() { return RULE; }
    @Override public boolean sharesCharacterChainWindow(Spell other) { return other instanceof Babel; }
    @Override public SpellTarget previewTarget(LivingEntity caster, int level, int stage) {
        return stage == 2 ? SpellTarget.NONE : aim(caster);
    }

    public static int range(LivingEntity player) { return player.getData(RANGE); }
    static void adjust(ServerPlayer p, int step) {
        p.setData(RANGE, Math.clamp(range(p) + step, 1, 48));
    }

    // Aim at the base of the doorway. A wall hit steps out far enough for a player to emerge.
    public static SpellTarget.PositionTarget aim(LivingEntity p) {
        Vec3 start = p.getEyePosition(), end = start.add(p.getLookAngle().scale(range(p)));
        var hit = p.level().clip(new ClipContext(start, end, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, p));
        if (hit.getType() == HitResult.Type.BLOCK) {
            Direction face = hit.getDirection();
            end = hit.getLocation().relative(face, face == Direction.UP ? .01 : face == Direction.DOWN ? 2.6 : .65);
        }
        return new SpellTarget.PositionTarget(end);
    }

    @Override CastResult check(ServerPlayer p, SpellCastContext ctx) {
        if (ctx.chain() == null) return CastResult.fail(CastFailure.SPELL_REJECTED);
        if (stage(ctx) == 2) return p.isShiftKeyDown() ? reject("preserve") : CastResult.success();
        if (!(ctx.target() instanceof SpellTarget.PositionTarget point)) return CastResult.fail(CastFailure.NO_TARGET);
        var pos = point.pos();
        if (!p.level().getWorldBorder().isWithinBounds(BlockPos.containing(pos)) || p.level().isOutsideBuildHeight(BlockPos.containing(pos))
                || !p.level().noCollision(new AABB(pos.x - .3, pos.y, pos.z - .3, pos.x + .3, pos.y + 1.8, pos.z + .3)))
            return reject("blocked");
        return One36.world(p).gates.near(p.serverLevel(), pos) ? reject("spacing") : CastResult.success();
    }

    @Override public void onResolve(SpellCastContext ctx) {
        var p = (ServerPlayer)ctx.caster();
        var gates = One36.world(p).gates;
        if (stage(ctx) == 2) {
            gates.remove(p);
            p.displayClientMessage(One36.text("closed"), true);
        } else {
            var point = (SpellTarget.PositionTarget)ctx.target();
            gates.open(p, new Gate(p.serverLevel(), point.pos(), p.getYRot()), stage(ctx) == 1);
        }
    }

    private static final class Gate {
        final ServerLevel level;
        final Vec3 base, normal, side;
        final float yaw;
        final Set<UUID> inside = new HashSet<>();
        Map<UUID, Vec3> samples = Map.of();
        final AABB proximity;
        Gate(ServerLevel level, Vec3 base, float yaw) {
            this.level = level;
            this.base = base;
            this.yaw = yaw;
            normal = Vec3.directionFromRotation(0, yaw);
            side = new Vec3(normal.z, 0, -normal.x);
            proximity = AABB.ofSize(base.add(0, 1.5, 0), 16, 19, 16);
        }

        boolean overlaps(LivingEntity e) {
            var box = e.getBoundingBox();
            if (box.maxY <= base.y || box.minY >= base.y + 3) return false;
            double margin = .5 * (Math.abs(normal.x) * box.getXsize() + Math.abs(normal.z) * box.getZsize());
            Vec3 delta = box.getCenter().subtract(base);
            return Math.abs(delta.dot(normal)) <= margin + .24 && Math.abs(delta.dot(side)) <= margin + 1.2;
        }

        // A sprint, knockback or throw can cross the entire slab in one tick. Only use consecutive
        // local samples, never a distant teleport or the entity's previous dimension.
        boolean crossed(LivingEntity entity, Vec3 previous, Vec3 current) {
            if (previous == null || previous.distanceToSqr(current) > 64) return false;
            double from = previous.subtract(base).dot(normal);
            double to = current.subtract(base).dot(normal);
            if (from * to >= 0) return false;
            Vec3 at = previous.lerp(current, from / (from - to)).subtract(base);
            var box = entity.getBoundingBox();
            double radius = .5 * (Math.abs(side.x) * box.getXsize() + Math.abs(side.z) * box.getZsize());
            return at.y + box.getYsize() * .5 > 0 && at.y - box.getYsize() * .5 < 3
                    && Math.abs(at.dot(side)) <= 1.2 + radius;
        }

        Vec3 repulsion(LivingEntity entity) {
            var from = samples.getOrDefault(entity.getUUID(), entity.position());
            double sign = from.subtract(base).dot(normal) > 0 ? 1 : -1;
            return normal.scale(sign * 1.2).add(0, .65, 0);
        }

        void cue(ServerPlayer owner, int index, boolean linked, int life) {
            Scene.send(level, owner, index, base, yaw, linked ? 1 : 0, life);
        }

        void burst() {
            level.sendParticles(ParticleTypes.REVERSE_PORTAL, base.x, base.y + 1.5, base.z, 32, .65, 1, .65, .08);
            level.playSound(null, BlockPos.containing(base), SoundEvents.END_PORTAL_FRAME_FILL, SoundSource.PLAYERS, .8F, .85F);
        }
    }

    private static final class Pair {
        final Gate first;
        Gate second;
        long expires;
        int triggers;

        Pair(Gate first, long expires) { this.first = first; this.expires = expires; }
        void close(ServerPlayer p) {
            first.cue(p, 0, false, 0);
            first.burst();
            if (second != null) {
                second.cue(p, 1, false, 0);
                second.burst();
            }
        }
    }

    static final class Gates {
        private final Map<UUID, Pair> pairs = new HashMap<>();
        private final Map<UUID, Long> travelUntil = new HashMap<>();

        private static boolean near(Gate gate, ServerLevel level, Vec3 point) {
            return gate != null && gate.level == level && gate.base.distanceToSqr(point) <= 25;
        }
        boolean near(ServerLevel level, Vec3 point) {
            for (var pair : pairs.values()) if (near(pair.first, level, point) || near(pair.second, level, point)) return true;
            return false;
        }
        void open(ServerPlayer p, Gate gate, boolean link) {
            long now = p.level().getGameTime();
            var pair = pairs.get(p.getUUID());
            if (link && pair != null && pair.second == null && now < pair.expires) {
                pair.second = gate;
                pair.expires = now + 3600;
                pair.first.cue(p, 0, true, 3600);
                gate.cue(p, 1, true, 3600);
            } else {
                remove(p);
                pairs.put(p.getUUID(), new Pair(gate, now + 1200));
                gate.cue(p, 0, false, 1200);
            }
            gate.burst();
        }

        void remove(ServerPlayer p) {
            var old = pairs.remove(p.getUUID());
            if (old != null) old.close(p);
        }

        void tick(MinecraftServer server) {
            long now = server.overworld().getGameTime();
            travelUntil.values().removeIf(t -> t <= now);
            if (pairs.isEmpty()) return;
            // Damage, death and cross-world transit can synchronously fire other lifecycle events.
            for (var id : List.copyOf(pairs.keySet())) {
                var p = server.getPlayerList().getPlayer(id);
                var pair = pairs.get(id);
                if (pair == null) continue;
                if (p == null) { pairs.remove(id); continue; }
                if (!p.isAlive() || !One36.owner(p) || now >= pair.expires) { remove(p); continue; }
                visit(p, pair, pair.first, pair.second, now);
                if (pair.second != null && pairs.get(id) == pair) visit(p, pair, pair.second, pair.first, now);
            }
        }

        private void visit(ServerPlayer p, Pair pair, Gate gate, Gate exit, long now) {
            if (now % 5 == 0) gate.cue(p, gate == pair.first ? 0 : 1, exit != null, (int)(pair.expires - now));
            var inside = new HashSet<UUID>();
            var samples = new HashMap<UUID, Vec3>();
            for (var e : gate.level.getEntitiesOfClass(LivingEntity.class, gate.proximity, One36::valid)) {
                UUID id = e.getUUID();
                var center = e.getBoundingBox().getCenter();
                samples.put(id, center);
                boolean touching = gate.overlaps(e);
                if (touching) inside.add(id);
                if (gate.inside.contains(id) || !touching && !gate.crossed(e, gate.samples.get(id), center)) continue;
                if (travelUntil.getOrDefault(id, 0L) > now) {
                    repel(e, gate);
                } else if (exit == null) {
                    trap(p, gate, e);
                    if (++pair.triggers >= 10) { remove(p); return; }
                } else {
                    boolean friend = SpellRelations.isAlly(p, e);
                    double cost = travelCost(e, friend, gate.level != exit.level);
                    if (Mana.get(p) + 1e-9 < cost) {
                        trap(p, gate, e);
                        continue;
                    }
                    LivingEntity moved = travel(e, exit);
                    if (moved == null) { repel(e, gate); continue; }
                    Mana.consume(p, cost);
                    samples.remove(id);
                    travelUntil.put(id, now + 100);
                    // The arrival itself is not a second entry. Rearm only once the body has left the exit.
                    exit.inside.add(id);
                    if (!friend) ForcedEffects.apply(moved, new MobEffectInstance(ContentEffects.STUN, 100), p);
                }
            }
            gate.samples = samples;
            gate.inside.clear();
            gate.inside.addAll(inside);
        }

        private static void trap(ServerPlayer p, Gate gate, LivingEntity e) {
            if (Mana.consume(p, 20)) e.hurt(e.damageSources().indirectMagic(p, p), 15);
            repel(e, gate);
        }
        private static void repel(LivingEntity e, Gate gate) {
            e.setDeltaMovement(gate.repulsion(e));
            e.hurtMarked = true;
            gate.level.sendParticles(ParticleTypes.CRIT, e.getX(), e.getY(.5), e.getZ(), 12, .3, .5, .3, .15);
        }

        private static LivingEntity travel(LivingEntity e, Gate exit) {
            Vec3 at = exit.base;
            if (e.level() != exit.level && !e.canChangeDimensions(e.level(), exit.level)) return null;
            exit.level.getChunkAt(BlockPos.containing(at));
            var bounds = e.getBoundingBox().move(at.subtract(e.position()));
            if (!exit.level.getWorldBorder().isWithinBounds(bounds) || exit.level.getBlockCollisions(e, bounds).iterator().hasNext())
                return null;
            Vec3 speed = e instanceof ServerPlayer && e.getKnownMovement().lengthSqr() > 1e-8 ? e.getKnownMovement() : e.getDeltaMovement();
            LivingEntity moved;
            if (exit.level == e.level()) {
                e.teleportTo(at.x, at.y, at.z);
                moved = e;
            } else {
                var result = e.changeDimension(new DimensionTransition(exit.level, at, speed, e.getYRot(), e.getXRot(),
                        DimensionTransition.PLACE_PORTAL_TICKET));
                if (!(result instanceof LivingEntity changed) || result.level() != exit.level) return null;
                moved = changed;
            }
            moved.setDeltaMovement(speed);
            moved.hurtMarked = true;
            exit.level.playSound(null, BlockPos.containing(at), SoundEvents.ENDERMAN_TELEPORT, SoundSource.PLAYERS, .7F, .85F);
            return moved;
        }
    }

    public static double travelCost(LivingEntity target, boolean friend, boolean crossDimension) {
        double base = friend ? 20 : Math.max(50, 800D * target.getHealth() / Math.sqrt(2000D * target.getMaxHealth()));
        return base * (crossDimension ? 5 : 1);
    }
}
