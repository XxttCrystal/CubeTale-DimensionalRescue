package com.xxttcrystal.cube_tale_rescue_smoke;

import com.xxttcrystal.cube_tale_dimensional_rescue.DimensionalRescue;
import com.xxttcrystal.cube_tale_dimensional_rescue.api.Characters;
import com.xxttcrystal.cube_tale_dimensional_rescue.character.*;
import com.xxttcrystal.cube_tale_dimensional_rescue.item.RescueItems;
import com.xxttcrystal.cube_tale_dimensional_rescue.medical.*;
import com.xxttcrystal.cube_tale_dimensional_rescue.white.*;
import com.xxttcrystal.cube_tale_dimensional_rescue.spell.StillClarity;
import com.xxttcrystal.cube_tale_magic_lib.api.spell.*;
import com.xxttcrystal.cube_tale_magic_lib.api.vitality.Vitality;
import com.xxttcrystal.cube_tale_magic_lib.mana.Mana;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.SoundEventListener;
import net.minecraft.client.sounds.WeighedSoundEvents;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.scores.PlayerTeam;
import java.util.*;
import team.creative.playerrevive.server.PlayerReviveServer;
import team.creative.playerrevive.PlayerRevive;
import com.xxttcrystal.cube_tale_magic_lib.api.effect.PlayerRescue;
import java.util.function.BiConsumer;
import static com.xxttcrystal.cube_tale_dimensional_rescue.medical.Strategies.*;

final class StrategiesReview implements SoundEventListener {
    static final Set<Integer> SHOTS=Set.of(19,48,68,92,119,144,159,180,208,296);
    private final BiConsumer<Boolean,String> check;
    private IceActiveSmoke.Peer one,two,three;
    private ServerPlayer a,b,c;
    private Mob enemy;
    private PlayerTeam team;
    private boolean original;
    private com.mojang.authlib.GameProfile guest;
    private int frozen;
    private final Map<String,Integer> sounds = new HashMap<>();
    StrategiesReview(BiConsumer<Boolean,String> check) { this.check=check; }
    private void ok(boolean pass,String label) { check.accept(pass,label); }
    private void cast(CastResult result,String label) { ok(result.succeeded(),label+(result.succeeded()?"":" "+result)); }
    private static void place(ServerPlayer p,double x,double z) {
        p.connection.teleport(x,-60,z,0,0);
        p.setYHeadRot(0);p.setYBodyRot(0);
    }
    private static CastResult mark(ServerPlayer p,ServerPlayer q) {
        return SpellCaster.castChain(p,RESCUE,CastSource.PLAYER,SpellTarget.EntityTarget.of(q));
    }
    private static CastResult collect(ServerPlayer p) {
        return SpellCaster.castChain(p,RESCUE,CastSource.PLAYER);
    }

    // SoundEngine calls this after resolving a non-empty sample, even with muted master output.
    @Override public void onPlaySound(SoundInstance sound, WeighedSoundEvents event, float range) {
        var id = sound.getLocation();
        if (id.equals(SoundEvents.ENDER_DRAGON_GROWL.getLocation())) {
            sounds.merge("growl",1,Integer::sum);
        } else if (id.equals(SoundEvents.BREEZE_SHOOT.getLocation()) || id.equals(SoundEvents.TRIPWIRE_CLICK_ON.getLocation())) {
            sounds.merge("old_muzzle",1,Integer::sum);
        } else if (id.getNamespace().equals(DimensionalRescue.MOD_ID) && id.getPath().startsWith("bingtang.")) {
            String name = id.getPath().substring("bingtang.".length());
            var file = sound.getSound().getPath();
            ok(file.equals(DimensionalRescue.id("sounds/bingtang/"+name+".ogg")), id+" resolved "+file);
            // All three throws originate at z=0.5 and land near the cow at z=6.
            if (name.equals("denial")) ok(sound.getZ()>1.5,"denial at impact z="+sound.getZ());
            sounds.merge(name,1,Integer::sum);
        }
    }

    private void heard(String name,int expected,int tick) {
        int actual = sounds.getOrDefault(name,0);
        ok(actual==expected,"client "+name+" at tick "+tick+" expected "+expected+", heard "+actual);
    }

