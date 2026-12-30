package com.xxttcrystal.cube_tale_dimensional_rescue.spell;

import com.xxttcrystal.cube_magic_content.registry.ContentEffects;
import com.xxttcrystal.cube_tale_dimensional_rescue.DimensionalRescue;
import com.xxttcrystal.cube_tale_dimensional_rescue.character.StariverPassives;
import com.xxttcrystal.cube_tale_dimensional_rescue.mixin.EquipmentRefreshAccess;
import com.xxttcrystal.cube_tale_magic_lib.api.attribute.PlayerAttributeModifiers;
import com.xxttcrystal.cube_tale_magic_lib.api.attribute.PlayerAttributeModifiers.Entry;
import com.xxttcrystal.cube_tale_magic_lib.api.combat.OffensiveSnapshot;
import com.xxttcrystal.cube_tale_magic_lib.api.damage.*;
import com.xxttcrystal.cube_tale_magic_lib.api.effect.ActionRestrictions;
import com.xxttcrystal.cube_tale_magic_lib.api.effect.ForcedEffects;
import com.xxttcrystal.cube_tale_magic_lib.api.spell.*;
import com.xxttcrystal.cube_tale_magic_lib.api.spell.event.*;
import com.xxttcrystal.cube_tale_magic_lib.effect.Invulnerability;
import com.xxttcrystal.cube_tale_magic_lib.registry.*;
import com.xxttcrystal.cube_tale_magic_lib.spell.SpellPipeline;
import java.util.List;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.*;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.registries.*;

public final class StariverBlades extends Spell {
    private static final DeferredRegister<Spell> SPELLS = DeferredRegister.create(Spells.REGISTRY_KEY, DimensionalRescue.MOD_ID);
    private static final DeferredRegister<SpellChain> CHAINS = DeferredRegister.create(Spells.CHAIN_REGISTRY_KEY, DimensionalRescue.MOD_ID);
    public static final DeferredHolder<Spell, StariverBlades> DANCE = SPELLS.register("blade_dance", () -> new StariverBlades(true));
    public static final DeferredHolder<Spell, StariverBlades> COMBO = SPELLS.register("unseeing_slashes", () -> new StariverBlades(false));
    private static final int COMBO_COOLDOWN = 4000;
    private static final int FINAL_STAGE = 4;
    public static final int DANCE_WARMUP = 20;
    public static final DeferredHolder<SpellChain, SpellChain> CHAIN = CHAINS.register("unseeing_slashes", () -> SpellChain.builder().head(COMBO)
            .thenManual(COMBO,40,160).thenManual(COMBO,40,160).thenManual(COMBO,40,160)
            // Only the earned replay has no minimum delay. Each replay requires a fresh manual cast.
            .thenManual(COMBO,160).loopTo(FINAL_STAGE).maxSegments(Integer.MAX_VALUE)
            .exclusive().cooldown(COMBO_COOLDOWN).build());
    private static final DeferredRegister<AttachmentType<?>> DATA = DeferredRegister.create(NeoForgeRegistries.Keys.ATTACHMENT_TYPES, DimensionalRescue.MOD_ID);
    private static final DeferredHolder<AttachmentType<?>, AttachmentType<Integer>> STANCE = DATA.register("blades_stance", () -> AttachmentType.builder(() -> 0).sync(ByteBufCodecs.VAR_INT).build());
    private static final DeferredHolder<AttachmentType<?>, AttachmentType<Run>> RUN = DATA.register("blade_sequence", () -> AttachmentType.builder(Run::new).build());
    private static final TargetRule LOCK = TargetRule.of(TargetingSpec.entity(16).unlocked().filtered(BlackDragonSpells::enemy),SpellIndicator.tether());
    private static final TargetRule RING = TargetRule.NONE.withIndicators(SpellIndicator.circle(SpellIndicator.Anchor.CASTER,5,0xAA8AE8BB));
    private static final ResourceLocation SPEED=DimensionalRescue.id("blade_dance/speed"), POWER=DimensionalRescue.id("unseeing_slashes/power"), PIERCE=DimensionalRescue.id("unseeing_slashes/pierce");
    private static final List<Entry> SPEED_MOD=List.of(new Entry(Attributes.MOVEMENT_SPEED,.30,AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL),new Entry(ModAttributes.get("dodge_chance"),.15,AttributeModifier.Operation.ADD_VALUE));
    private static final List<Entry> PIERCE_MOD=List.of(new Entry(ModAttributes.get("armor_penetration_ratio"),.01,AttributeModifier.Operation.ADD_VALUE));
    private final boolean dance;

