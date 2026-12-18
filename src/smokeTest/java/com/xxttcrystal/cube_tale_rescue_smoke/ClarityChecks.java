package com.xxttcrystal.cube_tale_rescue_smoke;

import com.xxttcrystal.cube_tale_dimensional_rescue.api.Characters;
import com.xxttcrystal.cube_tale_dimensional_rescue.character.StariverPassives;
import com.xxttcrystal.cube_tale_dimensional_rescue.character.StariverPassives.Weapon;
import com.xxttcrystal.cube_tale_dimensional_rescue.item.RescueItems;
import com.xxttcrystal.cube_tale_dimensional_rescue.spell.*;
import com.xxttcrystal.cube_tale_magic_lib.api.damage.DamageTransformEvent;
import com.xxttcrystal.cube_tale_magic_lib.api.spell.*;
import com.xxttcrystal.cube_tale_magic_lib.api.spell.event.SpellEvent;
import com.xxttcrystal.cube_tale_magic_lib.combat.CombatPipeline;
import com.xxttcrystal.cube_tale_magic_lib.mana.Mana;
import com.xxttcrystal.cube_tale_magic_lib.registry.*;
import java.util.function.BiConsumer;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.Cow;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

final class ClarityChecks {
    private final BiConsumer<String,Boolean> check;
    private ServerPlayer owner;
    private Cow enemy;
    private float counterDamage;
    private int counters;
    volatile boolean done;
    volatile Throwable failure;
    volatile long counterTick;
    volatile boolean requestWard, clientCleared;
    private boolean rejectWard;
    private int replaced;
    ClarityChecks(BiConsumer<String,Boolean> check) { this.check=check; }
    void start(ServerPlayer player) {
        owner=player;
        owner.server.getCommands().performPrefixedCommand(owner.createCommandSourceStack().withPermission(2),"character set "+Characters.STARIVER+" force");
        owner.connection.teleport(.5,-60,.5,0,8);
        owner.serverLevel().setDayTime(6000);
        owner.getAttribute(ModAttributes.get("spell_power")).setBaseValue(2);
        owner.getAttribute(ModAttributes.get("mana_regen")).setBaseValue(0);
        owner.getAttribute(ModAttributes.get("wind_power")).setBaseValue(4);
        check.accept("third fixed production skill",CharacterSkills.available(owner).get(2)==StillClarity.SKILL.get());
        SpellCaster.clearCooldowns(owner);
        NeoForge.EVENT_BUS.addListener((DamageTransformEvent event) -> {
            if (!done && event.getEntity()==enemy && event.getSource().getEntity()==owner && event.getSource().is(ModDamageTypes.MAGIC)
                    && !CombatPipeline.isDirectAttack(enemy, event.getSource())) { counters++; counterDamage=event.getAmount(); }
        });
        NeoForge.EVENT_BUS.addListener((SpellEvent.PreCast event) -> {
            if (rejectWard && event.context().caster() == owner && event.context().spell() == StillClarity.SKILL.get())
                event.setCanceled(true);
        });
        NeoForge.EVENT_BUS.addListener((SpellEvent.End event) -> {
            if (!done && event.context().caster() == owner && event.context().spell() == StariverBlades.DANCE.get()
                    && event.reason() == CastEndReason.REPLACED) replaced++;
        });
        long start=owner.level().getGameTime();
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST,(PlayerTickEvent.Post event) -> {
            if (event.getEntity()!=owner || done || failure!=null) return;
            try { step((int)(owner.level().getGameTime()-start)); } catch (Throwable error) { failure=error; }
        });
    }
    private void arm() {
        SpellCaster.setCooldown(owner, StillClarity.SKILL,0); Mana.set(owner,0);
        check.accept("instant ward from zero mana",SpellCaster.cast(owner, StillClarity.SKILL, CastSource.PLAYER).succeeded() && Mana.get(owner)==0);
        check.accept("50 tick visible mob effect",owner.getEffect(StillClarity.EFFECT).getDuration()==50 && owner.getEffect(StillClarity.EFFECT).showIcon());
        check.accept("sword stance, sword in hand, sword boon",StariverPassives.weapon(owner).orElseThrow()==Weapon.SWORD
                && owner.getMainHandItem().is(RescueItems.GALE_SWORD) && StariverPassives.hasEffect(owner, Weapon.SWORD));
        check.accept("fixed sword becomes the shared current weapon",StariverPassives.sequenceWeapon(owner).orElseThrow()==Weapon.SWORD);
    }
    private void checkDanceInterrupt() {
        arm();
        int cooldown = SpellCaster.cooldown(owner, StillClarity.SKILL);
        check.accept("unaffordable dance preserves clarity",
                SpellCaster.cast(owner, StariverBlades.DANCE, CastSource.PLAYER).failure() == CastFailure.NOT_ENOUGH_MANA
                && owner.hasEffect(StillClarity.EFFECT) && StillClarity.remaining(owner) == StillClarity.DURATION);
        Mana.set(owner, Mana.max(owner));
        SpellCaster.setCooldown(owner, StariverBlades.DANCE, 20);
        check.accept("dance on cooldown preserves clarity",
                SpellCaster.cast(owner, StariverBlades.DANCE, CastSource.PLAYER).failure() == CastFailure.ON_COOLDOWN
                && owner.hasEffect(StillClarity.EFFECT) && StillClarity.remaining(owner) == StillClarity.DURATION);
        SpellCaster.setCooldown(owner, StariverBlades.DANCE, 0);
        double mana = Mana.get(owner);
        check.accept("even a ready dance cannot start during clarity",
                SpellCaster.cast(owner, StariverBlades.DANCE, CastSource.PLAYER).failure() == CastFailure.EVENT_CANCELLED
                && !SpellCaster.isCasting(owner) && Mana.get(owner) == mana && SpellCaster.cooldown(owner, StariverBlades.DANCE) == 0
                && owner.hasEffect(StillClarity.EFFECT) && StillClarity.remaining(owner) == StillClarity.DURATION
                && SpellCaster.cooldown(owner, StillClarity.SKILL) == cooldown);
        StillClarity.cancel(owner);
        check.accept("dance starts after clarity ends", SpellCaster.cast(owner, StariverBlades.DANCE, CastSource.PLAYER).succeeded());
        var warmup = SpellCaster.activeCast(owner).orElseThrow();
        check.accept("sword shortens the 20 tick warmup to 13", warmup.channelWarmup() && Math.abs(warmup.chantLength()-13)<.001);
        check.accept("cooling clarity preserves the same warmup",
                SpellCaster.cast(owner, StillClarity.SKILL, CastSource.PLAYER).failure() == CastFailure.ON_COOLDOWN
                && SpellCaster.activeCast(owner).orElseThrow() == warmup);
        SpellCaster.setCooldown(owner, StillClarity.SKILL, 0);
        rejectWard = true;
        check.accept("vetoed clarity preserves the same warmup",
                SpellCaster.cast(owner, StillClarity.SKILL, CastSource.PLAYER).failure() == CastFailure.EVENT_CANCELLED
                && SpellCaster.activeCast(owner).orElseThrow() == warmup);
        rejectWard = false;
        check.accept("clarity replaces warmup before spending mana or earning dance cooldown",
                SpellCaster.cast(owner, StillClarity.SKILL, CastSource.PLAYER).succeeded() && replaced == 1
                && !SpellCaster.isCasting(owner) && owner.hasEffect(StillClarity.EFFECT)
                && Mana.get(owner) == mana && SpellCaster.cooldown(owner, StariverBlades.DANCE) == 0);
        StillClarity.cancel(owner);
        check.accept("restart dance for channel interruption", SpellCaster.cast(owner, StariverBlades.DANCE, CastSource.PLAYER).succeeded());
    }
    private void spend() {
        Mana.set(owner,100);
        if (StariverPassives.sequenceWeapon(owner).orElseThrow()==Weapon.SPEAR) {
            check.accept("spend salvo layer on spear while holding fixed sword",SpellCaster.cast(owner,RelicSalvo.SKILL,CastSource.PLAYER).succeeded());
            check.accept("rotation continues from salvo's sword",SpellCaster.cast(owner,ThreefoldRotation.SKILL,CastSource.PLAYER).succeeded());
            return;
        }
        check.accept("spend rotation layer",SpellCaster.cast(owner,ThreefoldRotation.SKILL,CastSource.PLAYER).succeeded());
        check.accept("spend salvo layer",SpellCaster.cast(owner,RelicSalvo.SKILL,CastSource.PLAYER).succeeded());
    }
    private void step(int tick) {
        switch (tick) {
            case 5 -> {
                arm();
                check.accept("22 second base cooldown",StillClarity.SKILL.get().properties().cooldownTicks()==440
                        && SpellCaster.cooldown(owner,StillClarity.SKILL)==Math.round(440*ModAttributes.value(owner,"cooldown_multiplier")));
                var speed = owner.getAttribute(Attributes.MOVEMENT_SPEED).getModifier(
                        com.xxttcrystal.cube_tale_dimensional_rescue.DimensionalRescue.id("clarity_speed"));
                check.accept("clarity speed bonus",speed != null && Math.abs(speed.amount()-.4)<1e-6);
                enemy=EntityType.COW.create(owner.serverLevel()); enemy.setNoAi(true);
                enemy.moveTo(.5,-60,2.5,0,0); owner.serverLevel().addFreshEntity(enemy);
                float before = enemy.getHealth();
                owner.attack(enemy);
                check.accept("ward prevents the player's melee strike",enemy.getHealth()==before && owner.hasEffect(StillClarity.EFFECT));
                Mana.set(owner,100);
                check.accept("ward rejects an otherwise payable player cast",SpellCaster.cast(owner,ThreefoldRotation.SKILL,CastSource.PLAYER).failure()==CastFailure.EVENT_CANCELLED && Mana.get(owner)==100);
                float health=owner.getHealth();
                check.accept("sourceless damage blocked without discharge",!owner.hurt(owner.damageSources().fall(),10) && owner.getHealth()==health && owner.hasEffect(StillClarity.EFFECT));
            }
            case 54 -> check.accept("tick 49 still protected",StillClarity.remaining(owner)==1 && owner.hasEffect(StillClarity.EFFECT));
            case 55 -> {
                check.accept("tick 50 expires without counter",StillClarity.remaining(owner)==0 && !owner.hasEffect(StillClarity.EFFECT) && counters==0);
                check.accept("no early recast after timeout",SpellCaster.cast(owner,StillClarity.SKILL,CastSource.PLAYER).failure()==CastFailure.ON_COOLDOWN);
                float before=enemy.getHealth();
                owner.attack(enemy);
                check.accept("melee restored when ward expires", enemy.getHealth()<before);
                enemy.discard(); enemy=null;
                spend();
            }
            case 106 -> { spend(); arm(); }
            case 116 -> {
                enemy=EntityType.COW.create(owner.serverLevel()); enemy.setNoAi(true);
                enemy.getAttribute(Attributes.MAX_HEALTH).setBaseValue(250); enemy.setHealth(250);
                enemy.moveTo(.5,-60,5.5,0,0); owner.serverLevel().addFreshEntity(enemy);
                var board=owner.getScoreboard(); var team=board.addPlayerTeam("clarity_ally");
                board.addPlayerToTeam(owner.getScoreboardName(), team); board.addPlayerToTeam(enemy.getScoreboardName(),team);
                float hp=owner.getHealth();
                check.accept("ally attack blocked with no counter",!owner.hurt(owner.damageSources().mobAttack(enemy),3) && owner.getHealth()==hp && owner.hasEffect(StillClarity.EFFECT));
                board.removePlayerTeam(team);
                Vec3 original=owner.position();
                for (var pos: BlockPos.betweenClosed(-2,-60,3,2,-57,5)) if (!pos.equals(enemy.blockPosition()) && !pos.equals(enemy.blockPosition().above())) owner.serverLevel().setBlockAndUpdate(pos,Blocks.STONE.defaultBlockState());
                check.accept("solid rear will not teleport or discharge",!owner.hurt(owner.damageSources().mobAttack(enemy),7) && owner.position().equals(original) && owner.hasEffect(StillClarity.EFFECT));
                for (var pos: BlockPos.betweenClosed(-2,-60,3,2,-57,5)) owner.serverLevel().setBlockAndUpdate(pos,Blocks.AIR.defaultBlockState());
            }
            case 122 -> {
                var before1=SpellCaster.charges(owner,ThreefoldRotation.SKILL); var before2=SpellCaster.charges(owner,RelicSalvo.SKILL);
                var arrow=EntityType.ARROW.create(owner.serverLevel()); arrow.setOwner(enemy);
                Vec3 before=owner.position(); float hp=owner.getHealth();
                double expected=3.25*owner.getAttributeValue(Attributes.ATTACK_DAMAGE)*ModAttributes.value(owner,"spell_power");
                check.accept("projectile blocked; next-hit passive shield untouched",!owner.hurt(owner.damageSources().arrow(arrow,enemy),12) && owner.getHealth()==hp && StariverPassives.guarded(owner));
                check.accept("one attributed magic counter using general power",counters==1 && Math.abs(counterDamage-expected)<.001 && enemy.getHealth()<250);
                check.accept("blink behind attacker, face them and push away",owner.distanceToSqr(before)>1 && owner.getZ()<enemy.getZ() && owner.getLookAngle().z>.8 && enemy.getDeltaMovement().z>0);
                check.accept("trigger consumes ward, keeps sword",!owner.hasEffect(StillClarity.EFFECT) && StillClarity.remaining(owner)==0 && StariverPassives.weapon(owner).orElseThrow()==Weapon.SWORD);
                var after1=SpellCaster.charges(owner,ThreefoldRotation.SKILL); var after2=SpellCaster.charges(owner,RelicSalvo.SKILL);
                check.accept("both pools recover precisely one, no interval or timer reset",before1.current()==1 && before2.current()==1 && after1.current()==2 && after2.current()==2
                        && before1.intervalRemaining()>0 && before1.intervalRemaining()==after1.intervalRemaining() && before2.intervalRemaining()==after2.intervalRemaining()
                        && before1.rechargeRemaining()==after1.rechargeRemaining() && before2.rechargeRemaining()==after2.rechargeRemaining());
                check.accept("refund caps at pool size",SpellCaster.restoreCharges(owner,ThreefoldRotation.SKILL,99)==1 && SpellCaster.restoreCharges(owner,ThreefoldRotation.SKILL,1)==0);
                counterTick=owner.level().getGameTime();
            }
            case 145 -> {
                check.accept("counter does not rearm",owner.hurt(owner.damageSources().fall(),3) && counters==1);
                arm(); owner.removeEffect(StillClarity.EFFECT);
                check.accept("dispel clears ward marker",StillClarity.remaining(owner)==0);
                enemy.discard(); enemy = null;
                checkDanceInterrupt();
            }
            case 168 -> {
                var channel = SpellCaster.activeCast(owner).orElseThrow();
                check.accept("manual stop still blocked in dance", channel.channeling() && StariverBlades.dual(owner)
                        && !SpellCaster.cancel(owner));
                check.accept("cooling clarity cannot end the channel",
                        SpellCaster.cast(owner, StillClarity.SKILL, CastSource.PLAYER).failure() == CastFailure.ON_COOLDOWN
                        && SpellCaster.activeCast(owner).orElseThrow() == channel);
                SpellCaster.setCooldown(owner, StillClarity.SKILL, 0);
                check.accept("only clarity ready to interrupt dance",
                        SpellCaster.readiness(owner, StillClarity.SKILL, CastSource.PLAYER, CastOptions.DEFAULT).succeeded()
                        && SpellCaster.cast(owner, ThreefoldRotation.SKILL, CastSource.PLAYER).failure() == CastFailure.ALREADY_CASTING
                        && !StillClarity.SKILL.get().canReplaceCast(StariverBlades.COMBO.get()));
                requestWard = true;
            }
            default -> {
                if (tick > 230) throw new AssertionError("client did not switch from dance to clarity");
                if (!clientCleared) return;
                check.accept("one cast key press replaces the channel and arms clarity",
                        replaced == 2 && !SpellCaster.isCasting(owner) && owner.hasEffect(StillClarity.EFFECT)
                        && StillClarity.remaining(owner) > 0 && SpellCaster.cooldown(owner, StillClarity.SKILL) > 0);
                check.accept("interrupted channel keeps its cost and cooldown",
                        Math.abs(Mana.get(owner) - (Mana.max(owner) - 225)) < .01 && SpellCaster.cooldown(owner, StariverBlades.DANCE) > 0);
                check.accept("dance stances, speed and control immunity removed",
                        !StariverBlades.threeStances(owner) && owner.getAttribute(Attributes.MOVEMENT_SPEED).getModifier(
                                com.xxttcrystal.cube_tale_dimensional_rescue.DimensionalRescue.id("blade_dance/speed/0")) == null
                        && !com.xxttcrystal.cube_tale_magic_lib.api.effect.ActionRestrictions.controlImmune(owner));
                owner.server.getCommands().performPrefixedCommand(owner.createCommandSourceStack().withPermission(2),"character remove");
                check.accept("role exit cleans ward and fixed slot",!owner.hasEffect(StillClarity.EFFECT) && StillClarity.remaining(owner)==0 && !CharacterSkills.available(owner).contains(StillClarity.SKILL.get()));
                done=true;
            }
        }
    }
}
