package com.xxttcrystal.cube_tale_rescue_smoke;

import com.xxttcrystal.cube_magic_content.registry.ContentEffects;
import com.xxttcrystal.cube_tale_dimensional_rescue.api.Characters;
import com.xxttcrystal.cube_tale_dimensional_rescue.character.CharacterSelection;
import com.xxttcrystal.cube_tale_dimensional_rescue.character.trace.TraceService;
import com.xxttcrystal.cube_tale_magic_lib.spell.SpellPipeline;
import com.xxttcrystal.cube_tale_dimensional_rescue.fun.*;
import com.xxttcrystal.cube_tale_magic_lib.api.damage.DamageHelper;
import com.xxttcrystal.cube_tale_magic_lib.api.effect.ActionRestrictions;
import com.xxttcrystal.cube_tale_magic_lib.api.spell.*;
import com.xxttcrystal.cube_tale_magic_lib.effect.ColdEffects;
import com.xxttcrystal.cube_tale_magic_lib.mana.Mana;
import com.xxttcrystal.cube_tale_magic_lib.registry.*;
import java.util.*;
import java.util.function.BiConsumer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.projectile.Arrow;
import net.minecraft.world.item.Items;
import net.minecraft.world.InteractionHand;
import com.xxttcrystal.cube_tale_dimensional_rescue.item.RescueItems;
import net.minecraft.world.phys.Vec3;

import static com.xxttcrystal.cube_tale_dimensional_rescue.fun.Fun10156.*;
import static com.xxttcrystal.cube_tale_dimensional_rescue.fun.ReaperSkills.*;
import static com.xxttcrystal.cube_tale_rescue_smoke.IceActiveSmoke.*;

/** Runs only with -PfunReview=true. Spell, health, target, entity and cooldown checks use real game code. */
final class FunReview {
    private final BiConsumer<Boolean,String> check;
    private final List<Mob> targets = new ArrayList<>();
    volatile int tick;
    private Mob target, rear, bare, armored, crossingEnemy, atThreshold, guarded, extra;
    private Vec3 predicted;
    private float flyingSpeed;
    private static final BlockPos GRASS=new BlockPos(0,-60,5), WALL=new BlockPos(42,-59,6);
    private static final double DARK=1.30*1.30*1.25;
    private float executionDamage, lineDamage;
    private int darkHits, transfers, waves, respectedFrames;

    void noteHit(SpellDamage.InvulnerabilityEvent event) {
        if (!(event.source().getEntity() instanceof ServerPlayer p) || !owner(p)) return;
        if (event.policy()==SpellDamage.Invulnerability.RESPECT) respectedFrames++;
        if (event.source().getDirectEntity() instanceof ScytheWave) waves++;
        else if (event.source().is(ModDamageTypes.TRUE)) transfers++;
        else if (event.source().is(ModDamageTypes.DARK)) darkHits++;
    }

    void mirrorHit(net.neoforged.neoforge.event.entity.living.LivingDamageEvent.Post event) {
        if (crossingEnemy==null || event.getEntity()!=target) return;
        if (event.getSource().is(ModDamageTypes.TRUE)) executionDamage+=event.getNewDamage();
        if (event.getSource().is(ModDamageTypes.DARK)) lineDamage+=event.getNewDamage();
    }
    private Peer guest;
    private net.minecraft.world.scores.PlayerTeam party;
    private Arrow slow,normal;
    private Vec3 sample, departure, passengerDeparture;
    private Mob oldCenter;
    private double hp;
    private static final Vec3 HOME = new Vec3(.5,-60,.5);
    volatile String frame;
    volatile boolean done, inspecting;

    FunReview(BiConsumer<Boolean,String> check) {this.check=check;}
    private void ok(boolean result,String label) {check.accept(result,tick+" "+label);}
    private void eq(double value,double wanted,String label) {ok(Math.abs(value-wanted)<.008,label+" "+value+" / "+wanted);}
    private void chain(ServerPlayer p,Holder<SpellChain> skill,SpellTarget target) {
        var result=SpellCaster.castChain(p,skill,CastSource.PLAYER,target);
        ok(result.succeeded(),skill.value().id()+" "+result.failure());
    }
    private void castSoul(ServerPlayer p,Mob e) {
        var result=SpellCaster.cast(p,SOUL,CastSource.PLAYER,SpellTarget.EntityTarget.of(e));
        ok(result.succeeded(),"capture "+result.failure());
    }
    private Mob add(ServerPlayer p,double x,double z) {
        Mob e=dummy(p,x,z);
        targets.add(e);
        return e;
    }
    // The vanilla attribute caps at 1024. Model a modded high-health enemy without altering that
    // global attribute or requiring an extra mod. All targeting, damage and travel use the live world.
    private Mob oversized(ServerPlayer p,double x,double z) {
        var mob=new net.minecraft.world.entity.animal.Cow(EntityType.COW,p.serverLevel()) {
            @Override public double getAttributeValue(Holder<net.minecraft.world.entity.ai.attributes.Attribute> key) {
                return key==Attributes.MAX_HEALTH ? 6001 : super.getAttributeValue(key);
            }
        };
        mob.moveTo(HOME.x+x,HOME.y,HOME.z+z,180,0);
        mob.setNoAi(true);
        mob.setSilent(true);
        mob.getAttribute(Attributes.KNOCKBACK_RESISTANCE).setBaseValue(1);
        mob.setHealth(mob.getMaxHealth());
        p.serverLevel().addFreshEntity(mob);
        targets.add(mob);
        return mob;
    }
    private void clear() {targets.forEach(Entity::discard);targets.clear();}
    private Shade shade(ServerPlayer p,int kind) {
        return p.level().getEntitiesOfClass(Shade.class,p.getBoundingBox().inflate(60),s->s.kind()==kind && s.isAlive())
                .stream().findFirst().orElseThrow(() -> new AssertionError("missing shade "+kind+" at "+tick));
    }
    private void charge(ServerPlayer p, int to) {
        Mob e=add(p,5,4);
        for (int i=0;i<51 && spirit(p)<to;i++) {
            e.invulnerableTime=0;
            e.hurt(p.damageSources().playerAttack(p),1);
        }
        e.discard();
        eq(spirit(p),to,"spirit filled by melee");
    }
    private void fill(ServerPlayer p) {
        charge(p,100);
        Mana.set(p,Mana.max(p));
        SpellCaster.clearCooldowns(p);
    }
    static boolean wave(ServerPlayer p) {
        return p.gameMode.useItem(p,p.level(),p.getMainHandItem(),InteractionHand.MAIN_HAND).consumesAction();
    }
    void start(ServerPlayer p) {
        ok(owner(p),"selected Fun10156");
        int[] seconds={10,48,30,20,300}, costs={0,100,85,85,800};
        for (int i=0;i<ORDER.size();i++) {
            var skill=ORDER.get(i).get();
            eq(skill.properties().cooldownTicks(),20*seconds[i],"cooldown ticks slot "+(i+1));
            eq(skill.manaCost(p,1,0),costs[i],"mana slot "+(i+1));
        }
        p.level().getGameRules().getRule(net.minecraft.world.level.GameRules.RULE_DOMOBLOOT).set(false,p.server);
        eq(Mana.max(p),200,"base mana");
        ok(p.getMainHandItem().is(RescueItems.ECLIPSE_SCYTHE),"real Eclipse starter still equipped");
        eq(p.getAttributeValue(Attributes.ATTACK_DAMAGE),8,"10 attack with -20% passive");
        eq(ModAttributes.value(p,"magic_damage_resistance"),.3,"magic resistance");
        eq(ModAttributes.value(p,"dodge_chance"),.13,"dodge");
        eq(ModAttributes.value(p,"armor_penetration_ratio"),.5,"armor penetration");
        for (String el:List.of("metal","wood","fire","water","earth","wind","lightning","light"))
            eq(ModAttributes.value(p,el+"_power"),0,el+" disabled");
        ok(p.hasEffect(MobEffects.NIGHT_VISION),"night vision");
        for (var effect:List.of(ContentEffects.STUN,ContentEffects.BLEEDING,ColdEffects.FROZEN))
            ok(!p.addEffect(new MobEffectInstance(effect,200)),"immune "+effect.getKey());
        ok(TraceService.set(p,18),"fund traces");
    }

