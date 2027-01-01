package com.xxttcrystal.cube_tale_dimensional_rescue.fun;

import com.xxttcrystal.cube_tale_dimensional_rescue.ice.IceCombat;
import com.xxttcrystal.cube_tale_magic_lib.api.attribute.AttributeMath;
import com.xxttcrystal.cube_tale_magic_lib.api.combat.OffensiveSnapshot;
import com.xxttcrystal.cube_tale_magic_lib.api.damage.*;
import com.xxttcrystal.cube_tale_magic_lib.api.spell.SpellDamage;
import com.xxttcrystal.cube_tale_magic_lib.registry.*;
import com.xxttcrystal.cube_tale_magic_lib.api.damage.DamageTransformEvent.SecondaryDamage;
import java.util.List;
import java.util.Map;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import net.minecraft.server.level.*;
import net.minecraft.sounds.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.phys.Vec3;

final class ReaperFx {
    private ReaperFx() {}
    static boolean enemy(LivingEntity p, Entity e) {
        return !(e instanceof Shade) && IceCombat.enemy(p,e);
    }
    // Souls can be struck without becoming transport, pull or lock candidates.
    static boolean damageTarget(LivingEntity p, Entity e) {
        if (!(e instanceof Shade shade)) return IceCombat.enemy(p,e);
        return shade.isAlive() && (shade.kind()==Shade.SOUL ||
                shade.kind()==Shade.BODY && IceCombat.enemy(p,shade.creator()));
    }
    static double attack(LivingEntity p) { return p.getAttributeValue(Attributes.ATTACK_DAMAGE); }
    static double power(LivingEntity p) { return ModAttributes.value(p,"spell_power") * ModAttributes.value(p,"dark_power"); }

    static boolean dark(ServerPlayer p, LivingEntity target, double ratio) {
        return hit(p,target,attack(p)*ratio*power(p),false);
    }
    static SecondaryDamage component(ServerPlayer p, double amount, boolean exact) {
        var source = exact ? DamageHelper.source(p.level(),ModDamageTypes.TRUE,null,p,p,null,
                new OffensiveSnapshot(p.getUUID(),Map.of())) : DamageHelper.source(p.level(),ModDamageTypes.DARK,null,p,p,null);
        return new SecondaryDamage(source,AttributeMath.amount(amount));
    }
    static boolean hit(ServerPlayer p, LivingEntity target, double amount, boolean exact) {
        return hit(p,target,amount,exact,List.of());
    }
    static boolean hit(ServerPlayer p, LivingEntity target, double amount, boolean exact, List<SecondaryDamage> extra) {
        if (!target.isAlive() || p.level()!=target.level()) return false;
        if (!(amount>0) && extra.isEmpty()) return false;
        var first = amount>0 ? component(p,amount,exact) : extra.getFirst();
        return SpellDamage.hurt(target,first.source(),first.amount(),
                amount>0 ? extra : extra.subList(1,extra.size()),SpellDamage.Invulnerability.RESPECT);
    }

    static boolean execute(ServerPlayer p, LivingEntity target) {
        if (!target.isAlive() || target.isSpectator() || target instanceof ServerPlayer s && s.isCreative()) return false;
        var killer = target==p ? null : p;
        var source = new ClassifiedDamageSource(target.damageSources().genericKill().typeHolder(),killer,killer,null,null) {
            @Override public boolean bypassesDodge() { return true; }
        };
        // A forced execution has no meaningful larger-hit delta. A battle debt is self-inflicted.
        if (target != p && target.invulnerableTime > 10) return false;
        target.hurt(source,Float.MAX_VALUE);
        return !target.isAlive();
    }

    static void move(LivingEntity e, Vec3 to) {
        if (e instanceof ServerPlayer player) player.connection.teleport(to.x,to.y,to.z,e.getYRot(),e.getXRot());
        else e.teleportTo(to.x,to.y,to.z);
        e.fallDistance = 0;
    }
    static void motion(LivingEntity e, Vec3 v) {
        e.setDeltaMovement(v);
        e.hasImpulse = true;
        if (e instanceof ServerPlayer player) player.connection.send(new ClientboundSetEntityMotionPacket(player));
    }
    static void sound(ServerPlayer p,Vec3 at,SoundEvent sound,float pitch) {
        p.serverLevel().playSound(null,at.x,at.y,at.z,sound,SoundSource.PLAYERS,.85f,pitch);
    }
    static void bloom(ServerPlayer p,ReaperCue.Kind kind,Vec3 at) {
        ReaperCue.at(p,kind,at);
        sound(p,at,SoundEvents.SOUL_ESCAPE.value(),.8f);
    }

    static void arc(ServerPlayer p,ReaperCue.Kind kind,Vec3 from,Vec3 to,int index) {
        ReaperCue.send(p,kind,from,to,index);
        sound(p,to,SoundEvents.PLAYER_ATTACK_SWEEP,.65f);
    }
}
