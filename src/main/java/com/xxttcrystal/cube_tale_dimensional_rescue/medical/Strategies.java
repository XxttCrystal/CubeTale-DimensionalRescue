package com.xxttcrystal.cube_tale_dimensional_rescue.medical;

import com.xxttcrystal.cube_tale_dimensional_rescue.DimensionalRescue;
import com.xxttcrystal.cube_tale_dimensional_rescue.api.Characters;
import com.xxttcrystal.cube_tale_dimensional_rescue.character.*;
import com.xxttcrystal.cube_tale_dimensional_rescue.ice.IceCombat;
import com.xxttcrystal.cube_tale_magic_lib.api.effect.PlayerRescue;
import com.xxttcrystal.cube_tale_magic_lib.api.spell.*;
import com.xxttcrystal.cube_tale_magic_lib.api.vitality.Vitality;
import com.xxttcrystal.cube_tale_magic_lib.registry.ModAttributes;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import com.xxttcrystal.cube_tale_magic_lib.api.spell.event.SpellChainEndEvent;
import com.xxttcrystal.cube_tale_magic_lib.registry.ElementTypes;
import com.xxttcrystal.cube_tale_magic_lib.registry.Spells;
import com.xxttcrystal.cube_tale_magic_lib.spell.SpellPipeline;
import java.util.Comparator;
import java.util.List;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class Strategies {
    private static final DeferredRegister<Spell> SKILLS = DeferredRegister.create(Spells.REGISTRY_KEY, DimensionalRescue.MOD_ID);
    private static final DeferredRegister<SpellChain> CHAINS = DeferredRegister.create(Spells.CHAIN_REGISTRY_KEY, DimensionalRescue.MOD_ID);
    public static final DeferredHolder<Spell,Spell> AID = SKILLS.register("emergency_aid", Aid::new);
    public static final DeferredHolder<Spell,Spell> SUPPORT = SKILLS.register("hormone_support", Support::new);
    public static final DeferredHolder<Spell,Spell> DENIAL = SKILLS.register("protective_denial", Denial::new);
    public static final DeferredHolder<Spell,Spell> MELTDOWN = SKILLS.register("meltdown", Meltdown::new);
    public static final DeferredHolder<Spell,Spell> REBIRTH = SKILLS.register("rebirth", Recall::new);
    public static final List<DeferredHolder<Spell,Spell>> ORDER = List.of(AID,SUPPORT,DENIAL,MELTDOWN,REBIRTH);
    public static final DeferredHolder<SpellChain,SpellChain> VOLLEY = CHAINS.register("protective_denial",
            () -> SpellChain.builder().head(DENIAL).thenManual(DENIAL,160).loopTo(1).maxSegments(3).build());
    // Lost marks can be replaced. The third successful action closes the chain, not the free exit key.
    public static final DeferredHolder<SpellChain,SpellChain> RESCUE = CHAINS.register("rebirth",
            () -> SpellChain.builder().head(REBIRTH).thenManual(REBIRTH,600).loopTo(1).maxSegments(Integer.MAX_VALUE)
                    .cooldown(0).manaPerSegment().build());

    public static void register(IEventBus bus) {
        SKILLS.register(bus);
        CHAINS.register(bus);
        Medicine.register(bus);
        MedicalUnit.register(bus);
        Rebirth.register(bus);
        MedicalFx.SOUNDS.register(bus);
        bus.addListener(MedicalFx::register);
        NeoForge.EVENT_BUS.addListener((SpellChainEndEvent e) -> {
            if (e.chain().value()==RESCUE.get() && e.caster() instanceof ServerPlayer p) Rebirth.unmark(p);
        });
    }

    public static boolean owner(Player p) { return Characters.selectedId(p).filter(Characters.BINGTANG::equals).isPresent(); }

    public static void leave(ServerPlayer p) {
        if (owner(p)) {
            SpellPipeline.cancelCharacterChain(p,VOLLEY,CastEndReason.INTERRUPTED_CONDITION);
            SpellPipeline.cancelCharacterChain(p,RESCUE,CastEndReason.INTERRUPTED_CONDITION);
            Medicine.leave(p);
            Rebirth.unmark(p);
        }
        Medicine.removeShield(p);
    }

    public static double healing(LivingEntity p) {
        return ModAttributes.value(p,"spell_power") * ModAttributes.value(p,"light_power");
    }

    private abstract static class Strategy extends Spell {
        Strategy(int cost,int seconds,int ticks,boolean interrupt) {
            super(SpellProperties.builder(ticks==0?CastMode.INSTANT:CastMode.CHANT_RELEASE)
                    .primaryElement(ElementTypes.LIGHT.getKey()).level(1,1).noBook()
                    .manaCost(cost).cooldown(seconds*20).chantTicks(ticks)
                    .interrupt(SpellInterruptRules.DEFAULT.withDamage(interrupt)).build());
        }
        @Override public boolean characterSkill() { return true; }
        @Override public TargetRule targetRule() { return TargetRule.NONE; }
        @Override public boolean reacquireOnManualRecast() { return true; }
        @Override public boolean sharesCharacterChainWindow(Spell other) {
            return other == REBIRTH.get() || other == DENIAL.get();
        }
        @Override public boolean canContinue(SpellCastContext ctx) {
            return ctx.caster() instanceof ServerPlayer p && owner(p) && p.isAlive() && !p.isSpectator()
                    && !PlayerRescue.downed(p) && !Rebirth.busy(p);
        }
        @Override public final CastResult checkPreCast(SpellCastContext ctx) {
            return canContinue(ctx) && allowed((ServerPlayer)ctx.caster(),ctx)
                    ? CastResult.success() : CastResult.fail(CastFailure.SPELL_REJECTED);
        }
        boolean allowed(ServerPlayer p,SpellCastContext ctx) { return true; }
    }

    private static final class Aid extends Strategy {
        Aid() { super(45,18,0,false); }
        private static final TargetRule RULE = TargetRule.of(TargetingSpec.entity(42).filtered(IceCombat::ally),
                SpellIndicator.tether(0xC0BAFF52),SpellIndicator.ring(SpellIndicator.Anchor.TARGET,.65f,0xDEFAFFA1))
                .withSelector(ctx -> select(ctx.caster()));
        @Override public TargetRule targetRule() { return RULE; }
        @Override public SpellTarget previewTarget(LivingEntity p,int level,int segment) { return select(p); }
        private static int priority(Player q) {
            return PlayerRescue.downed(q) ? 0 : Vitality.isCritical(q) ? 1 : 2;
        }
        private static int remaining(Player q) {
            return q instanceof ServerPlayer s && PlayerRescue.downed(q)
                    ? team.creative.playerrevive.server.PlayerReviveServer.getBleeding(s).timeLeft() : 0;
        }
        private static SpellTarget select(LivingEntity p) {
            var order=Comparator.comparingInt(Aid::priority).thenComparingInt(Aid::remaining)
                    .thenComparingDouble(q -> PlayerRescue.downed(q)?0:Vitality.getLogicalHealth(q)/q.getMaxHealth())
                    .thenComparingDouble(q -> PlayerRescue.downed(q)?0:Vitality.getLogicalHealth(q))
                    .thenComparingDouble(q -> p.distanceToSqr(q)).thenComparing(Player::getUUID);
            return p.level().players().stream().filter(q -> IceCombat.ally(p,q) && p.distanceToSqr(q)<=42*42
                    && p.getLookAngle().dot(q.getEyePosition().subtract(p.getEyePosition()).normalize())>=Math.sqrt(.5)
                    && TargetSelector.canLock(p,q) && p.hasLineOfSight(q))
                    .min(order).<SpellTarget>map(SpellTarget.EntityTarget::of).orElse(SpellTarget.NONE);
        }
        @Override boolean allowed(ServerPlayer p,SpellCastContext ctx) {
            ctx.setTarget(select(p));
            return ctx.targetEntity() instanceof ServerPlayer;
        }
        @Override public int cooldownTicks(SpellCastContext ctx) { return ctx.data().getBoolean("revived")?560:360; }
        @Override public void onResolve(SpellCastContext ctx) {
            var p=(ServerPlayer)ctx.caster();
            var q=(ServerPlayer)ctx.targetEntity();
            if (PlayerRescue.downed(q)) ctx.data().putBoolean("revived",PlayerRescue.assist(q,1));
            Medicine.direct(p,q,20*healing(p));
            Medicine.shield(q,12);
            Medicine.blockHealing(p,q);
            MedicalFx.pair(MedicalFx.Kind.AID,p,q,76);
        }
    }

    private static final class Support extends Strategy {
        Support() { super(120,50,16,true); }
        private static final TargetRule RULE = TargetRule.of(TargetingSpec.entity(64)
                .filtered((p,q) -> IceCombat.ally(p,q) && !PlayerRescue.downed((Player)q)),
                SpellIndicator.tether(0xC0B4FF4E));
        @Override public TargetRule targetRule() { return RULE; }
        @Override public boolean canContinue(SpellCastContext ctx) {
            return super.canContinue(ctx) && ctx.targetEntity() instanceof ServerPlayer q
                    && IceCombat.ally(ctx.caster(),q) && !PlayerRescue.downed(q) && ctx.caster().distanceToSqr(q)<=4096;
        }
        @Override public void onResolve(SpellCastContext ctx) { Medicine.link((ServerPlayer)ctx.caster(),(ServerPlayer)ctx.targetEntity()); }
    }

    private static final class Denial extends Strategy {
        Denial() { super(100,45,8,true); }
        @Override public void onResolve(SpellCastContext ctx) { MedicalUnit.launch((ServerPlayer)ctx.caster()); }
    }

    private static final class Meltdown extends Strategy {
        Meltdown() { super(200,135,16,false); }
        @Override public void onResolve(SpellCastContext ctx) {
            var p=(ServerPlayer)ctx.caster();
            p.addEffect(new MobEffectInstance(Medicine.MELTDOWN,600,0,false,false,true),p);
            Medicine.full(p);
            Ampoule.refresh(p);
            MedicalFx.pair(MedicalFx.Kind.MELTDOWN,p,p,600);
        }
    }

    private static final class Recall extends Strategy {
        Recall() { super(600,325,0,false); }
        @Override public TargetRule targetRule() { return Rebirth.RULE; }
        @Override public SpellTarget previewTarget(LivingEntity p,int level,int segment) {
            return segment<2 ? TargetSelector.acquire(p,Rebirth.RULE.targeting()) : SpellTarget.NONE;
        }
        @Override public double manaCost(LivingEntity p,int level,int segment) {
            return (p instanceof ServerPlayer s ? Rebirth.ready(s) : segment>=2) ? 600 : 0;
        }
        @Override boolean allowed(ServerPlayer p,SpellCastContext ctx) { return Rebirth.prepare(p,ctx); }
        @Override public void onResolve(SpellCastContext ctx) { Rebirth.resolve((ServerPlayer)ctx.caster(),ctx); }
    }
}