    boolean audioStep(Minecraft mc,int tick) {
        switch (tick) {
            case 63 -> heard("denial",1,tick);
            case 77 -> heard("denial",2,tick);
            case 96 -> heard("growl",0,tick); // Still chanting Meltdown.
            case 121 -> {
                heard("growl",1,tick);
                heard("injector_shot",1,tick);
                heard("old_muzzle",0,tick);
                heard("rebirth",0,tick); // Failed collection and marking stay silent.
            }
            case 145 -> {
                heard("rebirth",1,tick);
                heard("rebirth_return",0,tick);
            }
            case 210 -> {
                heard("rebirth",2,tick);
                heard("rebirth_return",1,tick); // Manual exit.
            }
            case 345 -> heard("rebirth_return",2,tick); // Timed exit.
            case 395 -> {
                // Count only the local draw sequence after the other players leave.
                sounds.remove("saw_switch");
                mc.player.getInventory().selected=1;
            }
            case 405 -> {
                heard("saw",0,tick);
                heard("saw_switch",1,tick);
                mc.player.swing(InteractionHand.MAIN_HAND);
            }
            case 415 -> {
                heard("saw",1,tick);
                heard("saw_switch",1,tick);
                mc.player.getInventory().selected=0;
            }
            case 425,445,465,485 -> {
                heard("saw_switch",1+(tick-425)/20,tick); // Leaving the saw stays silent.
                mc.player.getInventory().selected=1;
            }
            case 435,455,475,495 -> {
                heard("saw_switch",2+(tick-435)/20,tick);
                mc.player.getInventory().selected=2+(tick-435)/20;
            }
            case 505 -> {
                heard("saw_switch",5,tick);
                mc.player.getInventory().selected=0;
            }
            case 515 -> {
                heard("saw_switch",5,tick);
                mc.player.getInventory().selected=6;
            }
            case 525 -> {
                heard("saw_switch",5,tick);
                mc.player.getInventory().selected=3;
            }
            case 535 -> mc.player.getInventory().selected=0;
            case 545 -> {
                heard("saw_switch",5,tick);
                mc.player.getInventory().selected=1;
            }
            case 555 -> {
                heard("saw_switch",6,tick);
                mc.player.getInventory().selected=7;
            }
            case 565 -> {
                heard("saw",1,tick);
                heard("saw_switch",6,tick);
                heard("injector_shot",2,tick);
                heard("old_muzzle",0,tick);
                heard("aid",2,tick);
                heard("support",1,tick);
                heard("denial",3,tick);
                heard("defibrillator",1,tick);
                heard("growl",1,tick);
                heard("rebirth",3,tick);
                heard("rebirth_return",3,tick);
                return true;
            }
        }
        return false;
    }

