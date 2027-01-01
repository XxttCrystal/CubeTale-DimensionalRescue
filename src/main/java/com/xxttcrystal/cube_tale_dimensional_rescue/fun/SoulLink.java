package com.xxttcrystal.cube_tale_dimensional_rescue.fun;

import com.xxttcrystal.cube_magic_content.registry.ContentEffects;
import com.xxttcrystal.cube_tale_dimensional_rescue.api.Characters;
import com.xxttcrystal.cube_tale_dimensional_rescue.character.BlackDragonBoss;
import com.xxttcrystal.cube_tale_magic_lib.api.damage.*;
import com.xxttcrystal.cube_tale_magic_lib.api.effect.ForcedEffects;
import com.xxttcrystal.cube_tale_magic_lib.api.spell.SpellRelations;
import com.xxttcrystal.cube_tale_magic_lib.api.spell.SpellMovement;
import java.util.*;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.*;

final class SoulLink {
    final ServerPlayer caster;
    final LivingEntity target;
    final Shade soul;
    private final long born;
    private final Set<LivingEntity> slow = new HashSet<>();
    private final AttributeModifier drag;
    private int decay;
    private boolean closed;

    SoulLink(ServerPlayer p, LivingEntity target) {
        this.caster = p;
        this.target = target;
        born = Fun10156.now(p);
        boolean hero = target instanceof Player player && Characters.selectedId(player)
                .filter(key -> !key.equals(Characters.EMPTY) && !key.equals(BlackDragonBoss.ID)).isPresent();
        soul = Shade.spawn(p,Shade.SOUL,target.position(),hero ? 20 : Math.min(1000,.2 * target.getMaxHealth()));
        soul.link(target);
        drag = new AttributeModifier(com.xxttcrystal.cube_tale_dimensional_rescue.DimensionalRescue.id("tether_"+soul.getUUID()),
                -.3,AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
        ReaperFx.bloom(p,ReaperCue.Kind.EXTRACT,soul.position());
        ReaperCue.send(p,ReaperCue.Kind.SOUL,soul.position(),target.position(),target.getId());
    }
    private boolean valid() { return !closed && soul.isAlive() && target.isAlive() && caster.level()==target.level(); }
    private static SoulLink link(Player p) {
        var life = p.getExistingDataOrNull(Fun10156.LIVE);
        return life == null || life.link==null || !life.link.valid() ? null : life.link;
    }
    static boolean extracted(LivingEntity e) {
        if (e.level().isClientSide) return !e.level().getEntitiesOfClass(Shade.class,
                e.getBoundingBox().inflate(10), shade -> shade.isAlive() && shade.linkedTo(e)).isEmpty();
        for (Player member : e.level().players()) {
            var link = link(member);
            if (link != null && link.target==e) return true;
        }
        return false;
    }
    static void carried(LivingEntity e) {
        for (Player member : e.level().players()) {
            var link = link(member);
            if (link != null && link.target==e && e.distanceToSqr(link.soul)>100) link.breakFree(true);
        }
    }
    static void transform(DamageTransformEvent e) {
        var source = e.getSource();
        if (DamageClassification.usesForcedDamageRules(source)) return;
        boolean fixed = DamageClassification.usesTrueDamageRules(source);
        var attacker = source.getEntity();
        LivingEntity victim = e.getEntity();
        if (!fixed && attacker instanceof Player p) {
            var link = link(p);
            if (link != null && link.target == victim) e.setDamage(source,e.getAmount()*1.3f);
        }
        if (!fixed && victim instanceof Player p) {
            var link = link(p);
            if (link != null && link.target == attacker) e.setDamage(source,e.getAmount()*.7f);
        }
        if (victim instanceof Shade actor && actor.kind()==Shade.SOUL && attacker != null) {
            for (Player member : actor.level().players()) {
                var link = link(member);
                if (link == null || link.soul != actor) continue;
                if (attacker == link.target) e.setDamage(source,e.getAmount()*2);
                if (SpellRelations.isAlly(member,attacker)) {
                    float before = actor.getHealth();
                    e.afterDamage(ok -> {
                        if (ok && link.target.isAlive()) ReaperFx.hit(link.caster,link.target,before-actor.getHealth(),true);
                    });
                }
                break;
            }
        }
    }
    boolean tick(ServerPlayer p) {
        if (!valid()) { close(); return false; }
        long age = Fun10156.now(p)-born;
        if (age>=400) { close(); return false; }
        if (age / 20 > decay) {
            int pulses = (int)(age / 20)-decay;
            decay += pulses;
            soul.setHealth(soul.getHealth() - soul.getMaxHealth() * .05f * pulses);
            if (!soul.isAlive()) { close(); return false; }
        }
        if (target.distanceToSqr(soul)>100) { breakFree(false); return false; }
        var center = soul.position();
        if (age%6==0) ReaperCue.send(p,ReaperCue.Kind.SOUL,center,target.position(),target.getId());
        slow.removeIf(e -> {
            if (e.level()==p.level() && ReaperFx.enemy(p,e) && e.distanceToSqr(center)<=100) return false;
            if (e.getAttribute(Attributes.MOVEMENT_SPEED)!=null) e.getAttribute(Attributes.MOVEMENT_SPEED).removeModifier(drag.id());
            return true;
        });
        for (var e : p.level().getEntitiesOfClass(LivingEntity.class,new AABB(center,center).inflate(10),
                mob -> mob.distanceToSqr(center)<=100 && ReaperFx.enemy(p,mob))) {
            var speed = e.getAttribute(Attributes.MOVEMENT_SPEED);
            if (speed!=null && slow.add(e)) speed.addTransientModifier(drag);
            Vec3 diff = center.subtract(e.position());
            double scale = 1 - Math.clamp(e.getAttributeValue(Attributes.KNOCKBACK_RESISTANCE),0,1);
            if (diff.lengthSqr()>.35 && scale>0) {
                Vec3 toward = diff.normalize();
                double impulse = Math.min(.07,Math.max(0,.34-e.getDeltaMovement().dot(toward))) * scale;
                if (impulse>0) ReaperFx.motion(e,e.getDeltaMovement().add(toward.scale(impulse)));
            }
        }
        return true;
    }
    private void breakFree(boolean transported) {
        double damage = soul.getHealth()*.25;
        var start = target.position();
        var middle = start.lerp(soul.position(),.5);
        boolean pull = !transported && target.distanceToSqr(soul)<=576;
        close();
        if (pull) {
            var delta = middle.subtract(start);
            ReaperFx.move(target,SpellMovement.trace(target,delta,delta.length()).end());
        }
        if (!transported) ForcedEffects.apply(target,new MobEffectInstance(ContentEffects.STUN,60),caster);
        ReaperFx.hit(caster,target,damage,true);
        ReaperCue.send(caster,ReaperCue.Kind.BREAK,soul.position(),target.position(),0);
        ReaperFx.sound(caster,target.position(),net.minecraft.sounds.SoundEvents.SOUL_ESCAPE.value(),.8f);
    }
    void close() {
        if (closed) return;
        closed = true;
        for (var e : slow) e.getAttribute(Attributes.MOVEMENT_SPEED).removeModifier(drag.id());
        slow.clear();
        soul.discard();
    }
}
