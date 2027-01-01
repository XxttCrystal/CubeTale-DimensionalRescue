package com.xxttcrystal.cube_tale_dimensional_rescue.medical;

import com.xxttcrystal.cube_tale_dimensional_rescue.DimensionalRescue;
import com.xxttcrystal.cube_tale_dimensional_rescue.character.*;
import com.xxttcrystal.cube_tale_dimensional_rescue.fun.Fun10156;
import com.xxttcrystal.cube_tale_magic_lib.api.effect.PlayerRescue;
import com.xxttcrystal.cube_tale_magic_lib.api.spell.*;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import com.xxttcrystal.cube_tale_dimensional_rescue.white.WhitePassives;
import com.xxttcrystal.cube_tale_magic_lib.effect.Invulnerability;
import com.xxttcrystal.cube_tale_magic_lib.mana.Mana;
import com.xxttcrystal.cube_tale_magic_lib.mixin.effect.MobEffectDurationAccess;
import com.xxttcrystal.cube_tale_magic_lib.registry.Spells;
import com.xxttcrystal.cube_tale_magic_lib.spell.SpellPipeline;
import com.xxttcrystal.cube_tale_magic_lib.spell.knowledge.SpellKnowledge;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.game.ClientboundUpdateMobEffectPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.effect.MobEffectCategory;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.MobEffectEvent;
import java.util.*;
import java.util.function.BiConsumer;
import java.util.function.Predicate;

/** Server-owned record of operations on one target. No grants for the caster or passing allies. */
public final class HighestRefresh {
    private static final String DURATIONS="cube_tale_dimensional_rescue.full_durations";
    public record Request(UUID cast,UUID battle,UUID caster,UUID target,ResourceLocation source) {}
    private record Operation(Predicate<ServerPlayer> applies,BiConsumer<ServerPlayer,Request> action) {}
    private static final Map<ResourceLocation,Operation> STEPS=new LinkedHashMap<>();

    public static void register(ResourceLocation name,Predicate<ServerPlayer> applies,BiConsumer<ServerPlayer,Request> action) {
        if(STEPS.putIfAbsent(name,new Operation(applies,action))!=null) throw new IllegalArgumentException(name.toString());
    }

    static void register() {
        NeoForge.EVENT_BUS.addListener((MobEffectEvent.Added event)->{
            var instance=event.getEffectInstance();
            if(!(event.getEntity() instanceof ServerPlayer p) || instance.isInfiniteDuration()
                    || instance.getEffect().value().getCategory()!=MobEffectCategory.BENEFICIAL) return;
            var root=p.getPersistentData();
            if(!root.contains(DURATIONS)) root.put(DURATIONS,new CompoundTag());
            root.getCompound(DURATIONS).putInt(key(instance),instance.getDuration());
        });
        register(DimensionalRescue.id("stand"),p->true,(p,r)->WhitePassives.revive(p));
        register(DimensionalRescue.id("revive"),p->true,(p,r)->{
            if(PlayerRescue.downed(p)) PlayerRescue.assist(p,1);
            if(PlayerRescue.downed(p)) throw new IllegalStateException("still downed");
        });
        register(DimensionalRescue.id("clean"),p->true,(p,r)->{
            Medicine.clean(p,true);
            com.xxttcrystal.cube_magic_content.registry.ContentEffects.clearControls(p);
        });
        register(DimensionalRescue.id("chains"),p->true,(p,r)->{
            SpellPipeline.cancel(p,CastEndReason.INTERRUPTED_CONDITION);
            var skills=new HashSet<>(CharacterSkills.available(p));
            for(var spell:Spells.REGISTRY) if(SpellKnowledge.knows(p,spell)) skills.add(spell);
            SpellCaster.refresh(p,skills);
        });
        register(DimensionalRescue.id("ampoule"),Strategies::owner,(p,r)->{
            Bingtang.refill(p);
            Ampoule.refresh(p);
            Medicine.refreshLink(p);
        });
        register(DimensionalRescue.id("fun10156"),Fun10156::owner,(p,r)->Fun10156.refresh(p));
        register(DimensionalRescue.id("maofei"),Maofei::owner,(p,r)->Maofei.refresh(p));
        register(DimensionalRescue.id("pact"),p->true,(p,r)->
                com.xxttcrystal.cube_tale_dimensional_rescue.ice.IcePacts.refreshStrikes(p));
        register(DimensionalRescue.id("frost"),IcePassives::shieldEligible,(p,r)->IcePassives.refill(p));
        register(DimensionalRescue.id("rage"),BlackDragonBoss::isBlackDragon,(p,r)->BlackDragonBoss.refill(p));
        register(DimensionalRescue.id("boons"),p->true,(p,r)->renew(p));
        register(DimensionalRescue.id("stariver"),StariverPassives::isStariver,(p,r)->StariverPassives.renewBonuses(p));
        register(DimensionalRescue.id("mana"),p->true,(p,r)->Mana.setWithOverflow(p,Math.max(Mana.get(p),Mana.max(p))));
        register(DimensionalRescue.id("roll"),p->true,(p,r)->MedicalFx.roll(p));
    }

    private static String key(MobEffectInstance effect) {
        return effect.getEffect().getKey().location().toString()+"/"+effect.getAmplifier();
    }

    private static void renew(ServerPlayer p) {
        CompoundTag known=p.getPersistentData().getCompound(DURATIONS);
        for(var effect:List.copyOf(p.getActiveEffects())) {
            if(effect.isInfiniteDuration() || effect.getEffect().value().getCategory()!=MobEffectCategory.BENEFICIAL) continue;
            int duration=known.getInt(key(effect));
            if(duration<=effect.getDuration()) continue;
            ((MobEffectDurationAccess)(Object)effect).cubeMagic$setDuration(duration);
            p.connection.send(new ClientboundUpdateMobEffectPacket(p.getId(),effect,false));
        }
    }

    static boolean apply(ServerPlayer p,CompoundTag tag) {
        if(!tag.getBoolean("guest") || !tag.getBoolean("released")) throw new IllegalStateException("Invalid return ticket");
        Request request=new Request(tag.getUUID("cast"),tag.getUUID("battle"),tag.getUUID("owner"),p.getUUID(),Strategies.REBIRTH.getId());
        if(!tag.contains("results")) tag.put("results",new CompoundTag());
        var results=tag.getCompound("results");
        for(var entry:STEPS.entrySet()) {
            var id=entry.getKey().toString();
            if(results.contains(id)) continue;
            try {
                if(entry.getValue().applies.test(p)) {
                    entry.getValue().action.accept(p,request);
                    results.putString(id,"done");
                } else results.putString(id,"not_applicable");
            } catch(RuntimeException error) {
                if(!tag.contains("failed")) com.mojang.logging.LogUtils.getLogger().error("Refresh {} failed for {}",id,request,error);
                tag.putString("failed",id);
                return false;
            }
        }
        Medicine.full(p);
        Medicine.shield(p,20);
        Medicine.grant(p,Invulnerability.EFFECT,100);
        Medicine.grant(p,Medicine.RUSH,1200);
        Medicine.grant(p,Medicine.SHELTER,1200);
        MedicalFx.pair(MedicalFx.Kind.PROTECT,p,p,55);
        return true;
    }
}