    void tick(ServerPlayer p,int tick) {
        // Embedded peers have no ServerGamePacketListenerImpl tick. Run the normal player
        // update so effect durations, sealed guests and login recovery are actually exercised.
        if (tick>5 && tick<=392) {
            a.doTick();
            b.doTick();
            if (tick<=352 || tick>365) c.doTick();
        }
        switch(tick) {
            case 5 -> {
                original=PlayerRevive.CONFIG.bleedInSingleplayer;
                PlayerRevive.CONFIG.bleedInSingleplayer=true;
                p.setGameMode(GameType.SURVIVAL);
                place(p,.5,.5);
                ok(CharacterSkills.available(p).equals(ORDER.stream().map(h->h.get()).toList()),"five fixed skills");
                Mana.setWithOverflow(p,2200);
                ok(!SpellCaster.cast(p,AID,CastSource.PLAYER).succeeded() && Mana.get(p)==2200,"no target free");
                one=IceActiveSmoke.peer(p,"FirstPatient");
                two=IceActiveSmoke.peer(p,"SecondPatient");
                three=IceActiveSmoke.peer(p,"Visitor");
                a=one.player();b=two.player();c=three.player();
                try {
                    CharacterSelection.setCharacter(a,Characters.BINGTANG,true);
                    CharacterSelection.setCharacter(b,Characters.WHITE_MAGE,true);
                } catch(Exception ex) { throw new AssertionError(ex); }
                team=p.getScoreboard().addPlayerTeam("infirmary");
                for(var member:List.of(p,a,b,c)) p.getScoreboard().addPlayerToTeam(member.getScoreboardName(),team);
                place(a,.5,6);place(b,3.5,7);place(c,-3.5,3);
                a.setHealth(6);
                Vitality.grantAbsorption(a,5,5);
                Medicine.shield(a,4);
                Medicine.shield(a,4);
                ok(a.getAbsorptionAmount()==9,"external five plus four once");
                cast(SpellCaster.cast(p,AID,CastSource.PLAYER),"aid");
                ok(a.getAbsorptionAmount()==17 && Medicine.supplied(a)==12,"only eight added");
                ok(a.hasEffect(Medicine.BLOCK) && a.hasEffect(Bingtang.FIRST_AID),"target priority and cost");
                ok(a.getHealth()==a.getMaxHealth() && Mana.get(p)==2155,"heal before suppression");
                ok(!a.removeEffect(Medicine.BLOCK),"no ordinary purge");
                ok(SpellCaster.cooldown(p,AID)==360,"18s aid");
            }
            case 23 -> {
                a.addEffect(new MobEffectInstance(MobEffects.POISON,300));
                cast(SpellCaster.cast(p,SUPPORT,CastSource.PLAYER,SpellTarget.EntityTarget.of(a)),"support");
            }
            case 44 -> {
                ok(!a.hasEffect(Medicine.BLOCK) && !a.hasEffect(MobEffects.POISON),"support clears both");
                for(var q:List.of(p,a)) ok(q.hasEffect(Medicine.RUSH) && q.hasEffect(MobEffects.REGENERATION)
                        && Medicine.supplied(q)==16,"two buffs and shield");
                p.setHealth(10);a.setHealth(20);
                Medicine.direct(p,a,8);
                ok(Math.abs(p.getHealth()-14.6)<.01,"reverse uses base once");
                a.setHealth(8);Medicine.hit(p);
                float n=a.getHealth();Medicine.hit(p);
                ok(n>8 && n==a.getHealth(),"link internal interval");
                place(a,1.6,5.5);
                enemy=EntityType.COW.create(p.serverLevel());
                enemy.setNoAi(true);
                enemy.getAttribute(Attributes.MAX_HEALTH).setBaseValue(500);
                enemy.setHealth(500);
                enemy.moveTo(.5,-60,6,0,0);
                p.serverLevel().addFreshEntity(enemy);
                p.setYRot(0);p.setXRot(7);
                cast(SpellCaster.castChain(p,VOLLEY,CastSource.PLAYER),"volley 1");
            }
            case 58,72 -> {
                double before=Mana.get(p);
                cast(SpellCaster.castChain(p,VOLLEY,CastSource.PLAYER),"volley recast");
                ok(Mana.get(p)==before,"free follow-up");
            }
            case 88 -> {
                Vitality.grantAbsorption(c,5,5);
                Medicine.shield(c,4);
                Medicine.shield(c,12);
                c.invulnerableTime=0;
                boolean hit=c.hurt(c.damageSources().magic(),9);
                ok(c.hasEffect(Medicine.STOP),"shield slice spent -> hemostasis, hit="+hit+" remaining="+Medicine.supplied(c));
                ok(c.getAbsorptionAmount()>=5 && Medicine.supplied(c)<=4,"external absorption protected");
                ok(enemy.getHealth()<=422.01 && enemy.hasEffect(MobEffects.MOVEMENT_SLOWDOWN),"three real impacts and slow");
                ok(SpellCaster.chainCooldown(p,VOLLEY)>700,"volley cooldown once");
                p.removeEffect(MobEffects.HEALTH_BOOST);
                p.removeEffect(MobEffects.REGENERATION);
                p.setHealth(8);
                ok(p.getMaxHealth()==22,"meltdown base");
                cast(SpellCaster.cast(p,MELTDOWN,CastSource.PLAYER),"meltdown");
            }
            case 111 -> {
                ok(p.hasEffect(Medicine.MELTDOWN) && p.getMaxHealth()==44 && p.getHealth()==44,"double before refill "+p.getHealth()+"/"+p.getMaxHealth());
                ok(!p.removeEffect(Medicine.MELTDOWN),"meltdown bound");
                p.getInventory().selected=0;
                Ampoule.refresh(p);
                var shot=Ampoule.fire(p);
                ok(shot!=null && shot.overdrive() && shot.readyTick()==p.level().getGameTime()+10,"fast shot");
                ok(Ampoule.fire(p)==null,"cooldown rejects repeated fire");
                cast(mark(p,a),"first mark");
                ok(!mark(p,a).succeeded(),"duplicate rejected");
                cast(mark(p,b),"second mark");
                Mana.set(p,1);
                ok(!collect(p).succeeded() && Rebirth.remaining(p)==2,"failed collection costs no uses");
                Mana.setWithOverflow(p,900);
                IcePassives.grantShield(a);a.removeEffect(IceEffects.SHIELD);
                a.setHealth(1);
                ok(Bingtang.charges(a)<3,"target spent defib");
                Mana.set(a,0);
                a.addEffect(new MobEffectInstance(MobEffects.DIG_SPEED,500,2));
                SpellCaster.setCooldown(a,MELTDOWN,5000);
                PlayerReviveServer.startBleeding(b,p.damageSources().generic());
                ok(WhitePassives.giveUp(b) && b.hasEffect(Echo.LAST_STAND),"white stand started");
                Mana.setWithOverflow(b,500);
                cast(SpellCaster.castChain(b,WhiteMage.PETALS,CastSource.PLAYER),"white active chain");
                ok(SpellCaster.chainStatus(b).isPresent(),"chain open before collection");
                c.setHealth(5);
            }
            case 122 -> {
                frozen=a.getEffect(MobEffects.DIG_SPEED).getDuration();
                ok(frozen<500,"effect clock ran before sealing");
                cast(collect(p),"collection");
                ok(Rebirth.remaining(p)==1 && Mana.get(p)==300,"600 paid and one use");
                ok(p.isSpectator() && Rebirth.sealed(a) && Rebirth.sealed(b),"sealed pair");
                ok(c.getHealth()==c.getMaxHealth() && Medicine.supplied(c)==20 && !c.hasEffect(Medicine.SHELTER),"visitor basic only");
                Rebirth.exitKey(p,MedicalFx.Exit.END);
                ok(Rebirth.busy(p),"holding key cannot end");
                c.setHealth(11);
            }
            case 151 -> {
                ok(c.getHealth()<c.getMaxHealth(),"visitor once");
                ok(a.getEffect(MobEffects.DIG_SPEED).getDuration()==frozen,"sealed effect paused");
                Rebirth.exitKey(p,MedicalFx.Exit.RELEASE);
                Rebirth.exitKey(p,MedicalFx.Exit.END);
                Rebirth.finish(p);
                ok(!p.isSpectator() && !a.isSpectator() && !b.isSpectator(),"all restored");
                ok(a.distanceToSqr(b)>.8 && a.distanceToSqr(p)<6,"safe separate positions");
                ok(a.hasEffect(Medicine.SHELTER) && b.hasEffect(Medicine.SHELTER) && !p.hasEffect(Medicine.SHELTER),"selected only");
                ok(!b.hasEffect(Echo.LAST_STAND) && SpellCaster.chainStatus(b).isEmpty()
                        && SpellCaster.chainCooldown(b,WhiteMage.PETALS)==0,"stand and chain reset");
                ok(!b.hasEffect(Echo.BREAK) && !a.hasEffect(Bingtang.EXHAUSTION),"penalties cleared");
                ok(Bingtang.charges(a)==3 && IcePassives.layers(a)==2 && IcePassives.layers(b)==0,"resources with shield history");
                ok(SpellCaster.cooldown(a,MELTDOWN)==0 && Mana.get(a)==Mana.max(a),"cooldown and mana");
                ok(a.getEffect(MobEffects.DIG_SPEED).getDuration()==500 && a.getEffect(MobEffects.DIG_SPEED).getAmplifier()==2,"renew duration preserve stacks");
                ok(SpellCaster.chainCooldown(p,RESCUE)>5700 && Rebirth.remaining(p)==1,"cooldown only once");
                SpellCaster.refresh(p,List.of(REBIRTH.get()));
                ok(Rebirth.remaining(p)==1,"refresh preserves limit");
            }
            case 161 -> {
                try { CharacterSelection.setCharacter(b,Characters.STARIVER,true); }
                catch(Exception ex) { throw new AssertionError(ex); }
                cast(SpellCaster.cast(b,StillClarity.SKILL,CastSource.PLAYER),"clarity before 8s flight");
                place(a,1,4);place(b,-1,4);
                Mana.setWithOverflow(p,700);
                cast(mark(p,a),"mark again");cast(mark(p,b),"second pair");
                cast(collect(p),"natural flight");
            }
            case 345 -> {
                ok(b.hasEffect(StillClarity.EFFECT) && StillClarity.remaining(b)>0
                        && SpellCaster.cooldown(b,StillClarity.SKILL)==0,"renewed clarity effect and internal deadline");
                ok(!Rebirth.busy(p),"natural 8s exit");
                ok(!p.isSpectator() && !Rebirth.busy(a) && !Rebirth.busy(b),"second return");
                SpellCaster.refresh(p,List.of(REBIRTH.get()));
                ok(!mark(p,a).succeeded() && Rebirth.remaining(p)==0,"battle limit");
                Rebirth.nextBattle(p);
                ok(Rebirth.remaining(p)==2,"explicit new battle");
                SpellCaster.refresh(p,List.of(AID.get()));
                p.removeEffect(Medicine.RUSH);
                p.setYRot(0);p.setXRot(0);place(c,.5,4);
                PlayerReviveServer.startBleeding(c,p.damageSources().generic());
                ok(PlayerRescue.downed(c),"visitor downed");
                Mana.setWithOverflow(p,500);
                cast(SpellCaster.cast(p,AID,CastSource.PLAYER),"revive priority");
                ok(!PlayerRescue.downed(c) && c.hasEffect(Medicine.BLOCK) && SpellCaster.cooldown(p,AID)==560,"28s rescue");
            }
            case 352 -> {
                try { CharacterSelection.setCharacter(b,Characters.ICE,true); }
                catch(Exception ex) { throw new AssertionError(ex); }
                place(a,2,.5);place(b,.5,4);place(c,2,5);
                Mana.setWithOverflow(p,800);Mana.setWithOverflow(a,800);
                cast(mark(p,b),"race one first");cast(mark(p,c),"race one second");
                cast(mark(a,b),"race two first");cast(mark(a,c),"race two second");
                cast(collect(p),"race winner");
                ok(!collect(a).succeeded() && Mana.get(a)==800 && Rebirth.remaining(a)==2,"lost race costs nothing");
                guest=c.getGameProfile();
                p.server.getPlayerList().remove(c);
                three.embedded().finishAndReleaseAll();
                Rebirth.finish(p);
                ok(IcePassives.layers(b)==3,"ice owner receives three shields");
                ok(!p.isSpectator() && !b.isSpectator() && Rebirth.remaining(p)==1,"offline guest does not block exit");
            }
            case 365 -> {
                three=IceActiveSmoke.peer(p,guest,false);
                c=three.player();
            }
            case 379 -> {
                ok(!c.isSpectator() && !Rebirth.busy(c) && c.hasEffect(Medicine.SHELTER)
                        && !c.hasEffect(Medicine.BLOCK) && Medicine.supplied(c)==20,"saved guest login and reward");
                ok(Rebirth.remaining(p)==1 && SpellCaster.chainCooldown(p,RESCUE)>0,"login does not charge owner");
                int before=c.hasEffect(Medicine.SHELTER)?c.getEffect(Medicine.SHELTER).getDuration():0;
                Rebirth.finish(p);
                ok(before>0 && c.getEffect(Medicine.SHELTER).getDuration()==before,"no repeat on stale end");
            }
            case 392 -> {
                PlayerRevive.CONFIG.bleedInSingleplayer=original;
                p.getScoreboard().removePlayerTeam(team);
                for(var q:List.of(one,two,three)) {
                    p.server.getPlayerList().remove(q.player());
                    q.embedded().finishAndReleaseAll();
                }
                p.getInventory().setItem(2,Items.STICK.getDefaultInstance());
                p.getInventory().setItem(4,RescueItems.GALE_SWORD.toStack());
                p.getInventory().setItem(5,RescueItems.EMPRESS_STYX.toStack());
                p.getInventory().setItem(6,RescueItems.HORMONE_INJECTOR.toStack());
                p.getInventory().setItem(7,RescueItems.ABYSSAL_CIRCULAR_SAW.toStack());
            }
            case 405,435,455,475,495 -> ok(p.getMainHandItem().is(RescueItems.ABYSSAL_CIRCULAR_SAW.get()),"held saw "+tick);
            case 425 -> ok(Ampoule.gun(p.getMainHandItem()),"switched saw to gun");
            case 445 -> ok(p.getMainHandItem().is(Items.STICK),"switched saw to stick");
            case 465 -> ok(p.getMainHandItem().isEmpty(),"switched saw to empty hand");
            case 485 -> ok(p.getMainHandItem().is(RescueItems.GALE_SWORD),"switched saw to sword");
            case 505 -> ok(p.getMainHandItem().is(RescueItems.EMPRESS_STYX),"switched saw to bow");
            case 515 -> {
                ok(Ampoule.gun(p.getMainHandItem()),"switched bow to gun");
                ok(Ampoule.fire(p)!=null,"injector fires after draw");
            }
            case 525 -> ok(p.getInventory().selected==6 && Ampoule.gun(p.getMainHandItem()),"another injector of same type");
            case 535 -> ok(p.getMainHandItem().isEmpty(),"empty before drawing injector");
            case 545 -> ok(Ampoule.gun(p.getMainHandItem()),"switched empty hand to gun");
            case 555 -> ok(p.getMainHandItem().is(RescueItems.ABYSSAL_CIRCULAR_SAW),"switched gun to saw");
            case 565 -> ok(p.getInventory().selected==7 && p.getMainHandItem().is(RescueItems.ABYSSAL_CIRCULAR_SAW),"another saw of same type");
        }
    }
}
