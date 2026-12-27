package com.xxttcrystal.cube_tale_dimensional_rescue.one36;

import com.xxttcrystal.cube_magic_content.registry.ContentEffects;
import com.xxttcrystal.cube_tale_magic_lib.api.spell.*;
import com.xxttcrystal.cube_tale_magic_lib.mana.Mana;
import java.util.*;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.AttackEntityEvent;

import com.xxttcrystal.cube_tale_dimensional_rescue.DimensionalRescue;

public final class Edicts extends One36.Skill {
    public enum Rule {
        JUMP, CROWD, ALONE, STILL, SPEED, REVERSE, HIGH, EXIT, NOISE, GROUND;
        public int bit() { return 1 << ordinal(); }
        public Component nameText() { return One36.text("rule." + name().toLowerCase(Locale.ROOT)); }
    }

    private static final Supplier<AttachmentType<Long>> DISARM = One36.TYPES.register("edict_disarm",
            () -> AttachmentType.builder(() -> 0L).sync(ByteBufCodecs.VAR_LONG).build());
    private static final TargetingSpec ENTITY = TargetingSpec.entity(36).withAimAssist(0);
    private static final TargetingSpec POINT = TargetingSpec.position(36);
    private static final TargetRule RULE = TargetRule.of(POINT, SpellIndicator.sphere(SpellIndicator.Anchor.TARGET, 16, 0x96FAD169))
            .withSelector(ctx -> aim(ctx.caster()));
    private static final ResourceLocation FORWARD = DimensionalRescue.id("edict_forward");
    private static final AttributeModifier SPEED_UP = new AttributeModifier(FORWARD, .5, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);

    Edicts() { super(136, 136); }

    private static SpellTarget aim(LivingEntity caster) {
        var hit = TargetSelector.acquire(caster, ENTITY);
        return hit instanceof SpellTarget.EntityTarget ? hit : TargetSelector.acquire(caster, POINT);
    }
    @Override public TargetRule targetRule() { return RULE; }
    @Override public SpellTarget previewTarget(LivingEntity caster, int level, int stage) { return aim(caster); }
    @Override public void onResolve(SpellCastContext ctx) {
        var p = (ServerPlayer)ctx.caster();
        int mask = 0;
        while (Integer.bitCount(mask) < 3) mask |= 1 << p.getRandom().nextInt(Rule.values().length);
        var target = ctx.targetEntity() instanceof LivingEntity living ? living : null;
        Vec3 point = ctx.target().position(ctx.level()).orElse(p.position());
        One36.world(p).areas.begin(p, target, point, mask);
    }

    public static boolean disarmed(LivingEntity attacker) {
        Long until = attacker.getExistingDataOrNull(DISARM);
        return until != null && until > attacker.level().getGameTime();
    }

    static void register() {
        NeoForge.EVENT_BUS.addListener((AttackEntityEvent event) -> {
            var player = event.getEntity();
            if (disarmed(player)) event.setCanceled(true);
            else if (!player.level().isClientSide) attack(player);
        });
        // A mob has no player input event. Count only its direct normal hit, never projectiles or secondary spell hits.
        NeoForge.EVENT_BUS.addListener((LivingIncomingDamageEvent event) -> {
            var source = event.getSource();
            if (source.getDirectEntity() instanceof LivingEntity mob && !(mob instanceof Player)
                    && (source.is(DamageTypes.MOB_ATTACK) || source.is(DamageTypes.MOB_ATTACK_NO_AGGRO))) {
                if (disarmed(mob)) event.setCanceled(true);
                else attack(mob);
            }
        });
    }
    private static void attack(LivingEntity actor) {
        var world = One36.existing(actor.getServer());
        if (world == null) return;
        for (var area : world.areas.live) if (area.has(Rule.NOISE) && area.contains(actor)) area.attack(actor);
    }

