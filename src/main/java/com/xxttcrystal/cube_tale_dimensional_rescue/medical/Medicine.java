package com.xxttcrystal.cube_tale_dimensional_rescue.medical;

import com.xxttcrystal.cube_tale_dimensional_rescue.DimensionalRescue;
import com.xxttcrystal.cube_tale_dimensional_rescue.character.*;
import com.xxttcrystal.cube_tale_magic_lib.api.effect.PlayerRescue;
import com.xxttcrystal.cube_tale_magic_lib.api.spell.*;
import com.xxttcrystal.cube_tale_magic_lib.api.vitality.Vitality;
import com.xxttcrystal.cube_tale_magic_lib.registry.ModAttributes;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import com.xxttcrystal.cube_tale_magic_lib.api.damage.*;
import com.xxttcrystal.cube_tale_magic_lib.api.effect.ForcedEffects;
import com.xxttcrystal.cube_tale_dimensional_rescue.white.Echo;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.MobEffectEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.registries.DeferredRegister;
import java.util.*;
import static net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation.*;

public final class Medicine {
    private static final DeferredRegister<MobEffect> EFFECTS = DeferredRegister.create(Registries.MOB_EFFECT,DimensionalRescue.MOD_ID);
    private static MobEffect boon(int color) { return new MobEffect(MobEffectCategory.BENEFICIAL,color) {}; }
    public static final Holder<MobEffect> RUSH = EFFECTS.register("exhilaration", () -> boon(0x93ED4B)
            .addAttributeModifier(ModAttributes.get("crit_chance"),DimensionalRescue.id("rush"),.15,ADD_VALUE)
            .addAttributeModifier(ModAttributes.get("crit_damage_multiplier"),DimensionalRescue.id("rush"),.3,ADD_VALUE)
            .addAttributeModifier(Attributes.ATTACK_SPEED,DimensionalRescue.id("rush"),.15,ADD_MULTIPLIED_TOTAL)
            .addAttributeModifier(ModAttributes.get("cooldown_multiplier"),DimensionalRescue.id("rush"),-.1,ADD_MULTIPLIED_TOTAL)
            .addAttributeModifier(ModAttributes.get("chant_time_multiplier"),DimensionalRescue.id("rush"),-.2,ADD_MULTIPLIED_TOTAL));
    public static final Holder<MobEffect> SHELTER = EFFECTS.register("shelter", () -> boon(0xFFE17C)
            .addAttributeModifier(Attributes.ARMOR,DimensionalRescue.id("shelter"),8,ADD_VALUE)
            .addAttributeModifier(ModAttributes.get("healing_efficiency"),DimensionalRescue.id("shelter"),.2,ADD_VALUE)
            .addAttributeModifier(ModAttributes.get("effect_resistance"),DimensionalRescue.id("shelter"),.5,ADD_VALUE));
    public static final Holder<MobEffect> STOP = EFFECTS.register("hemostasis", () -> boon(0xBBF652)
            .addAttributeModifier(ModAttributes.get("final_damage_resistance"),DimensionalRescue.id("hemostasis"),.3,ADD_VALUE));
    public static final Holder<MobEffect> BLOCK = EFFECTS.register("healing_block", () ->
            new Bound(MobEffectCategory.HARMFUL,0xAC2145)
                    .addAttributeModifier(ModAttributes.get("healing_efficiency"),DimensionalRescue.id("healing_block"),-10,ADD_VALUE));
    public static final Holder<MobEffect> MELTDOWN = EFFECTS.register("meltdown", () -> new Bound(MobEffectCategory.BENEFICIAL,0xAA1524)
            .addAttributeModifier(Attributes.MAX_HEALTH,DimensionalRescue.id("meltdown"),1,ADD_MULTIPLIED_TOTAL)
            .addAttributeModifier(Attributes.ATTACK_DAMAGE,DimensionalRescue.id("meltdown"),1,ADD_MULTIPLIED_TOTAL)
            .addAttributeModifier(ModAttributes.get("final_damage_resistance"),DimensionalRescue.id("meltdown"),.5,ADD_VALUE)
            .addAttributeModifier(ModAttributes.get("spell_power"),DimensionalRescue.id("meltdown"),.5,ADD_MULTIPLIED_TOTAL)
            .addAttributeModifier(ModAttributes.get("projectile_damage_bonus"),DimensionalRescue.id("meltdown"),.5,ADD_MULTIPLIED_TOTAL)
            .addAttributeModifier(Attributes.KNOCKBACK_RESISTANCE,DimensionalRescue.id("meltdown"),10,ADD_VALUE)
            .addAttributeModifier(ModAttributes.get("effect_resistance"),DimensionalRescue.id("meltdown"),1,ADD_VALUE)
            .addAttributeModifier(ModAttributes.get("light_power"),DimensionalRescue.id("meltdown"),-.75,ADD_MULTIPLIED_TOTAL)
            .addAttributeModifier(ModAttributes.get("healing_efficiency"),DimensionalRescue.id("meltdown"),-.6,ADD_MULTIPLIED_TOTAL));

