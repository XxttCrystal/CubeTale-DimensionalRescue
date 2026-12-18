package com.xxttcrystal.cube_tale_rescue_smoke;

import com.xxttcrystal.cube_tale_dimensional_rescue.api.Characters;
import com.xxttcrystal.cube_tale_dimensional_rescue.character.StariverPassives;
import com.xxttcrystal.cube_tale_dimensional_rescue.character.StariverPassives.Weapon;
import com.xxttcrystal.cube_tale_dimensional_rescue.spell.RelicSalvo;
import com.xxttcrystal.cube_tale_dimensional_rescue.spell.ThreefoldRotation;
import com.xxttcrystal.cube_tale_magic_lib.api.damage.DamageTransformEvent;
import com.xxttcrystal.cube_tale_magic_lib.api.spell.*;
import com.xxttcrystal.cube_tale_magic_lib.api.vitality.Vitality;
import com.xxttcrystal.cube_tale_magic_lib.effect.Paralysis;
import com.xxttcrystal.cube_tale_magic_lib.mana.Mana;
import com.xxttcrystal.cube_tale_magic_lib.registry.ModAttributes;
import com.xxttcrystal.cube_tale_magic_lib.registry.ModDamageTypes;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BiConsumer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.Cow;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

final class RelicSalvoChecks {
    private final BiConsumer<String,Boolean> check;
    private final List<Cow> cows=new ArrayList<>();
    private ServerPlayer owner;
    private Cow enemy,ally,second;
    private long start;
    private int wind,magic;
    private double windBase,baseSpeed;
    volatile boolean done;
    volatile Throwable failure;
    RelicSalvoChecks(BiConsumer<String,Boolean> check) { this.check=check; }
    private boolean cast() { return SpellCaster.cast(owner,RelicSalvo.SKILL,CastSource.PLAYER).succeeded(); }
    private Weapon weapon() { return StariverPassives.weapon(owner).orElseThrow(); }
    private void near(String label,double actual,double expected) { check.accept(label+": "+actual,Math.abs(actual-expected)<.01); }
    private Cow cow(double dx,double dz) {
        var target=EntityType.COW.create(owner.serverLevel());
        target.setNoAi(true); target.setNoGravity(true); target.getAttribute(Attributes.MAX_HEALTH).setBaseValue(200);
        target.setHealth(200); target.getAttribute(Attributes.KNOCKBACK_RESISTANCE).setBaseValue(1);
        target.moveTo(60.5+dx,-60,60.5+dz); owner.serverLevel().addFreshEntity(target); cows.add(target); return target;
    }
    void start(ServerPlayer player) {
        owner=player;
        owner.server.getCommands().performPrefixedCommand(owner.createCommandSourceStack().withPermission(2),"character set "+Characters.STARIVER+" force");
        owner.connection.teleport(60.5,-60,60.5,0,0); SpellCaster.clearCooldowns(owner);
        start=owner.level().getGameTime();
        NeoForge.EVENT_BUS.addListener((DamageTransformEvent event) -> {
            if (done || failure!=null || event.getEntity()!=enemy || event.getOriginalSource().getEntity()!=owner) return;
            if (event.getOriginalSource().is(ModDamageTypes.WIND)) { wind++; windBase+=event.getOriginalAmount(); }
            if (event.getOriginalSource().is(ModDamageTypes.MAGIC)) magic++;
        });
        NeoForge.EVENT_BUS.addListener((LivingDamageEvent.Post event) -> {
            if (!done && event.getEntity()==enemy && event.getSource().getEntity()==owner && event.getSource().is(ModDamageTypes.WIND) && wind==1) enemy.setHealth(29);
        });
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST,(PlayerTickEvent.Post event) -> {
            if (event.getEntity()!=owner || done || failure!=null) return;
            try { step((int)(owner.level().getGameTime()-start)); } catch (Throwable error) { failure=error; }
        });
    }
    private void step(int age) {
        switch(age) {
            case 1 -> {
                check.accept("fixed slot 2 is relic salvo",CharacterSkills.available(owner).get(1)==RelicSalvo.SKILL.get());
                Mana.set(owner,44); check.accept("unpaid relic does not rotate or spend charge",!cast() && weapon()==Weapon.SPEAR && SpellCaster.charges(owner,RelicSalvo.SKILL).current()==3);
                Mana.set(owner,200); check.accept("empty spear resolves then draws sword",cast() && weapon()==Weapon.SWORD);
                check.accept("skill 1 has independent pool",SpellCaster.charges(owner,ThreefoldRotation.SKILL).current()==3 && SpellCaster.charges(owner,RelicSalvo.SKILL).current()==2);
                near("empty cast costs 45",Mana.get(owner),155);
                var status = SpellCaster.charges(owner,RelicSalvo.SKILL);
                check.accept("salvo recovery and interval",RelicSalvo.SKILL.get().properties().cooldownTicks()==220
                        && status.intervalRemaining()==50 && status.rechargeRemaining()==220);
            }
            case 50 -> check.accept("salvo at 49 ticks is rejected",!cast());
            case 51 -> {
                enemy=cow(0,7); enemy.setHealth(30); Vitality.grantAbsorption(enemy,1500,1500);
                check.accept("wind launches before switching to axe",cast() && weapon()==Weapon.AXE);
                owner.getAttribute(Attributes.ATTACK_DAMAGE).setBaseValue(51);
            }
            case 89 -> {
                check.accept("single enemy can take all 20 swords; threshold evaluated before each hit",wind==20 && magic==19);
                near("wind damage keeps cast snapshot",windBase,20*.16*7.5*Math.sqrt(1.1*1.2));
                enemy.setHealth(200); enemy.setAbsorptionAmount(0); enemy.moveTo(62,-60,61);
                owner.getAttribute(Attributes.ATTACK_DAMAGE).setBaseValue(1);
                ally=cow(-1,1);
                var board=owner.getScoreboard(); var team=board.addPlayerTeam("relic_guard");
                board.addPlayerToTeam(owner.getScoreboardName(),team); board.addPlayerToTeam(ally.getScoreboardName(),team);
                ally.setAbsorptionAmount(0); Vitality.grantAbsorption(ally,12,15);
            }
            case 101 -> {
                check.accept("earth pulse draws spear",cast() && weapon()==Weapon.SPEAR);
                near("ally at 12 capped at 15",ally.getAbsorptionAmount(),15);
                near("initial earth snapshot",200-enemy.getHealth(),1.25*9*1.2*Math.sqrt(1.1*1.2));
                baseSpeed=owner.getAttributeValue(Attributes.MOVEMENT_SPEED);
                enemy.setHealth(200); ally.setAbsorptionAmount(10); attackAlly();
                check.accept("absorption-only ally hit counters immediately",enemy.getHealth()<200 && ally.getAbsorptionAmount()==15);
                float before=enemy.getHealth(); attackAlly(); near("allies share one counter per second",enemy.getHealth(),before);
            }
            case 121 -> {
                ally.moveTo(69,-60,60.5); float before=enemy.getHealth(); attackAlly(); near("outside ally does not trigger",enemy.getHealth(),before);
                ally.moveTo(59.5,-60,61.5); attackAlly(); check.accept("returning ally can trigger next second",enemy.getHealth()<before);
                Vitality.grantAbsorption(ally,25,25); Vitality.grantAbsorption(ally,10,15); near("higher existing pool retained",ally.getAbsorptionAmount(),25);
            }
            case 181 -> {
                near("slow removed at 80 ticks",owner.getAttributeValue(Attributes.MOVEMENT_SPEED),baseSpeed/.7);
                float before=enemy.getHealth(); attackAlly(); near("no counter after expiry",enemy.getHealth(),before);
                check.accept("granted absorption outlives guard",ally.getAbsorptionAmount()>15);
                SpellCaster.clearCooldowns(owner); enemy.moveTo(60.5,-60,65); enemy.setHealth(200); second=cow(1,4.5);
                owner.connection.teleport(60.5,-60,60.5,0,10);check.accept("spear cast at two nearby enemies",cast());
            }
            case 194 -> {
                check.accept("both spear victims paralyzed",enemy.hasEffect(Paralysis.EFFECT) && second.hasEffect(Paralysis.EFFECT));
                near("first victim takes direct hit and one shared-cast splash",200-enemy.getHealth(),1.6*6.5*1.2*Math.sqrt(1.2));
                near("second victim takes direct hit and one shared-cast splash",200-second.getHealth(),1.6*6.5*1.2*Math.sqrt(1.2));
                second.discard();enemy.setHealth(29);enemy.getAttribute(ModAttributes.get("dodge_chance")).setBaseValue(1);
                wind=magic=0; SpellCaster.clearCooldowns(owner);Mana.set(owner,100);
                check.accept("sword trial against dodging low-health enemy",cast());
            }
            case 232 -> {
                check.accept("rejected wind never attempts the 30 magic proc",wind==20 && magic==0);
                near("dodging enemy kept its health",enemy.getHealth(),29);
                enemy.getAttribute(ModAttributes.get("dodge_chance")).setBaseValue(0); enemy.removeEffect(Paralysis.EFFECT);
                enemy.moveTo(67,-60,65);
                SpellCaster.clearCooldowns(owner); Mana.set(owner,100);
                check.accept("skill 1 follows salvo's queued axe and equips spear",SpellCaster.cast(owner,ThreefoldRotation.SKILL,CastSource.PLAYER).succeeded() && weapon()==Weapon.SPEAR);
                enemy.moveTo(60.5,-60,65);
                check.accept("stationary spear aim before sidestep",cast()); enemy.moveTo(67,-60,65);
            }
            case 248 -> {
                near("sidestep avoids fixed direct hit and its splash",enemy.getHealth(),29);
                check.accept("miss does not paralyze",!enemy.hasEffect(Paralysis.EFFECT));
                cows.forEach(Cow::discard);done=true;
            }
        }
    }
    private void attackAlly() { ally.invulnerableTime=0; ally.hurt(ally.damageSources().mobAttack(enemy),1); }
}
