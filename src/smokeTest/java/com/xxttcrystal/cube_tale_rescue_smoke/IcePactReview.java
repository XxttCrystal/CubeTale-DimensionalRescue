package com.xxttcrystal.cube_tale_rescue_smoke;

import com.xxttcrystal.cube_tale_dimensional_rescue.api.Characters;
import com.xxttcrystal.cube_tale_dimensional_rescue.character.CharacterSelection;
import com.xxttcrystal.cube_tale_dimensional_rescue.character.IceEffects;
import com.xxttcrystal.cube_tale_dimensional_rescue.ice.*;
import com.xxttcrystal.cube_tale_dimensional_rescue.white.WhiteMage;
import com.xxttcrystal.cube_tale_magic_lib.api.combat.CombatActions;
import com.xxttcrystal.cube_tale_magic_lib.api.damage.DamageTransformEvent;
import com.xxttcrystal.cube_tale_magic_lib.api.spell.*;
import com.xxttcrystal.cube_tale_magic_lib.effect.ColdEffects;
import com.xxttcrystal.cube_tale_magic_lib.mana.Mana;
import com.xxttcrystal.cube_tale_magic_lib.registry.ModAttributes;
import java.util.function.BiConsumer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.scores.PlayerTeam;
import static com.xxttcrystal.cube_tale_dimensional_rescue.ice.IceSkills.*;
import static com.xxttcrystal.cube_tale_rescue_smoke.IceActiveSmoke.move;

/** Integrated server with two additional in-memory players. No synthetic input. */
final class IcePactReview {
    private final BiConsumer<Boolean,String> check;
    private IceActiveSmoke.Peer partner, soul;
    private ServerPlayer ally;
    private IceStatue statue;
    private PlayerTeam team;
    private int age, ownerHits, allyHits, freezes;
    private Mob subject;
    private double freezeAmount;
    volatile boolean done;

    IcePactReview(BiConsumer<Boolean,String> check) { this.check = check; }

    void castHit(SpellDamage.InvulnerabilityEvent e) {
        if (e.target() != statue) return;
        if (e.source().getEntity() == ally) allyHits++;
        else ownerHits++;
    }

    void incoming(DamageTransformEvent e) {
        if (e.getEntity() == subject && e.getOriginalSource().getEntity() == ally
                && e.getOriginalSource().is(DamageTypes.FREEZE)) {
            freezes++;
            freezeAmount += e.getOriginalAmount();
        }
    }

    private void near(double actual, double expected, String label) {
        check.accept(Math.abs(actual - expected) < .001, label + " got " + actual + " expected " + expected);
    }

    private static void ready(ServerPlayer p) {
        p.getAttribute(ModAttributes.get("max_mana")).setBaseValue(500);
        Mana.setWithOverflow(p, 500);
        SpellCaster.refresh(p, CharacterSkills.available(p));
        p.setHealth(p.getMaxHealth());
    }

    private void strike(ServerPlayer owner, int state) {
        subject = IceActiveSmoke.dummy(owner, 2, 5);
        if ((state & 1) != 0) subject.addEffect(new MobEffectInstance(ColdEffects.CHILL, 90));
        if ((state & 2) != 0) subject.addEffect(new MobEffectInstance(ColdEffects.FROZEN, 90));
        freezes = 0;
        freezeAmount = 0;
        double expected = ally.getAttributeValue(Attributes.ATTACK_DAMAGE) * .2 * IceCombat.factor(owner);
        CombatActions.hurt(subject, ally.damageSources().playerAttack(ally), 1);
        near(freezes, state + 1, "shared Frost Edge hits");
        near(freezeAmount, expected * (state + 1), "partner attack with caster factor");
        check.accept(subject.hasEffect(IceEffects.BITE) && subject.getEffect(IceEffects.BITE).getDuration() == 100,
                "five second frostbite");
        subject.discard();
    }

