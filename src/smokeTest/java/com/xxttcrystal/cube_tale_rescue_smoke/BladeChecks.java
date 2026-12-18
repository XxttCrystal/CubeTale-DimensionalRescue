package com.xxttcrystal.cube_tale_rescue_smoke;

import com.xxttcrystal.cube_tale_dimensional_rescue.character.StariverPassives;
import com.xxttcrystal.cube_tale_dimensional_rescue.DimensionalRescue;
import com.xxttcrystal.cube_tale_dimensional_rescue.spell.*;
import com.xxttcrystal.cube_tale_magic_lib.api.damage.DamageTransformEvent;
import com.xxttcrystal.cube_tale_magic_lib.api.effect.ActionRestrictions;
import com.xxttcrystal.cube_tale_magic_lib.api.spell.*;
import com.xxttcrystal.cube_tale_magic_lib.effect.Invulnerability;
import com.xxttcrystal.cube_tale_magic_lib.mana.Mana;
import com.xxttcrystal.cube_tale_magic_lib.registry.*;
import java.util.*;
import java.util.function.BiConsumer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.Cow;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.item.*;
import net.minecraft.world.InteractionHand;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

final class BladeChecks {
    private final BiConsumer<String,Boolean> check; private ServerPlayer player;private Cow first,second,probe;
    private net.neoforged.neoforge.common.util.FakePlayer ally;
    private volatile boolean respawned; volatile int focusId=-1;
    private final List<Integer> victims=new ArrayList<>();
    final List<Long> hits=new ArrayList<>();int pierces,deaths,transforms;volatile long start;volatile Throwable failure;volatile boolean done;
    BladeChecks(BiConsumer<String,Boolean> check){this.check=check;}
    private Cow cow(double x,double z){var cow=EntityType.COW.create(player.serverLevel());cow.setNoAi(true);cow.getAttribute(Attributes.MAX_HEALTH).setBaseValue(1024);cow.setHealth(1024);cow.moveTo(x,-60,z,0,0);player.serverLevel().addFreshEntity(cow);return cow;}
    void start(ServerPlayer owner){
        player=owner;focusId=owner.getId();player.connection.teleport(.5,-60,.5,0,0);player.serverLevel().setDayTime(6000);
        player.getAttribute(ModAttributes.get("max_mana")).setBaseValue(3000);player.getAttribute(ModAttributes.get("mana_regen")).setBaseValue(0);
        Mana.set(player,2000);SpellCaster.clearCooldowns(player);player.setItemInHand(InteractionHand.OFF_HAND,new ItemStack(Items.SHIELD));
        first=cow(.5,3);second=cow(7,3);probe=cow(-9,2);start=player.level().getGameTime();
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, (net.neoforged.neoforge.event.entity.living.LivingDamageEvent.Pre event) -> {
            if(event.getEntity()==player && StariverBlades.dual(player)) beforeDefense=event.getNewDamage();
        });
        NeoForge.EVENT_BUS.addListener(EventPriority.LOW, (net.neoforged.neoforge.event.entity.living.LivingDamageEvent.Pre event) -> {
            if(event.getEntity()==player && StariverBlades.dual(player)) afterDefense=event.getNewDamage();
        });
        NeoForge.EVENT_BUS.addListener((DamageTransformEvent event)->{if(done||failure!=null)return;if(event.getEntity()==probe||event.getEntity()==player)transforms++;
            if((event.getEntity()==first||event.getEntity()==second)&&event.getSource().getEntity()==owner){if(StariverBlades.dual(owner))danceHit=event.getOriginalAmount();hits.add(owner.level().getGameTime()-start);victims.add(event.getEntity().getId());if(event.getSource().is(ModDamageTypes.TRUE))pierces++;}});
        NeoForge.EVENT_BUS.addListener((LivingDeathEvent event)->{if(event.getEntity()==probe)deaths++;});
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST,(net.neoforged.neoforge.event.tick.ServerTickEvent.Post event)->{
            if(event.getServer()!=owner.server || done || failure!=null)return;
            try{var current=owner.server.getPlayerList().getPlayer(owner.getUUID());if(current!=null)player=current;step((int)(owner.level().getGameTime()-start));}
            catch(Throwable t){t.printStackTrace();failure=t;}
        });
    }
    private float danceHit, beforeDefense, afterDefense;
    private void combo(Cow target){focusId=target.getId();CastResult result=SpellCaster.castChain(player,StariverBlades.CHAIN,CastSource.PLAYER,SpellTarget.EntityTarget.of(target));check.accept("combo cast at "+(player.level().getGameTime()-start)+" "+result.failure(),result.succeeded());}
    private boolean fourStacks() {
        var power = DimensionalRescue.id("unseeing_slashes/power");
        var attack = player.getAttribute(Attributes.ATTACK_DAMAGE).getModifier(power.withSuffix("/0"));
        var dodge = player.getAttribute(ModAttributes.get("dodge_chance")).getModifier(power.withSuffix("/1"));
        return attack != null && Math.abs(attack.amount() - .8) < 1e-6
                && dodge != null && Math.abs(dodge.amount() - .6) < 1e-6
                && player.getAttribute(ModAttributes.get("crit_chance")).getModifier(power.withSuffix("/1")) == null;
    }
    private void checkReplay(int completed) {
        var window = SpellCaster.chainStatus(player).orElseThrow();
        check.accept("earned stage 4 again after " + completed, !window.casting() && window.segments() == completed
                && StariverBlades.COMBO.get().chainStage(window.segments()) == 4 && window.remainingTicks() >= 150);
        check.accept("four stacks preserved without invulnerability", fourStacks() && !player.hasEffect(Invulnerability.EFFECT));
        check.accept("no cooldown during replay window", SpellCaster.chainCooldown(player,StariverBlades.CHAIN)==0);
    }
    private double stoppedZ;
    private void step(int t){
        if(ally!=null&&t<=870)ally.doTick();
        switch(t){
            case 48->{
                float old=player.getHealth();player.hurt(player.damageSources().generic(),.1f);player.invulnerableTime=0;
                check.accept("dance reduces ordinary damage by 40 percent", beforeDefense>0 && Math.abs(afterDefense-beforeDefense*.60)<1e-5);
                var source=com.xxttcrystal.cube_tale_magic_lib.api.damage.DamageHelper.source(player.level(),ModDamageTypes.TRUE,DamageBranches.TRUE.getKey(),null,null,player.position(),com.xxttcrystal.cube_tale_magic_lib.api.combat.OffensiveSnapshot.capture(null));
                float before=player.getHealth();SpellDamage.hurt(player,source,5);float delta=before-player.getHealth();check.accept("true bypasses stance reduction "+delta,Math.abs(delta-5)<.02);player.setHealth(old);
            }
            case 2->{probe.addEffect(new MobEffectInstance(Invulnerability.EFFECT,20));int before=transforms;boolean rejected=true;
                for(var source:List.of(probe.damageSources().generic(),probe.damageSources().fellOutOfWorld(),probe.damageSources().genericKill(),probe.damageSources().magic()))rejected&=!probe.hurt(source,1000);
                check.accept("all damage blocked before transform and death",rejected&&transforms==before&&deaths==0&&probe.getHealth()==1024);
                probe.setHealth(0);probe.die(probe.damageSources().generic());check.accept("direct health zero may die",deaths==1);
                check.accept("five real character skills",CharacterSkills.available(player).containsAll(List.of(StariverBlades.DANCE.get(),StariverBlades.COMBO.get())));
                check.accept("dance and combo base times", StariverBlades.DANCE.get().properties().warmupTicks() == 20
                        && StariverBlades.DANCE.get().properties().cooldownTicks() == 1400 && StariverBlades.CHAIN.get().effectiveCooldown() == 4000);
                check.accept("dance accepted",SpellCaster.cast(player,StariverBlades.DANCE,CastSource.PLAYER).succeeded());}
            case 44->{
                double expected = .75*player.getAttributeValue(Attributes.ATTACK_DAMAGE)*Math.sqrt(ModAttributes.value(player,"spell_power")
                        * ModAttributes.value(player,"earth_power")) * ModAttributes.value(player,"wind_power");
                check.accept("dance strike keeps full mixed scaling " + danceHit, Math.abs(danceHit-expected)<.001);
                var speed = player.getAttribute(Attributes.MOVEMENT_SPEED).getModifier(DimensionalRescue.id("blade_dance/speed/0"));
                check.accept("dance speed bonus",speed!=null && Math.abs(speed.amount()-.30)<1e-6);
                check.accept("triple stance and control immunity",StariverBlades.dual(player)&&ActionRestrictions.controlImmune(player)&&Arrays.stream(StariverPassives.Weapon.values()).allMatch(w->StariverPassives.hasEffect(player,w)));
                check.accept("offhand shield intact",player.getOffhandItem().is(Items.SHIELD));
                check.accept("dance blocks unrelated skill", SpellCaster.cast(player, ThreefoldRotation.SKILL, CastSource.PLAYER).failure() == CastFailure.ALREADY_CASTING);}
            case 235->{
                check.accept("25 evenly spaced dance hits "+hits,hits.size()==25
                        && java.util.stream.IntStream.range(0,25).allMatch(i->hits.get(i)==hits.getFirst()+8*i));
                check.accept("dance ended in sword",!StariverBlades.threeStances(player)&&StariverPassives.weapon(player).orElseThrow()==StariverPassives.Weapon.SWORD);
                check.accept("dance mana once",Math.abs(Mana.get(player)-1775)<.01);hits.clear();combo(first);}
            case 236->{int before=transforms;check.accept("first blink invulnerable",player.hasEffect(Invulnerability.EFFECT)&&!player.hurt(player.damageSources().genericKill(),10000)&&before==transforms);}
            case 274->{second.moveTo(7.5,-60,3.5,0,0);
                for(var block:net.minecraft.core.BlockPos.betweenClosed(5,-60,1,9,-57,5))if(block.getX()!=7||block.getZ()!=3)player.level().setBlockAndUpdate(block,net.minecraft.world.level.block.Blocks.STONE.defaultBlockState());}
            case 272->check.accept("early recast refused",SpellCaster.castChain(player,StariverBlades.CHAIN,CastSource.PLAYER,SpellTarget.EntityTarget.of(second)).failure()==CastFailure.CHAIN_TOO_EARLY);
            case 275->{
                focusId=second.getId();
                var obstructed=SpellCaster.castChain(player,StariverBlades.CHAIN,CastSource.PLAYER,SpellTarget.EntityTarget.of(second));check.accept("obstruction rejects without consuming stage",!obstructed.succeeded());
                for(var block:net.minecraft.core.BlockPos.betweenClosed(5,-60,1,9,-57,5))if(block.getX()!=7||block.getZ()!=3)player.level().setBlockAndUpdate(block,net.minecraft.world.level.block.Blocks.AIR.defaultBlockState());
                var dir=second.getBoundingBox().getCenter().subtract(player.getEyePosition());player.setYRot((float)Math.toDegrees(Math.atan2(-dir.x,dir.z)));player.setYHeadRot(player.getYRot());player.setXRot((float)-Math.toDegrees(Math.atan2(dir.y,dir.horizontalDistance())));
                var result=SpellCaster.castChain(player,StariverBlades.CHAIN,CastSource.PLAYER);check.accept("manual recast reacquires from aim "+result.failure()+" at "+player.position()+" toward "+second.position(),result.succeeded());}
            case 315->combo(first);
            case 355->{check.accept("three distinct four-hit phrases "+hits,hits.size()==12 && victims.get(victims.size()-8)==second.getId() && victims.getLast()==first.getId());combo(second);}
            case 365->{check.accept("terminal real damage",pierces==1);int before=transforms;check.accept("terminal immunity",!player.hurt(player.damageSources().fellOutOfWorld(),999)&&before==transforms);}
            case 414->{
                check.accept("12 cuts + pierce + 32 echoes "+hits,hits.size()==45&&hits.getLast()-hits.get(13)==24);
                check.accept("exact combo timing",java.util.stream.IntStream.range(0,12).allMatch(i->
                        hits.get(i)==235+40*(i/4)+8+6*(i%4)) && hits.get(12)==355+9
                        && java.util.stream.IntStream.range(0,32).allMatch(i->hits.get(i+13)==355+24+((i+1)*25-1)/32));
                check.accept("chain single cost",Math.abs(Mana.get(player)-1475)<.01);check.accept("four stacks linger without crit",fourStacks());
                check.accept("survival ends combo with cooldown", SpellCaster.chainStatus(player).isEmpty() && SpellCaster.chainCooldown(player,StariverBlades.CHAIN)>0);}
            case 512->{check.accept("bonuses restored",!StariverBlades.threeStances(player)&&!fourStacks());SpellCaster.clearCooldowns(player);combo(first);}
            case 552->combo(first);case 592->combo(first);
            case 632->{combo(first);first.setHealth(1);}
            case 660->check.accept("death settles before last cut",!first.isAlive()&&player.hasEffect(Invulnerability.EFFECT));
            case 690->{checkReplay(4);
                check.accept("canceling replay window starts cooldown",SpellCaster.cancel(player)&&SpellCaster.chainCooldown(player,StariverBlades.CHAIN)>0);
                check.accept("finale cleaned up",!player.hasEffect(Invulnerability.EFFECT)&&!StariverBlades.threeStances(player));
                var level=player.serverLevel();ally=new net.neoforged.neoforge.common.util.FakePlayer(level,new com.mojang.authlib.GameProfile(UUID.randomUUID(),"BladePartner")){
                    @Override public boolean canHarmPlayer(net.minecraft.world.entity.player.Player other){return true;}
                    @Override public void teleportTo(double x,double y,double z){moveTo(x,y,z);}
                };
                var connection=new net.minecraft.network.Connection(net.minecraft.network.protocol.PacketFlow.SERVERBOUND);
                new io.netty.channel.embedded.EmbeddedChannel(connection);
                ally.connection=new net.minecraft.server.network.ServerGamePacketListenerImpl(player.server,connection,ally,net.minecraft.server.network.CommonListenerCookie.createInitial(ally.getGameProfile(),false)){
                    @Override public void send(net.minecraft.network.protocol.Packet<?> packet){}
                    @Override public void send(net.minecraft.network.protocol.Packet<?> packet,net.minecraft.network.PacketSendListener listener){}
                };
                ally.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);ally.moveTo(.5,-60,1.5,0,0);player.connection.send(net.minecraft.network.protocol.game.ClientboundPlayerInfoUpdatePacket.createPlayerInitializing(List.of(ally)));
                level.addNewPlayer(ally);
                try{com.xxttcrystal.cube_tale_dimensional_rescue.character.CharacterSelection.setCharacter(ally,com.xxttcrystal.cube_tale_dimensional_rescue.api.Characters.STARIVER,true);}catch(Exception ex){throw new AssertionError(ex);}
                ally.getAttribute(ModAttributes.get("max_mana")).setBaseValue(1000);Mana.set(ally,1000);SpellCaster.clearCooldowns(ally);second.moveTo(.5,-60,4.5);player.connection.teleport(1.5,-60,2.5,0,0);SpellCaster.clearCooldowns(player);
                check.accept("second caster opens independent combo",SpellCaster.castChain(ally,StariverBlades.CHAIN,CastSource.PLAYER,SpellTarget.EntityTarget.of(second)).succeeded());
                check.accept("overlapping dancer",SpellCaster.cast(player,StariverBlades.DANCE,CastSource.PLAYER).succeeded());}
            case 730,770->check.accept("second caster follow-up "+t,SpellCaster.castChain(ally,StariverBlades.CHAIN,CastSource.PLAYER,SpellTarget.EntityTarget.of(second)).succeeded());
            case 800->{
                // The respawn scenario requires a guaranteed hit despite the defender's stance and role dodge.
                player.getAttribute(ModAttributes.get("dodge_chance")).addTransientModifier(
                        new net.minecraft.world.entity.ai.attributes.AttributeModifier(DimensionalRescue.id("smoke/no_dodge"), -1,
                                net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation.ADD_VALUE));
                SpellCaster.cancel(player);player.connection.teleport(1.5,-60,2.5,0,0);ally.moveTo(.5,-60,1.5);player.setHealth(1);}
            case 810->{var result=SpellCaster.castChain(ally,StariverBlades.CHAIN,CastSource.PLAYER,SpellTarget.EntityTarget.of(player));check.accept("player targeted by terminal "+result.failure(),result.succeeded());}
            case 821->check.accept("player death before terminal ends",!player.isAlive()&&ally.hasEffect(Invulnerability.EFFECT));
            case 841->{respawned=player.isAlive();check.accept("early respawn stops caster timeline",respawned&&!ally.hasEffect(Invulnerability.EFFECT)&&!StariverBlades.threeStances(ally));}
            case 865->{check.accept("revived instance remains alive",respawned&&player.isAlive());player.connection.teleport(.5,-60,.5,0,0);second.moveTo(.5,-60,3.5);SpellCaster.clearCooldowns(player);Mana.set(player,700);combo(second);}
            case 905,945 -> combo(second);
            case 985 -> {combo(second); second.setHealth(1);}
            case 1035 -> {
                checkReplay(4);
                check.accept("missing target leaves replay available", !SpellCaster.castChain(player,StariverBlades.CHAIN,CastSource.PLAYER,
                        SpellTarget.EntityTarget.of(second)).succeeded());
                second = cow(.5,6.5); second.setHealth(1); combo(second);
            }
            case 1085 -> {
                checkReplay(5);
                check.accept("second thrust kill grants another free cast", !second.isAlive() && Math.abs(Mana.get(player)-400)<.01);
                second = cow(.5,9.5); combo(second);
            }
            case 1100 -> {
                check.accept("second replay is a full finale with capped bonuses",second.isAlive() && second.getHealth()<1024
                        && player.hasEffect(Invulnerability.EFFECT) && fourStacks() && Math.abs(Mana.get(player)-400)<.01);
                second.setHealth(1);
            }
            case 1136 -> {
                check.accept("echo kill ends loop with normal cooldown",!second.isAlive() && !StariverBlades.threeStances(player)
                        && SpellCaster.chainStatus(player).isEmpty() && SpellCaster.chainCooldown(player,StariverBlades.CHAIN)>0);
                check.accept("four stacks linger after final replay",fourStacks());
                second=cow(.5,12.5);SpellCaster.clearCooldowns(player);combo(second);
            }
            case 1176,1216 -> combo(second);
            case 1256 -> {combo(second);second.setHealth(1);}
            case 1310 -> checkReplay(4);
            case 1450 -> check.accept("four stacks still active late in replay window",fourStacks());
            case 1470 -> check.accept("timeout clears stances and starts cooldown",!StariverBlades.threeStances(player)
                    && SpellCaster.chainCooldown(player,StariverBlades.CHAIN)>0 && fourStacks());
            case 1570 -> {
                check.accept("replay bonuses expire after linger",!fourStacks());
                player.connection.teleport(22.5,-60,-24,0,0);
                player.setYBodyRot(0);player.setYHeadRot(0);
                focusId=player.getId();
                SpellCaster.clearCooldowns(player);Mana.set(player,1000);
            }
            case 1575 -> check.accept("second dance cast for moving pose",
                    SpellCaster.cast(player,StariverBlades.DANCE,CastSource.PLAYER).succeeded());
            case 1660 -> check.accept("travel during dance "+player.getZ(),StariverBlades.dual(player) && player.getZ()>-20);
            case 1685 -> stoppedZ=player.getZ();
            case 1700 -> check.accept("stopped while dance continues",StariverBlades.dual(player)
                    && Math.abs(player.getZ()-stoppedZ)<.02);
            case 1800 -> { check.accept("moving dance released stance",!StariverBlades.dual(player));done=true; }
        }
    }
}