    private void denied(ServerPlayer p, String shortage) {
        var aimed=SpellTarget.EntityTarget.of(guarded);
        int before=spirit(p);
        double mana=Mana.get(p);
        ok(!SpellCaster.cast(p,SOUL,CastSource.PLAYER,aimed).succeeded(),"soul denied at "+shortage);
        ok(!SpellCaster.castChain(p,RETURN,CastSource.PLAYER).succeeded(),"passage denied at "+shortage);
        ok(!SpellCaster.castChain(p,SWAP,CastSource.PLAYER,aimed).succeeded(),"mirror denied at "+shortage);
        ok(SpellCaster.cooldown(p,SOUL)==0 && SpellCaster.chainCooldown(p,RETURN)==0
                && SpellCaster.chainCooldown(p,SWAP)==0 && spirit(p)==before && Mana.get(p)==mana,
                "rejected casts cost no spirit, mana or cooldown at "+shortage);
    }
    private void verifyLanding(ServerPlayer p) {
        var spell=PASSAGE.get();
        var layout=(SpellIndicator.Layout)spell;
        var expected=spell.previewTarget(p,1,0);
        var marks=layout.previewAreas(p,expected,0);
        ok(spell.targetRule().indicators().isEmpty() && marks.size()==1 &&
                marks.getFirst().indicator().shape()==SpellIndicator.Shape.RING &&
                marks.getFirst().indicator().anchor()==SpellIndicator.Anchor.TARGET &&
                marks.getFirst().indicator().radius()==4,"one landing ring only, no path or caster disk");
        ok(layout.previewAreas(p,spell.previewTarget(p,1,1),1).isEmpty(),"no forward indicator on return");
        predicted=marks.getFirst().feet();
        eq(predicted.z,24.5,"empty lane has full reach");
        p.level().setBlockAndUpdate(GRASS,Blocks.SHORT_GRASS.defaultBlockState());
        p.level().setBlockAndUpdate(GRASS.south(),Blocks.DANDELION.defaultBlockState());
        ok(!p.level().getBlockState(GRASS).isAir() && !p.level().getBlockState(GRASS.south()).isAir(),
                "non-colliding grass and flower really placed");
        eq(Crossing.landing(p).distanceTo(predicted),0,"grass and flowers do not block travel");
        var obstacle=GRASS.south(4).above();
        p.level().setBlockAndUpdate(obstacle,Blocks.STONE.defaultBlockState());
        var stopped=Crossing.landing(p);
        ok(stopped.z>8 && stopped.z<9,"head-height stone stops the player before the wall "+stopped);
        p.level().removeBlock(obstacle,false);
        add(p,0,17);
        predicted=Crossing.landing(p);
        ok(predicted.z>15 && predicted.z<17.3,"entity in lane truncates preview "+predicted);
    }