    void tick(ServerPlayer p) throws Exception {
        if (ally != null) ally.doTick();
        var board = p.getScoreboard();
        switch (++age) {
            case 1 -> {
                CharacterSelection.setCharacter(p, Characters.ICE, true);
                partner = IceActiveSmoke.peer(p, "PactArcher");
                soul = IceActiveSmoke.peer(p, "CoffinSoul");
                ally = partner.player();
                CharacterSelection.setCharacter(ally, Characters.WHITE_MAGE, true);
                soul.player().setGameMode(GameType.SPECTATOR);
                team = board.addPlayerTeam("ice_review");
                team.setAllowFriendlyFire(false);
                for (var member : java.util.List.of(p, ally, soul.player()))
                    board.addPlayerToTeam(member.getScoreboardName(), team);
                move(p, 0, 0, 0, 0);
                move(ally, 7, 8, 180, 0);
                move(soul.player(), -6, 7, 0, 0);
                ally.getAttribute(ModAttributes.get("spell_power")).setBaseValue(0);
                ally.setItemInHand(InteractionHand.MAIN_HAND, Items.IRON_SWORD.getDefaultInstance());
                p.setItemInHand(InteractionHand.MAIN_HAND, Items.STICK.getDefaultInstance());
            }
            case 13 -> {
                ready(p);
                ready(ally);
                check.accept(SpellCaster.cast(p, COFFIN, CastSource.PLAYER).succeeded(), "seal spectator");
            }
            case 80 -> {
                var list = p.level().getEntitiesOfClass(IceStatue.class, p.getBoundingBox().inflate(8));
                check.accept(list.size() == 1, "placed a coffin");
                statue = list.getFirst();
                check.accept(IceCombat.damageTarget(p, statue) && IceCombat.damageTarget(ally, statue)
                        && !IceCombat.enemy(p, statue) && !IceCombat.enemy(ally, statue), "friendly damage only");
                check.accept(SpellCaster.cast(p, SLASH, CastSource.PLAYER).succeeded(), "caster slash");
                near(ownerHits, 2, "physical and water both connect");
                near(statue.getHealth(), 200, "physical and water resistance intact");
                move(p, -5, 2, 0, 0);
                move(ally, 0, -3, 0, 5);
            }
            case 88 -> {
                var cast = SpellCaster.castChain(ally, WhiteMage.PETALS, CastSource.PLAYER);
                check.accept(cast.succeeded(), "ally volley " + cast.failure());
            }
            case 125 -> {
                check.accept(allyHits > 0, "friendly White Mage projectile contacts " + allyHits);
                near(statue.getHealth(), 200, "allied physical still resisted");
                board.removePlayerFromTeam(ally.getScoreboardName(), team);
                check.accept(!IceCombat.damageTarget(ally, statue), "enemy cannot select statue");
                statue.invulnerableTime = 0;
                SpellDamage.hurt(statue, ally.damageSources().indirectMagic(ally, ally), 1100);
                near(statue.getHealth(), 200, "enemy damage rejected on server");
                board.addPlayerToTeam(ally.getScoreboardName(), team);
                statue.invulnerableTime = 0;
                SpellDamage.hurt(statue, ally.damageSources().indirectMagic(ally, ally), 40);
                check.accept(statue.getHealth() < 200 && statue.isAlive(), "party magic damages statue");
                statue.invulnerableTime = 0;
                SpellDamage.hurt(statue, ally.damageSources().indirectMagic(ally, ally), 1100);
                check.accept(!statue.isAlive(), "party magic shatters statue");
            }
            case 130 -> {
                check.accept(!soul.player().isSpectator() && soul.player().isAlive(), "revived spectator");
                near(soul.player().getHealth(), soul.player().getMaxHealth() / 2, "revival health");
                move(soul.player(), -6, 7, 0, 0);
                move(p, 0, 0, 0, 1);
                move(ally, 0, 7, 180, 0);
                ready(p);
                ready(ally);
            }
            case 140 -> check.accept(SpellCaster.cast(p, PACT, CastSource.PLAYER).succeeded(), "start Winter Pact");
            case 175 -> {
                check.accept(p.hasEffect(IceEffects.EDGE) && ally.hasEffect(IceEffects.PACT), "pair linked");
                near(IceCombat.factor(ally), 0, "zero personal ice factor");
                check.accept(IceCombat.factor(p) > 0 && p.getAttributeValue(Attributes.ATTACK_DAMAGE)
                        != ally.getAttributeValue(Attributes.ATTACK_DAMAGE), "distinct formula inputs");
                var victim = IceActiveSmoke.dummy(p, -2, 4);
                CombatActions.hurt(victim, p.damageSources().playerAttack(p), 1);
                check.accept(victim.hasEffect(IceEffects.DEVOUR) && victim.getEffect(IceEffects.DEVOUR).getDuration() == 160,
                        "owner applies eight seconds of Frost Ravage");
                victim.discard();
                check.accept(SpellCaster.cast(p, SLASH, CastSource.PLAYER).succeeded(), "consume slash charge");
                int recharge = SpellCaster.charges(p, SLASH).rechargeRemaining();
                SpellCaster.setChainCooldown(ally, WhiteMage.RECALL, 160);
                SpellCaster.setCooldown(p, COFFIN, 160);
                SpellCaster.setCooldown(ally, WhiteMage.ARROW, 160);
                SpellCaster.setCooldown(ally, WhiteMage.SWORDS, 160);
                int fifth = SpellCaster.cooldown(p, PACT);
                p.setHealth(8);
                ally.setHealth(ally.getMaxHealth() / 2);
                strike(p, 0);
                near(p.getHealth(), 8, "exact half no healing");
                near(SpellCaster.cooldown(p, COFFIN), 160, "exact half no recovery");
                ally.setHealth(ally.getMaxHealth());
                strike(p, 1);
                near(SpellCaster.cooldown(p, COFFIN), 140, "caster advances despite low caster HP");
                near(SpellCaster.cooldown(ally, WhiteMage.ARROW), 140, "partner advances");
                near(SpellCaster.charges(p, SLASH).rechargeRemaining(), recharge - 20, "owner charge recovery");
                near(SpellCaster.chainCooldown(ally, WhiteMage.RECALL), 140, "partner chain recovery");
                strike(p, 2);
                near(SpellCaster.cooldown(p, COFFIN), 140, "recovery cooldown owner");
                near(SpellCaster.cooldown(ally, WhiteMage.ARROW), 140, "recovery cooldown ally");
                near(SpellCaster.cooldown(p, PACT), fifth, "caster fifth excluded");
                near(SpellCaster.cooldown(ally, WhiteMage.SWORDS), 160, "partner fifth excluded");
                ally.setHealth(2);
                strike(p, 3);
                near(p.getHealth(), 14, "owner healed");
                near(ally.getHealth(), 8, "partner healed");
                ally.setHealth(2);
                strike(p, 0);
                near(ally.getHealth(), 2, "heal cooldown");
            }
            case 235 -> {
                ally.setHealth(ally.getMaxHealth());
                int before = SpellCaster.cooldown(p, COFFIN);
                int other = SpellCaster.cooldown(ally, WhiteMage.ARROW);
                strike(p, 0);
                near(SpellCaster.cooldown(p, COFFIN), before - 20, "caster again after three seconds");
                near(SpellCaster.cooldown(ally, WhiteMage.ARROW), other - 20, "partner again after three seconds");
                done = true;
            }
        }
    }

    void close() {
        if (partner != null) partner.embedded().finishAndReleaseAll();
        if (soul != null) soul.embedded().finishAndReleaseAll();
    }
}
