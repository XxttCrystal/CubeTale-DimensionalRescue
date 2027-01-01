package com.xxttcrystal.cube_tale_dimensional_rescue.fun;

import com.xxttcrystal.cube_tale_magic_lib.api.damage.DamageTransformEvent.SecondaryDamage;
import com.xxttcrystal.cube_tale_magic_lib.api.spell.CastEndReason;
import com.xxttcrystal.cube_tale_magic_lib.spell.SpellPipeline;
import com.xxttcrystal.cube_tale_dimensional_rescue.item.RescueItems;
import java.util.*;
import net.minecraft.world.InteractionHand;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.*;

final class Reflection {
    final LivingEntity target;
    final Shade image;
    private final long born;
    private final Map<UUID,Combo> streaks = new HashMap<>();
    private record Combo(long time, int steps) {}
    private Vec3 pivot;
    private boolean frozen;
    private int lastPulse;

    Reflection(ServerPlayer p,LivingEntity target) {
        this.target = target;
        born = Fun10156.now(p);
        pivot = target.position();
        image = Shade.spawn(p,Shade.MIRROR,other(p),1);
        // Give the reveal its own attachment point. Body release has no image ID.
        ReaperCue.send(p,ReaperCue.Kind.RELEASE,image.position(),image.position(),image.getId());
        ReaperFx.sound(p,image.position(),net.minecraft.sounds.SoundEvents.SOUL_ESCAPE.value(),.8f);
        ReaperCue.send(p,ReaperCue.Kind.MIRROR,p.position(),image.position(),image.getId());
    }
    private Vec3 other(ServerPlayer p) { return pivot.scale(2).subtract(p.position()); }
    private void align(ServerPlayer p) {
        if (!frozen) {
            if (target.level()==p.level()) pivot = target.position();
            frozen = !target.isAlive() || target.level()!=p.level();
        }
        Vec3 at = other(p);
        image.moveTo(at.x,at.y,at.z,p.getYRot()+180,-p.getXRot());
        image.setYBodyRot(p.getYRot()+180);
        image.setYHeadRot(p.getYRot()+180);
    }
    private List<LivingEntity> touched(ServerPlayer p,Vec3 from,Vec3 to) {
        return p.level().getEntitiesOfClass(LivingEntity.class,new AABB(from,to).inflate(.35), e -> {
            if (!ReaperFx.damageTarget(p,e)) return false;
            AABB box = e.getBoundingBox().inflate(.15);
            return box.contains(from) || box.contains(to) || box.clip(from,to).isPresent();
        });
    }
    void tick(ServerPlayer p) {
        long now = Fun10156.now(p);
        long age = now-born;
        if (!image.isAlive() || age>160) { stop(p); return; }
        align(p);
        Vec3 a = p.position().add(0,.94,0), b = image.position().add(0,.94,0);
        if (age%5==0) ReaperCue.send(p,ReaperCue.Kind.MIRROR,p.position(),image.position(),image.getId());
        if (age/10 > lastPulse) {
            lastPulse = (int)(age/10);
            streaks.values().removeIf(combo -> now-combo.time()>=40);
            // The locked victim may appear first in the query. Collect all executions before
            // applying its one pulse, so neither insertion order nor another blade consumes the hit.
            var transfers = new ArrayList<SecondaryDamage>();
            boolean onLine = false;
            for (var e : touched(p,a,b)) {
                if (e == target) { onLine = true; continue; }
                if (!(e instanceof Shade) && e.getHealth() < ReaperFx.attack(p)*3) {
                    float stolen = e.getHealth();
                    if (ReaperFx.execute(p,e)) {
                        ReaperCue.send(p,ReaperCue.Kind.EXECUTE,e.position(),pivot,0);
                        if (!frozen) transfers.add(ReaperFx.component(p,stolen,true));
                    }
                    continue;
                }
                pulse(p,e,now,List.of());
            }
            if (!frozen && ReaperFx.enemy(p,target)) {
                if (onLine) pulse(p,target,now,transfers);
                else if (!transfers.isEmpty()) ReaperFx.hit(p,target,0,true,transfers);
            }
        }
        if (age>=160) stop(p);
    }
    private void pulse(ServerPlayer p, LivingEntity e, long now, List<SecondaryDamage> transfers) {
        Combo old = streaks.get(e.getUUID());
        int steps = old == null ? 0 : Math.min(5,old.steps()+1);
        double amount = ReaperFx.attack(p)*(.6+.2*steps)*ReaperFx.power(p);
        if (ReaperFx.hit(p,e,amount,false,transfers)) streaks.put(e.getUUID(),new Combo(now,steps));
    }
    private void stop(ServerPlayer p) {
        close();
        p.getData(Fun10156.LIVE).mirror = null;
        SpellPipeline.cancelCharacterChain(p,ReaperSkills.SWAP,CastEndReason.INTERRUPTED_CONDITION);
    }
    boolean canSwap(ServerPlayer p) {
        align(p);
        return Crossing.safe(p,other(p));
    }
    void swap(ServerPlayer p) {
        align(p);
        var a = p.position().add(0,.9,0);
        var end = other(p);
        if (!Crossing.safe(p,end)) return;
        var crossed = touched(p,a,end.add(0,.9,0));
        ReaperFx.move(p,end);
        align(p);
        ReaperCue.send(p,ReaperCue.Kind.SWAP,a.add(0,-.9,0),end,0);
        ReaperFx.sound(p,end,net.minecraft.sounds.SoundEvents.SOUL_ESCAPE.value(),.8f);
        for (var e : crossed) ReaperFx.dark(p,e,2.5);
    }
    void reap(ServerPlayer p) {
        align(p);
        if (p.getMainHandItem().is(RescueItems.ECLIPSE_SCYTHE)) p.swing(InteractionHand.MAIN_HAND,true);
        for (var from : List.of(p.position(),image.position())) {
            ReaperFx.arc(p,ReaperCue.Kind.REAP,from,pivot,from.equals(p.position()) ? 0 : 1);
        }
        if (!frozen && ReaperFx.enemy(p,target)) {
            double cut = ReaperFx.attack(p)*4*ReaperFx.power(p);
            ReaperFx.hit(p,target,cut,false,List.of(ReaperFx.component(p,cut,false)));
        }
        close();
    }
    void close() { image.discard(); streaks.clear(); }
}