    private static final class Bound extends MobEffect {
        Bound(MobEffectCategory category,int color) { super(category,color); }
        @Override public void fillEffectCures(Set<net.neoforged.neoforge.common.EffectCure> cures,MobEffectInstance effect) {}
    }

    private static final String POOL="cube_tale_dimensional_rescue.medical_absorption";
    private static final String LINK="cube_tale_dimensional_rescue.medical_link";
    private static final Set<ServerPlayer> PURGE=Collections.newSetFromMap(new IdentityHashMap<>());
    private static final Map<ServerPlayer,Long> IMPACT=new WeakHashMap<>();

    static void register(IEventBus bus) {
        EFFECTS.register(bus);
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGH,(BeforeAbsorptionEvent e) -> {
            if (!(e.getEntity() instanceof ServerPlayer p)) return;
            if (p.hasEffect(SHELTER) && !DamageClassification.usesTrueDamageRules(e.source())
                    && !DamageClassification.usesForcedDamageRules(e.source())) e.reduce(2);
            if (p.getPersistentData().contains(POOL)) IMPACT.put(p,p.level().getGameTime());
        });
        NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.event.entity.living.LivingDamageEvent.Post e) -> {
            if (e.getEntity() instanceof ServerPlayer p) IMPACT.remove(p);
        });
        NeoForge.EVENT_BUS.addListener((MobEffectEvent.Remove e) -> {
            if (!(e.getEntity() instanceof ServerPlayer p) || !p.isAlive() || PURGE.contains(p)) return;
            if (e.getEffect().is(BLOCK.getKey()) || e.getEffect().is(MELTDOWN.getKey())) e.setCanceled(true);
        });
        NeoForge.EVENT_BUS.addListener((PlayerTickEvent.Post e) -> {
            if (!(e.getEntity() instanceof ServerPlayer p) || !p.getPersistentData().contains(LINK)) return;
            if (Rebirth.sealed(p)) {
                var tag=p.getPersistentData().getCompound(LINK);
                tag.putLong("until",tag.getLong("until")+1);
                return;
            }
            var q=linked(p);
            if(q==null) disconnect(p);
        });
        NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerLoggedOutEvent e) -> detach(e.getEntity()));
        NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerChangedDimensionEvent e) -> detach(e.getEntity()));
        NeoForge.EVENT_BUS.addListener((LivingDeathConfirmedEvent e) -> {
            if(e.getEntity() instanceof ServerPlayer p) {
                detach(p);
                p.getPersistentData().remove(POOL);
                unlock(p,true);
            }
        });
    }

    private static void unlock(ServerPlayer p,boolean ending) {
        PURGE.add(p);
        try {
            p.removeEffect(BLOCK);
            if(ending) p.removeEffect(MELTDOWN);
        } finally { PURGE.remove(p); }
    }

    public static void full(ServerPlayer p) { p.setHealth(p.getMaxHealth()); }

    static void blockHealing(ServerPlayer p,ServerPlayer q) {
        ForcedEffects.apply(q,new MobEffectInstance(BLOCK,120,0,false,false,true),p);
    }

    static void clean(ServerPlayer p,boolean advanced) {
        unlock(p,false);
        if(advanced) Bingtang.clearExhaustion(p);
        for(var instance:List.copyOf(p.getActiveEffects())) {
            var key=instance.getEffect();
            if(key.equals(Bingtang.EXHAUSTION) || key.equals(Echo.BREAK) || key.equals(Echo.LAST_STAND)) continue;
            if(key.value().getCategory()==MobEffectCategory.HARMFUL && !instance.isInfiniteDuration())
                p.removeEffect(key);
        }
        p.setTicksFrozen(0);
        if(advanced) p.clearFire();
    }

    // Positive entries are ordinary contributions. A negative entry remembers just the emergency top-up.
    public static float supplied(ServerPlayer p) {
        float n=0;
        for(Tag t:p.getPersistentData().getList(POOL,Tag.TAG_FLOAT))
            n+=Math.abs(((net.minecraft.nbt.FloatTag)t).getAsFloat());
        return n;
    }

    public static void shield(ServerPlayer p,int cap) {
        float before=p.getAbsorptionAmount();
        float missing=cap-supplied(p);
        if(missing<=0) return;
        Vitality.grantAbsorption(p,missing,before+missing);
        float added=p.getAbsorptionAmount()-before;
        if(added<=0) return;
        ListTag stack=p.getPersistentData().getList(POOL,Tag.TAG_FLOAT);
        stack.add(net.minecraft.nbt.FloatTag.valueOf(cap==12?-added:added));
        p.getPersistentData().put(POOL,stack);
    }

    public static void loss(ServerPlayer p,float delta) {
        if(delta<=0 || !p.getPersistentData().contains(POOL)) return;
        var stack=p.getPersistentData().getList(POOL,Tag.TAG_FLOAT);
        boolean trauma=Objects.equals(IMPACT.remove(p),p.level().getGameTime());
        while(!stack.isEmpty() && delta>0) {
            float n=((net.minecraft.nbt.FloatTag)stack.remove(stack.size()-1)).getAsFloat();
            delta-=Math.abs(n);
            if(delta<0) stack.add(net.minecraft.nbt.FloatTag.valueOf(Math.copySign(-delta,n)));
            else if(n<0 && trauma && p.isAlive()) grant(p,STOP,40);
        }
        if(stack.isEmpty()) p.getPersistentData().remove(POOL);
    }

    static void leave(ServerPlayer p) {
        disconnect(p);
        PURGE.add(p);
        try { p.removeEffect(MELTDOWN); }
        finally { PURGE.remove(p); }
    }

    static void removeShield(ServerPlayer p) {
        float n=supplied(p);
        p.getPersistentData().remove(POOL);
        if(n>0) Vitality.setAbsorption(p,Math.max(0,p.getAbsorptionAmount()-n));
    }

    static void grant(ServerPlayer p,Holder<MobEffect> effect,int ticks) {
        p.addEffect(new MobEffectInstance(effect,ticks,0,false,false,true));
    }

    private static void detach(Player player) {
        if(!(player instanceof ServerPlayer p)) return;
        disconnect(p);
        for(var owner:p.server.getPlayerList().getPlayers()) {
            var tag=owner.getPersistentData().getCompound(LINK);
            if(tag.hasUUID("target") && tag.getUUID("target").equals(p.getUUID())) disconnect(owner);
        }
    }

    static void disconnect(ServerPlayer p) {
        if(!p.getPersistentData().contains(LINK)) return;
        p.getPersistentData().remove(LINK);
        MedicalFx.pair(MedicalFx.Kind.UNLINK,p,p,0);
    }

    static void link(ServerPlayer p,ServerPlayer q) {
        disconnect(p);
        clean(q,false);
        for(var member:List.of(p,q)) {
            shield(member,16);
            member.addEffect(new MobEffectInstance(MobEffects.REGENERATION,600,1,false,false,true),p);
            grant(member,RUSH,1200);
        }
        var tag=new CompoundTag();
        tag.putUUID("target",q.getUUID());
        tag.putLong("until",p.level().getGameTime()+600);
        p.getPersistentData().put(LINK,tag);
        MedicalFx.pair(MedicalFx.Kind.LINK,p,q,600);
    }

    private static ServerPlayer linked(ServerPlayer p) {
        var tag=p.getPersistentData().getCompound(LINK);
        if(!tag.hasUUID("target") || p.level().getGameTime()>=tag.getLong("until") || !p.isAlive()) return null;
        var q=p.server.getPlayerList().getPlayer(tag.getUUID("target"));
        return q!=null && q.level()==p.level() && q.isAlive()?q:null;
    }

    private static boolean awake(ServerPlayer p) {
        return !PlayerRescue.downed(p) && !Rebirth.busy(p) && !p.isSpectator();
    }

    public static void direct(ServerPlayer p,LivingEntity target,double base) {
        Vitality.healFrom(p,target,(float)base);
        if(target==linked(p) && awake(p) && awake((ServerPlayer)target))
            Vitality.healFrom(p,p,(float)(base*.5));
    }

    static void refreshLink(ServerPlayer p) {
        if (p.getPersistentData().contains(LINK)) p.getPersistentData().getCompound(LINK).remove("next");
    }

    public static void hit(ServerPlayer p) {
        var q=linked(p);
        if(q==null || !awake(p) || !awake(q)) return;
        var tag=p.getPersistentData().getCompound(LINK);
        long now=p.level().getGameTime();
        if(now<tag.getLong("next")) return;
        tag.putLong("next",now+30);
        Vitality.healFrom(p,q,(float)(3*Strategies.healing(p)));
    }

    public static double life(LivingEntity e) { return Vitality.getLogicalHealth(e)+e.getAbsorptionAmount(); }
}