    private Arrow arrow(ServerPlayer p,LivingEntity attacker,double x) {
        Arrow a=new Arrow(p.serverLevel(),attacker,Items.ARROW.getDefaultInstance(),null);
        a.setPos(HOME.add(x,5,0));
        a.setDeltaMovement(0,.18,.55);
        p.serverLevel().addFreshEntity(a);
        return a;
    }
    // Crossing records positions on resolve, after the 16-tick chant. In a crowd
    // the initial staging coordinates may no longer match either passenger.
    void noteDeparture(SpellCastContext ctx) {
        if (guest!=null && ctx.spell()==PASSAGE.get() && ctx.chain()!=null && ctx.chain().segment()==0) {
            departure=ctx.caster().position();
            passengerDeparture=guest.player().position();
            if (tick>=602 && tick<619) {
                double fifth=rear.distanceToSqr(departure);
                double ally=passengerDeparture.distanceToSqr(departure);
                var mobs=targets.stream().filter(Entity::isAlive).toList();
                ok(mobs.size()==5 && ally<=9 && fifth<ally
                                && mobs.stream().filter(m -> m.distanceToSqr(departure)<fifth).count()==4,
                        "six eligible riders, ally furthest at resolve "+departure+" / "+passengerDeparture
                                +" mobs "+mobs.stream().map(Entity::position).toList());
            }
        }
    }
    void tick(ServerPlayer p) {
        tick++;
        // The embedded peer has no network listener driving ServerPlayer.doTick.
        if (guest!=null && guest.player().isAlive()) guest.player().doTick();
        switch(tick) {
            case 1 -> {
                move(p,0,0,0,0);
                eq(ModAttributes.value(p,"spell_power"),1.30,"spell traces");
                eq(ModAttributes.value(p,"dark_power"),1.30,"dark traces");
                eq(ModAttributes.value(p,"dark_damage_penetration"),.25,"dark pierce");
                eq(p.getAttributeValue(Attributes.ATTACK_DAMAGE),10,"major attack with Eclipse");
                eq(ModAttributes.value(p,"dodge_chance"),.2,"evasion traces");
                ok(!SpellCaster.castChain(p,RECALL,CastSource.PLAYER).succeeded(),"below 30 ghost denied");
                int before=spirit(p);
                target=add(p,.3,1.9);
                p.setOnGround(true);
                var recharge=net.combat_roll.api.CombatRoll.Attributes.RECHARGE.entry;
                eq(p.getAttributeBaseValue(recharge)/p.getAttributeValue(recharge),1.15,"roll duration +15 percent");
                var sweep=add(p,1,1.9);
                target.hurt(p.damageSources().generic(),40);
                sweep.hurt(p.damageSources().generic(),40);
                p.attack(target);
                ok(sweep.getHealth()<460,"sweeping melee hits through frames");
                sweep.discard();
                ok(target.getHealth()<460 && p.getMainHandItem().getDamageValue()==0,"real melee hit, Eclipse undamaged");
                eq(spirit(p),before+2,"melee +2 once for two victims");
                target.invulnerableTime=0;
                target.hurt(p.damageSources().playerAttack(p),800);
                eq(spirit(p),before+14,"kill additional ten");
                p.getAttribute(ModAttributes.get("mana_regen")).setBaseValue(0);
                // Start the regeneration clock afresh so the 24/25 boundary is independent of startup time.
                Fun10156.leave(p);
                charge(p,24);
                Mana.set(p,200);
                guarded=add(p,0,4);
                denied(p,"24 spirit");
                hp=spirit(p);
            }
            case 21 -> {
                eq(spirit(p),hp+1,"regen one per second");
                p.setHealth(10);
                p.heal(5);
                eq(p.getHealth(),15.25,"25 spirit gives five percent more actual healing");
                p.setHealth(p.getMaxHealth());
                Mana.set(p,84);
                denied(p,"84 mana");
                Mana.set(p,99);
                ok(!SpellCaster.cast(p,SOUL,CastSource.PLAYER,SpellTarget.EntityTarget.of(guarded)).succeeded(),
                        "soul denied one mana below cost");
                Mana.set(p,100);
                castSoul(p,guarded);
                eq(spirit(p),0,"25 spirit is sufficient");
                eq(Mana.get(p),0,"exactly 100 mana pays for soul");
                eq(SpellCaster.cooldown(p,SOUL),960,"48 second capture cooldown starts immediately");
                guarded.discard();
                fill(p);
                eq(ModAttributes.value(p,"healing_efficiency"),1.2,"healing");
                p.setHealth(10);
                p.heal(5);
                eq(p.getHealth(),16,"full spirit gives twenty percent more actual healing");
                p.setHealth(p.getMaxHealth());
                eq(p.getAttributeValue(Attributes.ATTACK_SPEED),1.1*1.44,"Eclipse with traces and 100 spirit");
                eq(p.getAttributeValue(Attributes.MOVEMENT_SPEED),.135,"movement");
                ok(!SpellCaster.castChain(p,TOLLS,CastSource.PLAYER).succeeded(),"800 mana required");
                p.getAttribute(ModAttributes.get("max_mana")).setBaseValue(850);
                fill(p);
                normal=arrow(p,p,5);
                flyingSpeed=p.getAbilities().getFlyingSpeed();
                chain(p,RECALL,null);
                eq(shade(p,Shade.BODY).getHealth(),350,"body hp");
                eq(spirit(p),0,"spirit spent");
                p.connection.teleport(.5,-58,-4.5,0,13);
                p.setOnGround(false);
                p.getAbilities().flying=true;
                p.onUpdateAbilities();
                target=add(p,0,6);
            }
            case 24 -> {
                ok(p.getAbilities().mayfly,"flight granted");
                ok(p.getAbilities().flying,"flying in open air");
                ok(p.noPhysics,"flight phases");
                var wall=net.minecraft.core.BlockPos.containing(.5,-58,-3);
                p.level().setBlockAndUpdate(wall,net.minecraft.world.level.block.Blocks.STONE.defaultBlockState());
                p.move(MoverType.SELF,new Vec3(0,0,3));
                ok(p.getZ()>-2,"flight passes through solid block");
                p.level().removeBlock(wall,false);
                eq(ModAttributes.value(p,"dark_damage_penetration"),.65,"ghost pierce");
                eq(ModAttributes.value(p,"healing_efficiency"),1.2,"ghost counts as full spirit");
                eq(ModAttributes.value(p,"dodge_chance"),1,"ghost dodge capped at 100 percent");
                eq(p.getAbilities().getFlyingSpeed()/flyingSpeed,2,"ghost doubles flight at 100 energy");
                ok(!SpellCaster.cast(p,SOUL,CastSource.PLAYER,SpellTarget.EntityTarget.of(target)).succeeded(),"other skills blocked");
                target.hurt(p.damageSources().playerAttack(p),10);
                eq(target.getHealth(),483.5,"melee converted to dark");
                eq(spirit(p),0,"ghost gains nothing");
                var victim=add(p,4,7);
                victim.hurt(p.damageSources().arrow(normal,p),10);
                eq(victim.getHealth(),490,"a previously fired arrow stays physical during ghost form");
                normal.discard();
                slow=arrow(p,p,-3);
                p.connection.teleport(.5,-59,5,180,16);
            }
            case 32 -> {
                frame="fun-ghost";
            }
            case 38 -> p.connection.teleport(.5,-59,-53.5,0,0);
            case 40 -> {
                double distance=p.distanceTo(shade(p,Shade.BODY));
                ok(distance<=48 && distance>47,"leash limited to 48, actual "+distance+" at "+p.position());
            }
            case 41 -> {
                eq(energy(p),1940,"exact ghost drain");
                eq(p.getAbilities().getFlyingSpeed()/flyingSpeed,1.97,"remaining energy scales flight");
                chain(p,RECALL,null);
                eq(spirit(p),48,"return floors half remaining");
                eq(p.distanceToSqr(HOME),0,"return body location");
                ok(!p.noPhysics && !p.getAbilities().flying,"flight cleaned");
                eq(p.getAbilities().getFlyingSpeed(),flyingSpeed,"original flight speed restored");
                eq(SpellCaster.chainCooldown(p,RECALL),200,"recall cooldown");
                var victim=add(p,-2,7);
                victim.hurt(p.damageSources().arrow(slow,p),10);
                eq(victim.getHealth(),483.5,"ghost arrow keeps dark type and penetration after recall");
                slow.discard();
                frame=null;
                clear();
                move(p,0,0,0,0);
                bare=add(p,-3,5);
                armored=add(p,3,5);
                for (var mob:List.of(bare,armored)) mob.getAttribute(Attributes.KNOCKBACK_RESISTANCE).setBaseValue(0);
                armored.setItemSlot(EquipmentSlot.FEET,Items.NETHERITE_BOOTS.getDefaultInstance());
            }
            case 44 -> {
                fill(p);
                eq(armored.getAttributeValue(Attributes.KNOCKBACK_RESISTANCE),.1,"netherite boots actual attribute");
                for (var mob:List.of(bare,armored)) mob.setDeltaMovement(Vec3.ZERO);
                target=add(p,0,5);
                rear=add(p,0,9);
                move(p,0,0,0,6);
                ok(SpellCaster.cast(p,SOUL,CastSource.PLAYER).succeeded(),"crosshair capture");
                eq(spirit(p),75,"soul cost");
                eq(Mana.get(p),850,"soul mana");
                var soul=shade(p,Shade.SOUL);
                eq(soul.getHealth(),100,"soul hp");
                soul.hurt(p.damageSources().playerAttack(p),10);
                eq(soul.getHealth(),98,"physical resistance");
                eq(target.getHealth(),498,"transfer actual hp");
                soul.invulnerableTime=0;
                soul.hurt(DamageHelper.source(p.level(),ModDamageTypes.LIGHT,null,p,p,null),10);
                eq(soul.getHealth(),95,"light and magic stack");
                eq(target.getHealth(),495,"second soul transfer is paid in full");
                soul.invulnerableTime=0;
                soul.hurt(p.damageSources().playerAttack(p),5);
                eq(target.getHealth(),494,"smaller transfer ignores owner frames");
                ok(target.invulnerableTime>10,"protected owner retains frames");
                soul.invulnerableTime=0;
                soul.hurt(p.damageSources().mobAttack(target),10);
                eq(soul.getHealth(),90,"owner hit doubled");
                target.invulnerableTime=0;
                target.hurt(p.damageSources().playerAttack(p),10);
                eq(target.getHealth(),481,"30 percent bonus");
                frame=null;
            }
            case 45 -> {
                eq(Math.abs(armored.getDeltaMovement().x / bare.getDeltaMovement().x),.9,"one netherite piece leaves 90% pull");
                eq(rear.getDeltaMovement().z,0,"full resistance stops pull");
                rear.discard();
                bare.discard();
                armored.discard();
            }
            case 57 -> {
                frame="fun-soul";
            }
            case 64 -> {
                eq(shade(p,Shade.SOUL).getHealth(),85,"5 percent max per second");
                eq(target.getAttributeValue(Attributes.MOVEMENT_SPEED),target.getAttributeBaseValue(Attributes.MOVEMENT_SPEED)*.7,"slow");
                target.teleportTo(.5,-60,17.5);
            }
            case 66 -> {
                eq(target.getHealth(),459.75,"break transfers quarter");
                ok(Math.abs(target.getZ()-11.5)<.3 && target.hasEffect(ContentEffects.STUN),"midpoint and forced stun");
                eq(target.getAttributeValue(Attributes.MOVEMENT_SPEED),target.getAttributeBaseValue(Attributes.MOVEMENT_SPEED),"slow removed");
                clear();
                fill(p);
                move(p,0,0,0,0);
                target=add(p,0,2);
                castSoul(p,target);
                verifyLanding(p);
                chain(p,RETURN,null);
                ok(SpellCaster.isCasting(p),"passage chant");
            }
            case 74 -> frame="fun-chant";
            case 81 -> ok(p.distanceToSqr(HOME)<1,"not moved at 15 ticks");
            case 83 -> {
                ok(p.getZ()>15 && p.getZ()<17.3,"blocked by another actor "+p.position());
                eq(p.position().distanceTo(predicted),0,"server arrives on predicted ring through grass");
                p.level().removeBlock(GRASS,false);
                p.level().removeBlock(GRASS.south(),false);
                ok(spirit(p)>=50 && spirit(p)<=51,"soul and passage cost 25 spirit each "+spirit(p));
                ok(target.distanceTo(p)<3 && target.getHealth()<475,"carried and struck");
                eq(target.getHealth(),475-(p.getAttributeValue(Attributes.ATTACK_DAMAGE)*2.6*1.69)*1.25,
                        "arrival hit stacks with full soul break");
                ok(target.getEffect(ContentEffects.STUN)!=null && target.getEffect(ContentEffects.STUN).getDuration()<=40,"only arrival stun");
                ok(p.hasEffect(MobEffects.DAMAGE_BOOST) && p.hasEffect(MobEffects.DIG_SPEED),"arrival buffs");
                ok(p.getEffect(MobEffects.DAMAGE_BOOST).getAmplifier()==2 &&
                        p.getEffect(MobEffects.DIG_SPEED).getAmplifier()==4 &&
                        p.getEffect(MobEffects.DAMAGE_BOOST).getDuration()>=398 &&
                        p.getEffect(MobEffects.DIG_SPEED).getDuration()>=398,"strength III and haste V for 20 seconds");
                chain(p,RETURN,null);
                eq(p.distanceToSqr(HOME),0,"second passage instant return");
                eq(Mana.get(p),765,"only first passage charged");
                clear();
                p.removeEffect(MobEffects.DAMAGE_BOOST);
                p.removeEffect(MobEffects.DIG_SPEED);
                fill(p);
                target=add(p,0,5);
                crossingEnemy=add(p,0,3);
                crossingEnemy.setHealth(15);
                extra=add(p,0,1.6);
                extra.setHealth(11);
                guarded=add(p,0,8.6);
                guarded.setHealth(18);
                atThreshold=add(p,0,7);
                atThreshold.setHealth(30);
                chain(p,SWAP,SpellTarget.EntityTarget.of(target));
                eq(spirit(p),75,"mirror 25 spirit");
                eq(Mana.get(p),865,"mirror 85 mana");
                frame=null;
            }
            case 110 -> {
                move(p,-2,0,-22,6);
                frame="fun-mirror";
            }
            case 122 -> {
                move(p,0,0,0,0);
            }
            case 91 -> guarded.hurt(p.damageSources().generic(),5);
            case 95 -> {
                eq(shade(p,Shade.MIRROR).getZ(),10.5,"symmetric image");
                ok(!crossingEnemy.isAlive(),"death line executed the other enemy at 15 HP");
                ok(!extra.isAlive(),"two executions in the same pulse");
                ok(!guarded.isAlive(),"protected enemy executed through frames");
                ok(spirit(p)>=85 && spirit(p)<=86,"one kill award for three simultaneous executions "+spirit(p));
                guarded.discard();
                crossingEnemy=null;
                ok(atThreshold.isAlive() && atThreshold.getHealth()<30,
                        "exactly three times attack takes a normal line hit, no execution");
                atThreshold.discard();
                eq(lineDamage,10*.6*1.3*1.3*1.25,"death line dark hit on locked target");
                eq(executionDamage,39,"all remaining HP amounts reach locked target as true damage");
                eq(target.getHealth(),500-39-10*.6*DARK,"one line and three transfers in full");
                ok(!SpellCaster.castChain(p,SWAP,CastSource.PLAYER).succeeded(),"early swap denied");
            }
            case 124 -> {
                eq(target.getHealth(),461-3.6*10*DARK,"line ramps in 20 point steps");
                hp=target.getHealth();
                chain(p,SWAP,null);
                eq(hp-target.getHealth(),2.5*10*DARK,"full swap after latest line pulse");
                eq(p.getZ(),10.5,"swap");
                eq(shade(p,Shade.MIRROR).getZ(),.5,"image switched");
                move(p,0,10,180,5);
                frame="fun-swap";
            }
            case 126 -> {
                ok(!SpellCaster.castChain(p,SWAP,CastSource.PLAYER).succeeded(),"swap interval enforced");
                hp=target.getHealth();
                var image=shade(p,Shade.MIRROR);
                p.setShiftKeyDown(true);
                chain(p,SWAP,null);
                ok(p.swinging && p.swingingArm==InteractionHand.MAIN_HAND,"equipped player joins the mirror swing");
                p.setShiftKeyDown(false);
                ok(image.isRemoved(),"finishing pose keeps no server mirror");
                eq(hp-target.getHealth(),8*10*DARK,"both cuts in full after swap");
                ok(target.invulnerableTime>10 && !target.hurt(p.damageSources().generic(),90),
                        "two cuts leave combined protection for the next attack");
                ok(SpellCaster.chainCooldown(p,SWAP)>0,"finisher available during swap cooldown");
            }
            case 147, 152 -> {
                clear();
                move(p,0,0,0,0);
                fill(p);
                target=add(p,0,5);
                chain(p,SWAP,SpellTarget.EntityTarget.of(target));
                if (tick==152) target.hurt(p.damageSources().generic(),90);
                hp=target.getHealth();
                p.setShiftKeyDown(true);
                chain(p,SWAP,null);
                p.setShiftKeyDown(false);
                eq(hp-target.getHealth(),8*10*DARK,
                        tick==147 ? "unprotected target takes both full 400 percent cuts" : "both full cuts after a stronger prior hit");
            }
            case 165 -> {
                clear();
                move(p,0,0,0,0);
                fill(p);
                chain(p,RECALL,null);
                shade(p,Shade.BODY).hurt(p.damageSources().genericKill(),Float.MAX_VALUE);
            }
            case 167 -> {
                ok(!ghost(p) && ActionRestrictions.stunned(p),"broken body locks actions");
                ok(!wave(p),"a destroyed double locks the weapon skill");
                eq(spirit(p),0,"broken body no refund");
            }
            case 262 -> {
                fill(p);
                p.setItemInHand(InteractionHand.OFF_HAND,Items.TOTEM_OF_UNDYING.getDefaultInstance());
                p.invulnerableTime=0;
                p.hurt(p.damageSources().generic(),1000);
                ok(p.isAlive() && p.getOffhandItem().isEmpty() && reprieve(p)==0 && spirit(p)==100,
                        "vanilla totem precedes spirit reprieve");
                for (var effect:List.of(MobEffects.REGENERATION,MobEffects.ABSORPTION,MobEffects.FIRE_RESISTANCE))
                    p.removeEffect(effect);
                p.setAbsorptionAmount(0);
                p.setHealth(p.getMaxHealth());
            }
            case 267 -> {
                ok(!ActionRestrictions.stunned(p),"lock expires");
                fill(p);
                p.invulnerableTime=0;
                p.hurt(p.damageSources().generic(),1000);
                ok(p.isAlive() && p.getHealth()==p.getMaxHealth() && spirit(p)==0 && reprieve(p)==12000,"lethal rescue");
                fill(p);
                target=add(p,0,5);
                target.getAttribute(Attributes.MAX_HEALTH).setBaseValue(1000);
                target.setHealth(1000);
                var knell=(SpellIndicator.Layout)KNELL.get();
                for (int stage=0;stage<=7;stage++) {
                    SpellTarget preview=stage==7 ? new SpellTarget.PositionTarget(HOME.add(0,0,6)) :
                            KNELL.get().previewTarget(p,1,stage);
                    var areas=knell.previewAreas(p,preview,0);
                    var shape=areas.getFirst().indicator();
                    ok(areas.size()==1 && KNELL.get().targetRule().indicators().isEmpty() &&
                            (stage==0 || stage==7 ? shape.shape()==SpellIndicator.Shape.RING &&
                            shape.radius()==(stage==0?12:16) :
                            shape.shape()==SpellIndicator.Shape.LINE && shape.radius()==8 && shape.width()==5),
                            "only current field or attack is previewed for segment "+stage);
                }
                chain(p,TOLLS,null);
                eq(Mana.get(p),150,"800 mana");
                eq(spirit(p),0,"100 spirit");
                for (int i=0;i<3;i++) add(p,-3-i,-1);
                extra=add(p,-10,0);
                guarded=add(p,3,0);
                normal=arrow(p,p,3);
                slow=arrow(p,target,-3);
                frame="fun-knell";
            }
            case 271 -> sample=normal.position().subtract(3,0,0);
            case 274 -> guarded.hurt(p.damageSources().generic(),10);
            case 278 -> {
                eq(guarded.getHealth(),490-3*DARK,"pre-existing frames allow the 30 percent pulse");
                eq(extra.getHealth(),500,"fifth and farther targets not locked");
                frame="fun-saving";
                ok(!SpellCaster.castChain(p,TOLLS,CastSource.PLAYER).succeeded(),"toll interval respects two seconds");
            }
            case 287 -> {
                eq(slow.position().add(3,0,0).distanceTo(sample),0,"20 slowed ticks match four full arrow steps");
                slow.discard();normal.discard();
                eq(target.getHealth(),1000-2*.3*10*1.69*1.25,"two field pulses");
                eq(extra.getHealth(),500,"four field locks stay fixed");
                eq(targets.stream().filter(e->!e.isRemoved() && e.getHealth()<e.getMaxHealth()).count(),4,
                        "four field enemies take damage");
                for (var e:targets) if (e!=target) e.discard();
                target.invulnerableTime=0;
                target.hurt(p.damageSources().playerAttack(p),20);
            }
            case 331,420 -> {
                rear=add(p,-1.85,6);
                if (tick==331) {
                    rear.setHealth(250);
                    rear.heal(125);
                } else {
                    rear.setHealth(480);
                    rear.heal(19);
                    rear.setHealth(489);
                }
            }
            case 307,347,387,427,467,507 -> {
                hp=target.getHealth();
                if (tick==307) {
                    slow=arrow(p,target,0);
                    slow.setPos(HOME.add(0,1,3));
                }
                var fresh=add(p,1.8,6);
                double expectedEcho=switch(tick) {
                    case 307 -> 12;
                    case 347 -> 80; // 60% of 250, capped at 8 x attack even after a heal
                    case 427 -> 18; // 20 and 10 committed losses in one tick
                    default -> 0;
                };
                chain(p,TOLLS,null);
                eq(500-fresh.getHealth(),(30+expectedEcho)*DARK,"unprotected slash base 300 percent plus echo");
                eq(DeathKnell.echo(p),expectedEcho,"echo cap, gross losses and no feedback from the bell");
                eq(DeathKnell.echoes(p).size(),(tick-267)/40,"one socket per swing including misses");
                if (tick==347 || tick==427) rear.discard();
                fresh.discard();
                if (tick==307) ok(slow.isRemoved(),"slash clears hostile arrow");
                eq(hp-target.getHealth(),(30+expectedEcho)*DARK,"full slash after field pulse, excludes bell loss");
                frame="fun-sweep";
            }
            case 310 -> frame="fun-edge-near";
            case 356 -> frame="knell-two";
            case 374 -> frame="knell-scale3";
            case 460 -> frame="knell-scale1";
            case 440 -> frame="knell-four";
            case 520 -> frame="knell-six";
            case 313 -> frame="fun-edge";
            case 547 -> {
                // Six full sweeps now leave less than the last toll. Keep the probe alive for the next pulse.
                target.heal(200);
                hp=target.getHealth();
                move(p,0,0,0,18);
                var fresh=add(p,2,4);
                guarded=add(p,-2,4);
                guarded.hurt(p.damageSources().generic(),200);
                chain(p,TOLLS,null);
                eq(hp-target.getHealth(),190,"last true hit stacks with field pulse");
                eq(fresh.getHealth(),310,"12 + 80 + 18 and strongest echo twice");
                eq(guarded.getHealth(),110,"last toll ignores larger prior attack");
                ok(SpellCaster.chainCooldown(p,TOLLS)>0,"ultimate cooldown");
                frame="fun-last";
            }
            case 554 -> frame="fun-ripple";
            case 560 -> {
                eq(hp-target.getHealth(),190+3*DARK,"field continues after seventh toll");
                ok(DeathKnell.active(p) && DeathKnell.echoes(p)==null,"seventh hides meter but keeps the field");
                oldCenter=target;
                hp=oldCenter.getHealth();
                for (var e:targets) if (e!=target) e.discard();
                move(p,24,0,0,0);
                slow=arrow(p,oldCenter,21);
                normal=arrow(p,oldCenter,-3);
                ok(p.getMainHandItem().is(RescueItems.ECLIPSE_SCYTHE),"player holds the selected weapon");
                fill(p);
                target=add(p,24,4);
                rear=add(p,24,7);
                target.hurt(p.damageSources().generic(),25);
                rear.hurt(p.damageSources().generic(),25);
                p.setShiftKeyDown(true);
                ok(wave(p),"sneak use fires enhanced Eclipse wave");
                var shot=p.level().getEntitiesOfClass(ScytheWave.class,p.getBoundingBox().inflate(3)).getFirst();
                eq(shot.radius(),1.2,"enhanced radius");
                eq(shot.getDeltaMovement().length(),1,"initial travel per tick");
                ok(shot.strong() && !shot.spectral(),"enhanced wave type");
                ok(shot.shouldRenderAtSqrDistance(32*32) && !shot.shouldRenderAtSqrDistance(65*65),
                        "wave visible at 32 blocks, culled beyond 64");
                ok(shot.getBoundingBoxForCulling().contains(shot.position().add(0,0,shot.radius())),
                        "leading edge inside visibility box");
                ok(!wave(p),"attack cooldown");
                p.setShiftKeyDown(false);
                eq(spirit(p),90,"strong spirit cost");
                eq(Mana.get(p),920,"strong mana cost");
            }
            case 564 -> frame="fun-shot";
            case 570 -> {
                eq(oldCenter.getHealth(),hp,"locked enemy at old center released after teleport");
                eq(slow.getZ()-HOME.z,.55*1.99,"hostile arrow at new position advances exactly twice");
                ok(normal.getZ()-HOME.z>5,"arrow at old center resumes full speed");
                slow.discard();
                normal.discard();
                frame="knell-moved";
            }
            case 572 -> ok(!wave(p),"Eclipse still recovering on tick 12");
            case 573 -> {
                eq(target.getHealth(),459.5-3*DARK,"strong wave front and moving field pulse");
                eq(rear.getHealth(),459.5-3*DARK,"strong wave through and moving field pulse");
                ok(spirit(p)<=91,"no strong refund");
                ok(wave(p),"normal wave after one attack interval");
                eq(p.level().getEntitiesOfClass(ScytheWave.class,p.getBoundingBox().inflate(3)).getFirst().radius(),.5,"normal radius");
                eq(Mana.get(p),910,"normal mana cost");
            }
            case 588 -> {
                eq(target.getHealth(),454.5-9*DARK,"normal wave plus three moving pulses");
                eq(rear.getHealth(),459.5-9*DARK,"normal stops, field keeps pulsing");
                ok(spirit(p)>=93 && spirit(p)<=94,"normal refund");
                fill(p);
                chain(p,RECALL,null);
                // The field hit at 587. Seed an independent vanilla hit, then keep its frames for the wave.
                target.invulnerableTime=0;
                target.hurt(p.damageSources().generic(),30);
                eq(target.getHealth(),424.5-9*DARK,"full 30 vanilla setup hit before spectral wave");
                ok(wave(p),"spectral wave");
                eq(energy(p),1940,"3 energy");
                eq(Mana.get(p),950,"free spectral wave");
            }
            case 591 -> ok(!wave(p),"spectral cooldown on tick 3");
            case 592 -> ok(!p.getCooldowns().isOnCooldown(RescueItems.ECLIPSE_SCYTHE.get()),"ghost 4 tick recovery");
            case 596 -> {
                eq(target.getHealth(),424.5-9*DARK-7*1.65,"ghost 70 percent dark");
                chain(p,RECALL,null);
                ok(p.getMainHandItem().is(RescueItems.ECLIPSE_SCYTHE) && p.getMainHandItem().getDamageValue()==0,
                        "no durability loss after all three attacks");
                clear();
                fill(p);
                target=add(p,24,4);
                castSoul(p,target);
                target.teleportTo(24.5,-60,32.5);
            }
            case 598 -> {
                ok(target.getZ()>31 && target.hasEffect(ContentEffects.STUN),"long escape no pull, still stunned");
                eq(target.getHealth(),475,"long escape damage");
                clear();
                guest=peer(p,"FunPeer");
                guest.player().setItemInHand(InteractionHand.MAIN_HAND,RescueItems.ECLIPSE_SCYTHE.toStack());
                ok(!owner(guest.player()) && !wave(guest.player()),"different character cannot cast an Eclipse wave");
                guest.player().setItemInHand(InteractionHand.MAIN_HAND,net.minecraft.world.item.ItemStack.EMPTY);
                var board=p.getScoreboard();
                party=board.addPlayerTeam("fun_party");
                board.addPlayerToTeam(p.getScoreboardName(),party);
                board.addPlayerToTeam(guest.player().getScoreboardName(),party);
                move(guest.player(),26.8,0,0,0);
                move(p,24,0,0,0);
            }
            case 600 -> {
                fill(p);
                target=add(p,24,5);
                castSoul(p,target);
                var soul=shade(p,Shade.SOUL);
                var partner=guest.player();
                ok(soul.hurt(partner.damageSources().playerAttack(partner),10),"ally can damage the extracted soul");
                eq(soul.getHealth(),98,"ally physical damage after resistance");
                eq(target.getHealth(),498,"ally transfers actual hit point loss");
                var incoming=net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(
                        new com.xxttcrystal.cube_tale_magic_lib.api.damage.DamageTransformEvent(p,
                                p.damageSources().mobAttack(target),10));
                eq(incoming.getAmount(),7,"captive deals 30 percent less to the actual caster");
                target.teleportTo(24.5,-60,32.5);
            }
            case 601 -> {
                eq(target.getHealth(),473.5,"escape stacks with allied transfer");
                clear();
            }
            case 602 -> {
                fill(p);
                // Keep a clear gap in the distance ordering despite drift during the 16-tick cast.
                for (double x:new double[]{22.8,25.2}) for (double z:new double[]{-.9,.9}) add(p,x,z);
                rear=add(p,24,-2.6);
                chain(p,RETURN,null);
            }
            case 619 -> {
                ok(p.getZ()>24 && guest.player().getZ()>24,"priority for furthest ally");
                ok(targets.stream().filter(e -> e.getZ()>20).count()==4 && rear.getZ()<0,
                        "capacity five, positions after crossing "+targets.stream().map(Entity::position).toList());
                chain(p,RETURN,null);
                ok(departure!=null && p.position().equals(departure),"caster returns exactly to "+departure+" / "+p.position());
                ok(passengerDeparture!=null && guest.player().position().equals(passengerDeparture),
                        "ally returns exactly to "+passengerDeparture+" / "+guest.player().position());
                clear();
                fill(p);
                chain(p,RETURN,null);
            }
            case 628 -> frame="fun-landing";
            case 636 -> {
                ok(guest.player().getZ()>24,"ally carried again");
                p.setShiftKeyDown(true);
                chain(p,RETURN,null);
                p.setShiftKeyDown(false);
                ok(p.getZ()<1 && guest.player().getZ()>24,"sneak returns solo");
                var ally=guest.player();
                move(ally,-12,0,0,0);
                try { CharacterSelection.setCharacter(ally,Characters.FUN,true); }
                catch (Exception failure) { throw new AssertionError(failure); }
                ally.getAttribute(ModAttributes.get("max_mana")).setBaseValue(850);
                p.removeEffect(MobEffects.DAMAGE_BOOST);
                p.removeEffect(MobEffects.DIG_SPEED);
                fill(p);
                chain(p,TOLLS,null);
                ok(p.isAlive(),"second cast accepted");
            }
            case 638,641 -> {
                var ally=guest.player();
                fill(ally);
                chain(ally,TOLLS,null);
                SpellPipeline.cancelCharacterChain(ally,TOLLS,CastEndReason.INTERRUPTED_CONDITION);
            }
            case 644 -> {
                var ally=guest.player();
                fill(ally);
                chain(ally,TOLLS,null);
                ok(ally.isAlive(),"third activation allowed without operator reset");
            }
            case 646 -> {
                var hero=guest.player();
                var board=p.getScoreboard();
                boolean pvp=p.server.isPvpAllowed();
                board.removePlayerFromTeam(hero.getScoreboardName(),party);
                try {
                    p.server.setPvpAllowed(true);
                    move(p,-12,-5,0,0);
                    fill(p);
                    var cast=SpellCaster.cast(p,SOUL,CastSource.PLAYER,SpellTarget.EntityTarget.of(hero));
                    ok(cast.succeeded(),"capture selected hero "+cast.failure());
                    if (cast.succeeded()) {
                        var soul=shade(p,Shade.SOUL);
                        eq(soul.getHealth(),20,"selected hero always yields a 20 HP soul");
                        soul.discard();
                    }
                } finally {
                    p.server.setPvpAllowed(pvp);
                    board.addPlayerToTeam(hero.getScoreboardName(),party);
                    move(p,24,0,0,0);
                }
            }
            // Inspect the other player's image from outside the line. Both chains remain live.
            case 650 -> {
                var ally=guest.player();
                fill(ally);
                target=add(p,-12,5);
                chain(ally,SWAP,SpellTarget.EntityTarget.of(target));
                inspecting=true;
                move(p,-12,6,-5,9);
            }
            case 658 -> frame="reaper-front";
            case 662 -> move(p,-8,10,86,8);
            case 670 -> frame="reaper-side";
            case 674 -> move(p,-9,7,45,8);
            case 682 -> frame="reaper-quarter";
            case 685 -> move(p,-12,6,0,9);
            case 690 -> frame="reaper-face";
            case 692 -> move(p,-12,14,180,8);
            case 698 -> frame="reaper-back";
            case 703 -> {
                inspecting=false;
                frame=null;
                target.hurt(p.damageSources().genericKill(),Float.MAX_VALUE);
                ok(!target.isAlive(),"mirror target died");
            }
            case 704 -> { inspecting=true; move(p,-16,10,-90,8); }
            case 707 -> frame="reaper-weapon";
            case 708 -> move(guest.player(),-11,0,0,0);
            case 712 -> {
                var image=shade(p,Shade.MIRROR);
                eq(image.getX(),HOME.x-13,"dead target freezes pivot x");
                eq(image.getZ(),HOME.z+10,"dead target freezes pivot z");
                move(p,-13,14,180,8);
            }
            case 719 -> frame="reaper-cloak";
            case 721 -> {
                inspecting=false;
                frame=null;
                move(p,24,0,0,0);
            }
            case 740 -> {
                var other=guest.player();
                ok(other.getMainHandItem().is(RescueItems.ECLIPSE_SCYTHE),"observer can see the other player's Eclipse");
                Mob enemy=add(p,-11,2);
                float before=enemy.getHealth();
                other.attack(enemy);
                other.swing(net.minecraft.world.InteractionHand.MAIN_HAND);
                ok(enemy.getHealth()<before,"observed peer actually landed a melee hit");
            }
            case 753 -> {
                // Only the moving field can hit through the wall.
                move(p,42,0,0,0);
                fill(p);
                var stone=Blocks.STONE.defaultBlockState();
                p.level().setBlockAndUpdate(WALL,stone);
                guarded=add(p,42,7);
                ok(wave(p),"launch against real stone");
            }
            case 761 -> {
                eq(guarded.getHealth(),500-3*DARK,"only field pulse reaches through the wall");
                ok(p.level().getEntitiesOfClass(ScytheWave.class,p.getBoundingBox().inflate(24)).isEmpty(),"wave shattered on stone");
                frame="fun-wall";
            }
            case 769 -> {
                guarded.discard();
                p.level().removeBlock(WALL,false);
                ok(wave(p),"launch down empty lane");
            }
            case 787 -> ok(!p.level().getEntitiesOfClass(ScytheWave.class,p.getBoundingBox().inflate(24)).isEmpty(),
                    "wave still flying before range");
            case 791 -> {
                ok(p.level().getEntitiesOfClass(ScytheWave.class,p.getBoundingBox().inflate(24)).isEmpty(),"wave faded at range");
                frame="fun-wave-end";
            }
            case 800 -> {
                clear();
                guarded=add(p,42,4);
                guarded.hurt(p.damageSources().generic(),20);
                ok(wave(p),"normal wave into existing hurt protection");
            }
            case 806 -> {
                eq(guarded.getHealth(),475-3*DARK,"a 50 percent wave and the field bypass protection");
                guarded.discard();
            }
            case 813 -> {
                fill(p);
                target=add(p,42,5);
                target.getAttribute(Attributes.MAX_HEALTH).setBaseValue(1000);
                target.setHealth(1000);
                extra=add(p,42,2);
                guarded=add(p,42,8);
                guarded.setHealth(22);
                chain(p,SWAP,SpellTarget.EntityTarget.of(target));
            }
            case 820 -> {
                target.invulnerableTime=0;
                target.hurt(p.damageSources().generic(),100);
                eq(target.getHealth(),900-3*DARK,"full 100 vanilla setup hit before mirror");
            }
            case 824 -> {
                ok(!guarded.isAlive(),"unprotected victim executed");
                eq(target.getHealth(),878-6*DARK,"line and transfer paid over stronger hit");
                eq(extra.getHealth(),500-9*DARK,"another victim starts at 60 percent plus a pulse");
                extra.teleportTo(48.5,-60,2.5);
            }
            case 834 -> eq(target.getHealth(),878-17*DARK,"full line advances streak alongside the field");
            case 868 -> extra.teleportTo(42.5,-60,2.5);
            case 874 -> eq(extra.getHealth(),500-30*DARK,"six pulses do not keep the death line streak active");
            case 904 -> eq(target.getHealth(),878-138*DARK,"death line ramps to 160 percent plus eight extra pulses");
            case 935 -> {
                ok(reprieve(p)>0,"original reprieve still cooling down");
                Fun10156.refresh(p);
                fill(p);
                var victim=add(p,46,-2);
                castSoul(p,victim);
                p.invulnerableTime=0;
                p.hurt(p.damageSources().generic(),1000);
                eq(p.getHealth()/p.getMaxHealth(),.75,"75 spirit restores precisely 75 percent after lethal damage");
                ok(reprieve(p)==12000 && spirit(p)==0,"partial reprieve spends all and starts ten minutes");
                victim.discard();
            }
            case 975 -> {
                ok(p.level().getEntitiesOfClass(Shade.class,p.getBoundingBox().inflate(24),
                        e->e.kind()==Shade.MIRROR).isEmpty(),"mirror expires after eight seconds");
                clear();
            }
            case 980 -> {
                move(p,42,0,0,11);
                fill(p);
                var grass=WALL.below().north(2);
                p.level().setBlockAndUpdate(grass,Blocks.SHORT_GRASS.defaultBlockState());
                predicted=Crossing.landing(p);
                ok(predicted.z>8 && predicted.z<10,"downward aim reaches floor past grass "+predicted);
                chain(p,RETURN,null);
            }
            case 990 -> frame="fun-ring-only";
            case 997 -> {
                eq(p.position().distanceTo(predicted),0,"floor-target ring matches actual release");
                chain(p,RETURN,null);
                eq(SpellCaster.chainCooldown(p,RETURN),600,"thirty second passage cooldown");
                p.level().removeBlock(WALL.below().north(2),false);
            }
            case 998 -> {
                move(p,42,0,0,0);
                fill(p);
                target=oversized(p,44,0);
                eq(target.getMaxHealth(),6001,"modded enemy fixture");
                chain(p,RETURN,null);
            }
            case 1015 -> {
                ok(p.getZ()>24 && target.getZ()<1,"uncaptured 6001 HP enemy exceeds capacity");
                chain(p,RETURN,null);
                fill(p);
                move(p,42,0,0,0);
                castSoul(p,target);
                eq(shade(p,Shade.SOUL).getHealth(),1000,"soul capped at 1000");
                extra=add(p,39.3,0);
                chain(p,RETURN,null);
            }
            case 1032 -> {
                ok(target.getZ()>24 && extra.getZ()<1,"extracted enemy uses all five units");
                ok(target.getHealth()<=5751 && target.getEffect(ContentEffects.STUN)!=null &&
                        target.getEffect(ContentEffects.STUN).getDuration()<=40,"carried boss only pays break damage and arrival stun");
                chain(p,RETURN,null);
                clear();
            }
            case 684,724,764,804,844,884 -> {
                chain(guest.player(),TOLLS,null);
                ok(guest.player().isAlive(),"peer survives until seventh");
            }
            case 924 -> {
                var ally=guest.player();
                chain(ally,TOLLS,new SpellTarget.PositionTarget(ally.position()));
                ok(ally.isAlive(),"third activation ends without killing the caster");
                ok(p.isAlive(),"another field remains active");
            }
            case 926 -> {
                p.getScoreboard().removePlayerTeam(party);
                p.server.getPlayerList().remove(guest.player());
                guest.embedded().finishAndReleaseAll();
                guest=null;
            }
            case 1035 -> ok(p.isAlive(),"alive before 20 seconds");
            case 1038 -> {
                ok(p.isAlive(),"second activation times out without killing the caster");
                ok(!DeathKnell.active(p) && DeathKnell.echoes(p)==null,"timeout clears field and private notes");
                Fun10156.leave(p);
                SpellCaster.clearCooldowns(p);
                p.setGameMode(net.minecraft.world.level.GameType.CREATIVE);
                move(p,42,0,0,0);
                Mana.set(p,900);
                eq(spirit(p),0,"creative starts without spirit");
                chain(p,RECALL,null);
                eq(energy(p),2000,"creative ghost gets independent full energy");
                chain(p,RECALL,null);
                eq(spirit(p),0,"creative recall never mints spirit");
                p.setShiftKeyDown(true);
                ok(wave(p),"creative strong wave without spirit");
                p.setShiftKeyDown(false);
                target=add(p,42,6);
                castSoul(p,target);
                chain(p,SWAP,SpellTarget.EntityTarget.of(target));
                p.setShiftKeyDown(true);
                chain(p,SWAP,null);
                p.setShiftKeyDown(false);
                chain(p,TOLLS,null);
                eq(spirit(p),0,"zero-spirit creative activations");
                SpellPipeline.cancelCharacterChain(p,TOLLS,CastEndReason.INTERRUPTED_CONDITION);
                clear();
                Fun10156.leave(p);
                charge(p,32);
                SpellCaster.clearCooldowns(p);
                chain(p,RECALL,null);
                eq(spirit(p),32,"creative ghost preserves existing spirit");
                chain(p,RECALL,null);
                chain(p,RETURN,null);
            }
            case 1055 -> {
                ok(p.getZ()>23,"creative passage finished channel");
                eq(spirit(p),32,"creative passage and recall preserve spirit");
                chain(p,RETURN,null);
                p.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
                p.removeEffect(MobEffects.DAMAGE_BOOST);
                p.removeEffect(MobEffects.DIG_SPEED);
                move(p,42,0,0,0);
                p.getCooldowns().removeCooldown(RescueItems.ECLIPSE_SCYTHE.get());
                target=add(p,42,4);
                rear=add(p,42,8);
                target.setHealth(2);
                rear.setHealth(2);
                p.setShiftKeyDown(true);
                ok(wave(p),"survival piercing wave after leaving creative");
                p.setShiftKeyDown(false);
                eq(spirit(p),22,"survival fee restored");
            }
            case 1066 -> {
                ok(!target.isAlive() && !rear.isAlive(),"same wave kills on separate ticks");
                eq(spirit(p),33,"one kill refund plus natural regeneration for a piercing wave");
                clear();
            }
            // Wait until the last two piercing shots have reached their 20-block range.
            case 1082 -> {
                ok(darkHits>20 && transfers>=5 && waves>=4,"real contacts sampled: dark "+darkHits+
                        ", true "+transfers+", waves "+waves);
                eq(respectedFrames,0,"all Fun spells and waves bypass existing hurt cooldown");
                move(p,0,0,0,9);
                guest=peer(p,"FunWitness");
                var other=guest.player();
                try { CharacterSelection.setCharacter(other,Characters.FUN,true); }
                catch (Exception failure) { throw new AssertionError(failure); }
                move(other,0,3.4,180,0);
                other.setItemInHand(InteractionHand.MAIN_HAND,RescueItems.ECLIPSE_SCYTHE.toStack());
                other.setItemInHand(InteractionHand.OFF_HAND,Items.GOLDEN_APPLE.getDefaultInstance());
                for (var item:com.xxttcrystal.cube_tale_magic_lib.item.WovenArmor.OUTFITS.getFirst().pieces())
                    other.setItemSlot(item.get().getEquipmentSlot(),item.toStack());
                inspecting=true;
            }
            case 1096 -> frame="ghost-before";
            case 1100 -> {
                var other=guest.player();
                fill(other);
                chain(other,RECALL,null);
                move(other,0,3.4,180,0);
                // Separate the substitute from the player silhouette for the observer.
                shade(other,Shade.BODY).teleportTo(7.5,-60,4.5);
                ok(energy(other)>0,"remote wearer entered ghost form");
            }
            case 1116 -> frame="ghost-woven";
            case 1122 -> move(p,-3,3.4,-90,9);
            case 1134 -> frame="ghost-side";
            case 1138 -> {
                var other=guest.player();
                move(p,0,0,0,9);
                for (var item:List.of(Items.DIAMOND_HELMET,Items.DIAMOND_CHESTPLATE,Items.DIAMOND_LEGGINGS,Items.DIAMOND_BOOTS)) {
                    var armor=(net.minecraft.world.item.ArmorItem)item;
                    other.setItemSlot(armor.getEquipmentSlot(),item.getDefaultInstance());
                }
            }
            case 1152 -> frame="ghost-diamond";
            case 1156 -> {
                var other=guest.player();
                for (var slot:List.of(EquipmentSlot.HEAD,EquipmentSlot.CHEST,EquipmentSlot.LEGS,EquipmentSlot.FEET))
                    other.setItemSlot(slot,net.minecraft.world.item.ItemStack.EMPTY);
                other.setItemInHand(InteractionHand.MAIN_HAND,Items.DIAMOND_SWORD.getDefaultInstance());
                other.setItemInHand(InteractionHand.OFF_HAND,RescueItems.ECLIPSE_SCYTHE.toStack());
            }
            case 1171 -> frame="ghost-bare";
            case 1175 -> {
                chain(guest.player(),RECALL,null);
                move(guest.player(),0,3.4,180,0);
            }
            case 1190 -> frame="ghost-after";
            case 1195 -> {
                p.server.getPlayerList().remove(guest.player());
                guest.embedded().finishAndReleaseAll();
                guest=null;
                inspecting=false;
                move(p,0,0,0,0);
                fill(p);
                chain(p,RECALL,null);
                move(p,0,7,0,0);
            }
            case 1210 -> frame="ghost-grip";
            case 1213 -> p.setItemInHand(InteractionHand.OFF_HAND,Items.GOLDEN_APPLE.getDefaultInstance());
            case 1226 -> frame="ghost-first";
            case 1242 -> frame="ghost-self";
            case 1246 -> {
                p.setItemInHand(InteractionHand.MAIN_HAND,Items.DIAMOND_SWORD.getDefaultInstance());
                p.setItemInHand(InteractionHand.OFF_HAND,RescueItems.ECLIPSE_SCYTHE.toStack());
            }
            case 1260 -> frame="ghost-offhand";
            case 1264 -> {
                p.setItemInHand(InteractionHand.MAIN_HAND,Items.SHIELD.getDefaultInstance());
                p.setItemInHand(InteractionHand.OFF_HAND,Items.GRASS_BLOCK.getDefaultInstance());
            }
            case 1278 -> frame="ghost-block";
            case 1281 -> {
                chain(p,RECALL,null);
                ok(!apparition(p),"normal player after ghost hand tests");
            }
            case 1294 -> frame="ghost-normal";
            case 1298 -> done=true;
        }
    }
}
