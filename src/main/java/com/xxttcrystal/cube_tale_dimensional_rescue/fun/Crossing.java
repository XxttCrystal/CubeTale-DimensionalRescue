package com.xxttcrystal.cube_tale_dimensional_rescue.fun;

import com.xxttcrystal.cube_magic_content.registry.ContentEffects;
import com.xxttcrystal.cube_tale_dimensional_rescue.ice.IceCombat;
import com.xxttcrystal.cube_tale_magic_lib.api.effect.ForcedEffects;
import com.xxttcrystal.cube_tale_magic_lib.api.spell.SpellMovement;
import java.util.*;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.*;

public final class Crossing {
    final Vec3 start;
    final Map<UUID,Vec3> passengers = new HashMap<>();

    private static Set<LivingEntity> riders(LivingEntity p) {
        Vec3 start = p.position();
        var candidates = p.level().getEntitiesOfClass(LivingEntity.class,p.getBoundingBox().inflate(3),
                e -> e.distanceToSqr(start)<=9 && (IceCombat.ally(p,e) || ReaperFx.enemy(p,e)));
        candidates.sort(Comparator.<LivingEntity>comparingInt(e -> IceCombat.ally(p,e)?0:1).thenComparingDouble(p::distanceToSqr));
        var riding = new LinkedHashSet<LivingEntity>();
        int capacity=5;
        for (var e : candidates) {
            int units = e instanceof Player ? 1 : (int)Math.ceil(e.getMaxHealth()/1000d);
            if (SoulLink.extracted(e)) units = Math.min(5,units);
            if (units>capacity) continue;
            capacity -= units;
            riding.add(e);
            if (capacity==0) break;
        }
        return riding;
    }

    /** Client preview and authoritative release use the same collision shapes and rider priorities. */
    public static Vec3 landing(LivingEntity caster) {
        return destination(caster,caster.getViewVector(1),riders(caster));
    }

    private static Vec3 destination(LivingEntity p, Vec3 aim, Set<LivingEntity> riding) {
        var path = SpellMovement.traceToSurface(p,aim,24);
        return SpellMovement.stopBeforeEntities(p,path,other -> other.isAlive() && !other.isSpectator()
                && other.isPickable() && !riding.contains(other) && !(other instanceof Shade)).end();
    }

    Crossing(ServerPlayer p,Vec3 aim) {
        start = p.position();
        var riding = riders(p);
        var end = destination(p,aim,riding);
        for (var e : riding) if (e instanceof Player) passengers.put(e.getUUID(),e.position());
        ReaperCue.send(p,ReaperCue.Kind.CROSS,start,end,0);
        ReaperFx.move(p,end);
        for (var e : riding) {
            e.stopRiding();
            Vec3 at = end.add(e.position().subtract(start));
            if (!safe(e,at)) at = end;
            ReaperFx.move(e,at);
            if (ReaperFx.enemy(p,e)) SoulLink.carried(e);
        }
        p.addEffect(new MobEffectInstance(MobEffects.DAMAGE_BOOST,400,2));
        p.addEffect(new MobEffectInstance(MobEffects.DIG_SPEED,400,4));
        ReaperFx.sound(p,end,net.minecraft.sounds.SoundEvents.SOUL_ESCAPE.value(),.8f);
        for (var e : p.level().getEntitiesOfClass(LivingEntity.class,p.getBoundingBox().inflate(4),
                mob -> mob.distanceToSqr(end)<=16 && ReaperFx.damageTarget(p,mob))) {
            ReaperFx.dark(p,e,2.6);
            if (e.isAlive()) ForcedEffects.apply(e,new MobEffectInstance(ContentEffects.STUN,40),p);
        }
    }

    static boolean safe(LivingEntity e,Vec3 pos) {
        var box = e.getBoundingBox().move(pos.subtract(e.position())).deflate(1.0e-5);
        return e.level().getWorldBorder().isWithinBounds(box) && !e.level().isOutsideBuildHeight(net.minecraft.core.BlockPos.containing(pos))
                && !e.level().getBlockCollisions(e,box).iterator().hasNext();
    }
    void back(ServerPlayer p) {
        if (safe(p,start)) {
            ReaperCue.send(p,ReaperCue.Kind.BACK,p.position(),start,0);
            ReaperFx.move(p,start);
        }
        if (!p.isShiftKeyDown()) passengers.forEach((uuid,at) -> {
            var player = p.serverLevel().getPlayerByUUID(uuid);
            if (player!=null && player.isAlive() && !player.isSpectator() && safe(player,at)) ReaperFx.move(player,at);
        });
        ReaperFx.sound(p,start,net.minecraft.sounds.SoundEvents.SOUL_ESCAPE.value(),.8f);
    }
}