    static final class Areas {
        private final List<Area> live = new ArrayList<>();
        private final Set<LivingEntity> boosted = new HashSet<>();
        void begin(ServerPlayer p, LivingEntity target, Vec3 at, int mask) {
            var area = new Area(p, target, at, mask);
            live.add(area);
            area.update(boosted);
            area.level.playSound(null, BlockPos.containing(at), SoundEvents.BELL_RESONATE, SoundSource.PLAYERS, 1, .83F);
        }
        void remove(ServerPlayer owner) {
            live.removeIf(a -> {
                if (a.owner != owner) return false;
                a.close(false);
                return true;
            });
            if (live.isEmpty()) resetBoosts(Set.of());
        }
        void tick(MinecraftServer server) {
            if (live.isEmpty()) return;
            var fast = new HashSet<LivingEntity>();
            var it = live.iterator();
            while (it.hasNext()) {
                var a = it.next();
                boolean ended = server.overworld().getGameTime() >= a.start + 400;
                if (ended || !One36.owner(a.owner) || !a.owner.isAlive()) {
                    it.remove();
                    a.close(ended);
                } else if (a.level.getGameTime() != a.start) a.update(fast);
                else fast.addAll(boosted);
            }
            resetBoosts(fast);
        }
        private void resetBoosts(Set<LivingEntity> fast) {
            for (var entity : boosted) if (!fast.contains(entity)) {
                var attribute = entity.getAttribute(Attributes.MOVEMENT_SPEED);
                if (attribute != null) attribute.removeModifier(FORWARD);
            }
            for (var entity : fast) {
                var attribute = entity.getAttribute(Attributes.MOVEMENT_SPEED);
                if (attribute != null && !attribute.hasModifier(FORWARD)) attribute.addTransientModifier(SPEED_UP);
            }
            boosted.clear();
            boosted.addAll(fast);
        }
    }

    private static final class Member {
        Vec3 anchor, last;
        long since;
        boolean inside, punished;
        final ArrayDeque<Long> attacks = new ArrayDeque<>();
    }

    private static final class Area {
        final ServerPlayer owner;
        final LivingEntity follow;
        final ServerLevel level;
        final Map<UUID, Member> members = new HashMap<>();
        final int rules;
        final long start;
        final float yaw;
        final Vec3 forward;
        Vec3 center;

        Area(ServerPlayer p, LivingEntity target, Vec3 at, int mask) {
            owner = p;
            follow = target;
            level = p.serverLevel();
            center = at;
            rules = mask;
            start = level.getGameTime();
            yaw = p.getYRot();
            forward = Vec3.directionFromRotation(0, yaw);
        }
        boolean has(Rule rule) { return (rules & rule.bit()) != 0; }
        boolean contains(LivingEntity e) {
            return One36.valid(e) && e.level() == level && e.position().distanceToSqr(center) <= 256;
        }
        void attack(LivingEntity actor) {
            long now = level.getGameTime();
            var member = members.computeIfAbsent(actor.getUUID(), k -> new Member());
            while (!member.attacks.isEmpty() && now - member.attacks.getFirst() >= 100) member.attacks.removeFirst();
            member.attacks.addLast(now);
            if (member.attacks.size() < 3) return;
            member.attacks.clear();
            member.punished = true;
            actor.setData(DISARM, now + 40);
            if (actor instanceof ServerPlayer player) player.displayClientMessage(One36.text("disarm"), true);
        }