    private StariverBlades(boolean dance) {
        super((dance ? SpellProperties.builder(CastMode.CONTINUOUS).warmupTicks(DANCE_WARMUP).chantTicks(200).manaCost(225).cooldown(1400)
                : SpellProperties.builder(CastMode.CONTINUOUS).chantTicks(49).manaCost(300).cooldown(COMBO_COOLDOWN))
                .resolveInterval(1000).channelInterrupt(SpellInterruptRules.NONE).noBook().build());
        this.dance=dance;
    }
    private static final class Run {
        long start, expire; int stage=-1,last=-1,stacks; LivingEntity target; Vec3 point; boolean dead;
        MobEffectInstance protection,priorProtection; long protectionEnd,priorEnd,pierceEnd; boolean thrustKill;
    }
    public static boolean dual(Player player) { return Integer.valueOf(1).equals(player.getExistingDataOrNull(STANCE)); }
    public static boolean threeStances(Player player) { return player.hasData(STANCE); }
    private static List<Entry> power(int count) { return List.of(new Entry(Attributes.ATTACK_DAMAGE,.2*count,AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL),new Entry(ModAttributes.get("dodge_chance"),.15*count,AttributeModifier.Operation.ADD_VALUE)); }
    @Override public int chainStage(int completedSegments) { return Math.min(FINAL_STAGE, completedSegments + 1); }
    @Override public boolean reacquireOnManualRecast() { return !dance; }
    @Override public boolean characterSkill() { return true; }
    @Override public TargetRule targetRule() { return dance?RING:LOCK; }
    @Override public boolean fixedChannelTicks() { return true; }
    @Override public boolean resolveAtChannelStart() { return true; }
    @Override public boolean resolveWithoutChannel(SpellCastContext ctx) { return !dance && ctx.chain()!=null && ctx.chain().segment()<3; }
    @Override public boolean allowsManualStop(SpellCastContext ctx) { return dance && ctx.resolveCount()==0; }
    @Override public CastResult checkPreCast(SpellCastContext ctx) {
        if (!(ctx.caster() instanceof ServerPlayer player) || !StariverPassives.isStariver(player)) return CastResult.fail(CastFailure.INVALID_CASTER);
        if (!dance && (ctx.chain()==null || ctx.chain().chain().value()!=CHAIN.get() || !(ctx.targetEntity() instanceof LivingEntity target)
                || StillClarity.landing(player,target,chainStage(ctx.chain().segment())==FINAL_STAGE).isEmpty())) return CastResult.fail(CastFailure.NO_TARGET);
        return CastResult.success();
    }
    @Override public void onChantStart(SpellCastContext ctx) {
        if(dance && ctx.caster() instanceof ServerPlayer player) BladeCue.start(player,-1,null,player.level().getGameTime());
    }
    @Override public void onResolve(SpellCastContext ctx) {
        ServerPlayer player=(ServerPlayer)ctx.caster(); Run run=player.getData(RUN);
        run.stage=dance?0:chainStage(ctx.chain().segment());run.start=player.level().getGameTime();run.last=-1;run.dead=false;
        run.target=ctx.targetEntity() instanceof LivingEntity target?target:null;
        run.point=run.target==null?player.position():run.target.getBoundingBox().getCenter();
        StariverPassives.drawSwordKeepingOffhand(player);StariverPassives.activateCurrent(player);
        player.setData(STANCE,dance?1:2);StariverPassives.refreshStances(player);
        ContentEffects.clearControls(player);
        if (dance) PlayerAttributeModifiers.apply(player,SPEED,SPEED_MOD);
        else {
            run.expire=0;
            if (run.stacks != run.stage) {
                run.stacks = run.stage;
                PlayerAttributeModifiers.apply(player,POWER,power(run.stacks));
            }
            protect(player,run,run.stage==4?49:4);
            if (run.stage==4) {
                run.thrustKill=false;run.pierceEnd=player.level().getGameTime()+100;
                PlayerAttributeModifiers.apply(player,PIERCE,PIERCE_MOD);
            }
        }
        ((EquipmentRefreshAccess)player).rescue$refreshEquipment();
        BladeCue.start(player,run.stage,run.target,run.start);
        tick(player);
    }
    @Override public void onComplete(SpellCastContext ctx,CastEndReason reason) {
        if (!(ctx.caster() instanceof ServerPlayer player)) return;
        if (!dance && reason == CastEndReason.COMPLETED && ctx.chain().segment() >= FINAL_STAGE - 1) {
            Run run = player.getExistingDataOrNull(RUN);
            if (run == null || !run.thrustKill) {
                ctx.finishChainOnCompletion();
            } else {
                // Keep the chain and four stacks, but never carry a target or invulnerability into the window.
                releaseProtection(player, run);
                run.target = null;
                run.stage = -1;
            }
        }
        if (dance && dual(player)) finish(player,reason!=CastEndReason.COMPLETED);
        if (dance && ctx.resolveCount()==0) BladeCue.end(player,ctx.startTick(),null,player.position());
    }
    public static void register(IEventBus bus) {
        SPELLS.register(bus);CHAINS.register(bus);DATA.register(bus);bus.addListener(BladeCue::register);
        ActionRestrictions.registerControlImmunity(entity -> entity instanceof Player player && threeStances(player));
        NeoForge.EVENT_BUS.addListener((LivingDamageEvent.Pre event)->{if(event.getEntity() instanceof ServerPlayer player && dual(player) && !DamageClassification.usesTrueDamageRules(event.getSource()) && !DamageClassification.usesForcedDamageRules(event.getSource())) event.setNewDamage(event.getNewDamage()*.60f);});
        NeoForge.EVENT_BUS.addListener((SpellEvent.PreCast event) -> {
            if (!(event.context().caster() instanceof Player player) || !threeStances(player)) return;
            Spell incoming = event.context().spell();
            if (dual(player) && incoming.canReplaceCast(DANCE.get())) return;
            if (incoming != COMBO.get()) event.setCanceled(true);
        });
        NeoForge.EVENT_BUS.addListener((SpellChainEndEvent event)->{
            if(event.chain().value()!=CHAIN.get() || !(event.caster() instanceof ServerPlayer player)) return;
            finish(player,event.reason()!=SpellChainEndEvent.Reason.COMPLETED);
        });
        NeoForge.EVENT_BUS.addListener((PlayerTickEvent.Post event)->{if(event.getEntity() instanceof ServerPlayer player && player.hasData(RUN)) tick(player);});
        NeoForge.EVENT_BUS.addListener((LivingDeathEvent event)->{if(event.getEntity() instanceof ServerPlayer player) clear(player);});
        NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerLoggedOutEvent event)->{if(event.getEntity() instanceof ServerPlayer player) clear(player);});
        NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerChangedDimensionEvent event)->{if(event.getEntity() instanceof ServerPlayer player) clear(player);});
        NeoForge.EVENT_BUS.addListener((PlayerEvent.StartTracking event)->{
            if(event.getEntity() instanceof ServerPlayer viewer && event.getTarget() instanceof ServerPlayer caster){
                Run run=caster.getExistingDataOrNull(RUN);
                if(run!=null && run.stage>=0) BladeCue.track(viewer,caster,run.stage,run.start,run.target,run.dead,run.point);
            }
        });
        NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerRespawnEvent event)->{
            if(!(event.getEntity() instanceof ServerPlayer revived)) return;
            for(var world:revived.server.getAllLevels()) for(ServerPlayer caster:world.players()) {
                Run run=caster.getExistingDataOrNull(RUN);
                if(run!=null && run.stage==4 && run.target!=null && run.target.getUUID().equals(revived.getUUID())) abort(caster);
            }
        });
    }
    private static void protect(ServerPlayer player,Run run,int ticks) {
        var prior=player.getEffect(Invulnerability.EFFECT);
        if(prior!=null && (prior.isInfiniteDuration() || prior.getDuration()>=ticks)) return;
        var instance=new MobEffectInstance(Invulnerability.EFFECT,ticks,0,false,false,true);
        long now=player.level().getGameTime();
        var backup=prior==null?null:new MobEffectInstance(prior);
        if(player.addEffect(instance)) {
            run.protection=player.getEffect(Invulnerability.EFFECT);run.protectionEnd=now+ticks;
            run.priorProtection=backup;run.priorEnd=backup==null?0:now+backup.getDuration();
        }
    }
    private static void releaseProtection(ServerPlayer player,Run run) {
        if(run.protection!=null && player.getEffect(Invulnerability.EFFECT)==run.protection && !run.protection.isInfiniteDuration()
                && run.protection.getDuration()<=Math.max(1,run.protectionEnd-player.level().getGameTime()+1)) {
            player.removeEffect(Invulnerability.EFFECT);
            var prior=run.priorProtection;int remaining=(int)(run.priorEnd-player.level().getGameTime());
            if(prior!=null && remaining>0) player.addEffect(new MobEffectInstance(Invulnerability.EFFECT,remaining,prior.getAmplifier(),prior.isAmbient(),prior.isVisible(),prior.showIcon()));
        }
        run.protection=null;run.priorProtection=null;
    }
    private static void finish(ServerPlayer player,boolean cancel) {
        Run run=player.getExistingDataOrNull(RUN);if(run==null || !threeStances(player)) return;
        if(cancel) BladeCue.end(player,run.start,run.target,run.point);
        releaseProtection(player,run);player.removeData(STANCE);PlayerAttributeModifiers.remove(player,SPEED,SPEED_MOD);
        StariverPassives.drawSwordKeepingOffhand(player);StariverPassives.refreshStances(player);
        run.stage=-1;run.target=null;
        if(run.stacks==0 && run.pierceEnd==0) player.removeData(RUN);
        else if(run.expire==0) run.expire=player.level().getGameTime()+100;
    }
    public static void clear(ServerPlayer player) {
        if(!player.hasData(RUN)) return;
        finish(player,true);PlayerAttributeModifiers.remove(player,POWER,power(1));PlayerAttributeModifiers.remove(player,PIERCE,PIERCE_MOD);player.removeData(RUN);
    }
    private static void abort(ServerPlayer player) {
        SpellPipeline.cancelCharacterChain(player,CHAIN,CastEndReason.INTERRUPTED_CONDITION);
        finish(player,true);
    }
    public static void renew(ServerPlayer player) {
        Run run = player.getExistingDataOrNull(RUN);
        if (run == null) return;
        long end = player.level().getGameTime() + 100;
        if (run.pierceEnd > 0) run.pierceEnd = end;
        if (run.stacks > 0 && run.expire > 0) run.expire = end;
    }

    private static void tick(ServerPlayer player) {
        if (com.xxttcrystal.cube_tale_dimensional_rescue.medical.Rebirth.sealed(player)) return;
        Run run=player.getData(RUN);long now=player.level().getGameTime();
        if(!StariverPassives.isStariver(player)){clear(player);return;}
        if(run.pierceEnd>0 && now>=run.pierceEnd) {
            PlayerAttributeModifiers.remove(player,PIERCE,PIERCE_MOD);run.pierceEnd=0;
        }
        if(run.stacks>0 && run.expire>0 && now>=run.expire){
            PlayerAttributeModifiers.remove(player,POWER,power(run.stacks));run.stacks=0;run.expire=0;
            if(run.stage<0 && run.pierceEnd==0){player.removeData(RUN);return;}
        }
        if(run.stage<0){if(run.stacks==0 && run.pierceEnd==0)player.removeData(RUN);return;}
        int age=(int)(now-run.start);if(age==run.last)return;run.last=age;
        if(run.stage==0){if(age<200 && age%8==0) sweep(player,age/8);return;}
        LivingEntity target=run.target;if(target==null)return;
        if(target.level()!=player.level() || (target.isRemoved() && target.isAlive())) { if(run.stage==4)abort(player);else stopPhrase(player,run);return; }
        if(!target.isAlive() && !run.dead){
            run.dead=true;run.point=target.getBoundingBox().getCenter();
            if(run.stage==4) BladeCue.dead(player,run.start,target,run.point);
        }
        boolean last=run.stage==4;
        if (!run.dead && (!TargetSelector.canLock(player, target) || !BlackDragonSpells.enemy(player, target))) {
            if (last) abort(player); else stopPhrase(player, run);
            return;
        }
        if(!run.dead)run.point=target.getBoundingBox().getCenter();
        if(age==(last?5:4) && !run.dead){
            var landing=StillClarity.landing(player,target,last);
            if(landing.isEmpty()){if(last)abort(player);else stopPhrase(player,run);return;}
            Vec3 from=player.position(),to=landing.get(),delta=target.position().subtract(to);
            float yaw=(float)Math.toDegrees(Math.atan2(-delta.x,delta.z));
            player.stopRiding();player.connection.teleport(to.x,to.y,to.z,yaw,0);player.setYBodyRot(yaw);player.setYHeadRot(yaw);
            player.setDeltaMovement(Vec3.ZERO);player.hurtMarked=true;player.fallDistance=0;
            BladeCue.blink(player,run.start,target,from,to);
            stun(player,target,last?40:20);
        }
        if(last){
            if(age==9 || (age>=24 && age<=48 && (age-24)%6==0)){
                var cue=age==9?SoundEvents.TRIDENT_HIT:age==48?SoundEvents.TRIDENT_RETURN:SoundEvents.PLAYER_ATTACK_SWEEP;
                player.level().playSound(null,run.point.x,run.point.y,run.point.z,cue,SoundSource.PLAYERS,age==48?1f:.6f,age==9?.8f:age==48?.66f:1.1f+(age-24)*.015f);
            }
            if(age==9 && !run.dead) {
                run.thrustKill = strike(player,target,5.25,true) && !target.isAlive();
            }
            if(age>=24 && age<=48){
                int before=(age-24)*32/25, through=(age-23)*32/25;
                for(int hit=before;hit<through && !run.dead;hit++) {
                    boolean accepted=strike(player,target,.15,false);
                    if(!target.isAlive()){run.dead=true;run.point=target.getBoundingBox().getCenter();BladeCue.dead(player,run.start,target,run.point);}
                    else if(accepted && hit==31)push(player,target,1.6);
                }
                if(age==48) BladeCue.finalCut(player,run.start,target,run.point);
            }
        }else if(!run.dead && age>=8 && age<=26 && (age-8)%6==0){
            Vec3 toward=target.position().subtract(player.position()).multiply(1,0,1).normalize();
            player.push(toward.x*.15,0,toward.z*.15);player.hurtMarked=true;
            if(strike(player,target,.80,false))push(player,target,age==26?.72:.15);
            sound(player,age==26?.8f:1.15f);
        }
        if(last && !run.dead && !target.isAlive()) {run.dead=true;run.point=target.getBoundingBox().getCenter();BladeCue.dead(player,run.start,target,run.point);}
    }
    private static void stopPhrase(ServerPlayer player,Run run) {
        BladeCue.end(player,run.start,run.target,run.point);run.target=null;releaseProtection(player,run);
    }
    private static void sweep(ServerPlayer player,int beat) {
        for(var target:SpellArea.inSphere(player,player.getBoundingBox().getCenter(),5,BlackDragonSpells::enemy)) if(target instanceof LivingEntity living)strike(player,living,.75,false);
        sound(player,beat%4==3?.78f:1.12f);
    }
    private static void sound(ServerPlayer player,float pitch){player.level().playSound(null,player.blockPosition(),SoundEvents.PLAYER_ATTACK_SWEEP,SoundSource.PLAYERS,.85f,pitch);}
    private static void stun(ServerPlayer player,LivingEntity target,int duration){ForcedEffects.apply(target,new MobEffectInstance(ContentEffects.STUN,duration),player);}
    private static void push(ServerPlayer player,LivingEntity target,double force){if(!ActionRestrictions.controlImmune(target)){Vec3 delta=target.position().subtract(player.position());target.knockback(force,-delta.x,-delta.z);target.hurtMarked=true;}}
    private static boolean strike(ServerPlayer player,LivingEntity target,double coefficient,boolean pierce){
        int index=pierce?5:player.getRandom().nextInt(5);
        var type=switch(index){case 0->ModDamageTypes.PHYSICAL;case 1->ModDamageTypes.MAGIC;case 2->ModDamageTypes.WIND;case 3->ModDamageTypes.EARTH;case 4->ModDamageTypes.LIGHTNING;default->ModDamageTypes.TRUE;};
        var branch=switch(index){case 0->DamageBranches.PHYSICAL;case 1->DamageBranches.MAGIC;case 2->DamageBranches.WIND;case 3->DamageBranches.EARTH;case 4->DamageBranches.LIGHTNING;default->DamageBranches.TRUE;};
        double mix=pierce?1:Math.sqrt(ModAttributes.value(player,"spell_power"))*ModAttributes.value(player,"wind_power")*Math.sqrt(ModAttributes.value(player,"earth_power"));
        return SpellDamage.hurt(target,DamageHelper.source(player.level(),type,branch.getKey(),player,player,player.position(),OffensiveSnapshot.capture(player)),BlackDragonSpells.damage(player.getAttributeValue(Attributes.ATTACK_DAMAGE),coefficient*mix));
    }
}