        void update(Set<LivingEntity> fast) {
            long now = level.getGameTime(), age = now - start;
            if (follow != null && follow.isAlive() && follow.level() == level) center = follow.getBoundingBox().getCenter();
            if (age % 4 == 0) Scene.send(level, owner, 2, center, yaw, rules, 400 - (int)age);
            // 1.36 s = 136/5 ticks. Use the absolute phase so the rounding never accumulates.
            boolean pulse = age > 0 && age * 5 / 136 != (age - 1) * 5 / 136;
            Set<UUID> present = new HashSet<>();
            for (var e : level.getEntitiesOfClass(LivingEntity.class, AABB.ofSize(center, 32.1, 32.1, 32.1), this::contains)) {
                present.add(e.getUUID());
                var member = members.computeIfAbsent(e.getUUID(), k -> new Member());
                Vec3 here = e.position();
                if (!member.inside) {
                    member.anchor = here;
                    member.since = now;
                    member.last = here;
                    member.inside = true;
                }
                Vec3 movement = here.subtract(member.last);
                member.last = here;
                if (movement.lengthSqr() < 1e-9) movement = e.getKnownMovement();
                Vec3 velocity = e.getKnownMovement();
                if (velocity.lengthSqr() < 1e-9) velocity = e.getDeltaMovement();
                Vec3 before = velocity;
                boolean penalty = false;
                if (has(Rule.JUMP) && !e.onGround()) {
                    velocity = velocity.add(0, -.26, 0);
                    penalty = true;
                }
                if (has(Rule.CROWD) || has(Rule.ALONE)) {
                    boolean alone = true;
                    for (var other : level.getEntitiesOfClass(LivingEntity.class, e.getBoundingBox().inflate(5),
                            other -> other != e && One36.valid(other) && other.distanceToSqr(e) <= 25)) {
                        alone = false;
                        if (has(Rule.CROWD) && contains(other) && other.distanceToSqr(e) < 4) {
                            Vec3 away = here.subtract(other.position()).multiply(1, 0, 1).normalize();
                            if (away.lengthSqr() < .1) away = new Vec3(other.getId() < e.getId() ? 1 : -1, 0, 0);
                            velocity = velocity.add(away.scale(.22));
                            penalty = true;
                        }
                    }
                    if (has(Rule.ALONE) && alone) {
                        debuff(e, 4, 2);
                        penalty = true;
                    }
                }
                if (has(Rule.STILL)) {
                    if (here.distanceToSqr(member.anchor) > 4) {
                        member.anchor = here;
                        member.since = now;
                    } else if (now - member.since >= 40) {
                        e.addEffect(new MobEffectInstance(ContentEffects.STUN, 60), owner);
                        member.since = now + 60;
                        penalty = true;
                    }
                }
                if (has(Rule.REVERSE)) {
                    double speed = movement.dot(forward);
                    if (speed > .002) fast.add(e);
                    else if (speed < -.002) {
                        velocity = velocity.add(forward.scale(Math.min(-speed + .12, 1.2)));
                        penalty = true;
                    }
                }
                if (has(Rule.HIGH) && here.y - center.y > 3) {
                    velocity = velocity.add(0, -.35, 0);
                    debuff(e, 0, 0);
                    penalty = true;
                }
                boolean overspeed = has(Rule.SPEED) && movement.horizontalDistanceSqr() > .36;
                if (overspeed) {
                    velocity = new Vec3(0, velocity.y, 0);
                    e.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 40, 2), owner);
                    penalty = true;
                }
                if (has(Rule.EXIT) && here.add(velocity).distanceToSqr(center) > 256) {
                    velocity = here.vectorTo(center).normalize().scale(.85);
                    penalty = true;
                }
                if (has(Rule.GROUND) && pulse && e.onGround()) {
                    velocity = new Vec3(velocity.x, .92, velocity.z);
                    penalty = true;
                }
                if (overspeed || !velocity.equals(before)) push(e, velocity);
                member.punished |= penalty;
            }
            for (var entry : members.entrySet()) {
                var m = entry.getValue();
                if (!m.inside || present.contains(entry.getKey())) continue;
                m.inside = false;
                if (has(Rule.EXIT) && level.getEntity(entry.getKey()) instanceof LivingEntity e && One36.valid(e)) {
                    push(e, center.subtract(e.position()).normalize().scale(1.05));
                    m.punished = true;
                }
            }
        }

        private void debuff(LivingEntity e, int slow, int weak) {
            e.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 12, slow, false, false, true), owner);
            e.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 12, weak, false, false, true), owner);
        }
        private static void push(LivingEntity e, Vec3 force) {
            e.setDeltaMovement(force);
            e.hurtMarked = true;
        }
        void close(boolean reward) {
            Scene.send(level, owner, 2, center, yaw, rules, 0);
            if (!reward) return;
            for (var entry : members.entrySet()) {
                if (entry.getValue().punished) continue;
                var p = level.getServer().getPlayerList().getPlayer(entry.getKey());
                if (p == null) continue;
                Mana.set(p, Mana.max(p));
                var apple = new ItemStack(Items.ENCHANTED_GOLDEN_APPLE);
                if (!p.addItem(apple)) p.drop(apple, false);
                p.displayClientMessage(One36.text("reward"), true);
            }
        }
    }
}
