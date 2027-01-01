package com.xxttcrystal.cube_tale_dimensional_rescue.fun;

import com.xxttcrystal.cube_tale_dimensional_rescue.DimensionalRescue;
import com.xxttcrystal.cube_tale_dimensional_rescue.ice.IceCombat;
import com.xxttcrystal.cube_tale_magic_lib.api.spell.*;
import com.xxttcrystal.cube_tale_magic_lib.api.spell.event.SpellChainEndEvent;
import com.xxttcrystal.cube_tale_magic_lib.registry.ElementTypes;
import com.xxttcrystal.cube_tale_magic_lib.registry.Spells;
import java.util.List;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;
import static com.xxttcrystal.cube_tale_dimensional_rescue.fun.Fun10156.*;

public final class ReaperSkills {
    private ReaperSkills() {}
    private static final DeferredRegister<Spell> SPELLS = DeferredRegister.create(Spells.REGISTRY_KEY, DimensionalRescue.MOD_ID);
    private static final DeferredRegister<SpellChain> CHAINS = DeferredRegister.create(Spells.CHAIN_REGISTRY_KEY, DimensionalRescue.MOD_ID);
    private static final int TEAL = 0xC065F7D9;
    private static final TargetRule SOUL_LOCK = TargetRule.of(TargetingSpec.entity(48).filtered(ReaperFx::enemy),
            SpellIndicator.tether(TEAL), SpellIndicator.ring(SpellIndicator.Anchor.TARGET,10,TEAL));
    private static final TargetRule MIRROR_LOCK = TargetRule.of(TargetingSpec.entity(24).filtered(ReaperFx::enemy).optional(),
            SpellIndicator.tether(0xECDA90FF)).withSelector(ctx -> stage(ctx) > 0 ? SpellTarget.NONE : null);
    private static final TargetRule LANDING = TargetRule.of(TargetingSpec.position(48).optional())
            .withSelector(ctx -> stage(ctx) == 7 ? null : SpellTarget.NONE);

    public static final DeferredHolder<Spell,Spell> GHOST = register("ghost",30,0,10,TargetRule.NONE);
    public static final DeferredHolder<Spell,Spell> SOUL = register("soul",25,100,48,SOUL_LOCK);
    public static final DeferredHolder<Spell,Spell> PASSAGE = register("passage",25,85,30,TargetRule.NONE);
    public static final DeferredHolder<Spell,Spell> MIRROR = register("mirror",25,85,20,MIRROR_LOCK);
    public static final DeferredHolder<Spell,Spell> KNELL = register("knell",100,800,300,LANDING);
    public static final List<DeferredHolder<Spell,Spell>> ORDER = List.of(GHOST,SOUL,PASSAGE,MIRROR,KNELL);
    public static final DeferredHolder<SpellChain,SpellChain> RECALL = CHAINS.register("fun_ghost",
            () -> SpellChain.builder().head(GHOST).thenManual(GHOST,668).maxSegments(2).exclusive().build());
    public static final DeferredHolder<SpellChain,SpellChain> RETURN = CHAINS.register("fun_passage",
            () -> SpellChain.builder().head(PASSAGE).thenManual(PASSAGE,500).maxSegments(2).build());
    public static final DeferredHolder<SpellChain,SpellChain> SWAP = CHAINS.register("fun_mirror",
            () -> SpellChain.builder().head(MIRROR).thenManual(MIRROR,160).loopTo(1).maxSegments(5).build());
    public static final DeferredHolder<SpellChain,SpellChain> TOLLS = CHAINS.register("fun_knell",
            () -> SpellChain.builder().head(KNELL).thenManual(KNELL,40,400).loopTo(1).maxSegments(8).build());

    private static DeferredHolder<Spell,Spell> register(String name,int spirit,int mana,int cd,TargetRule rule) {
        return SPELLS.register("fun_"+name, () -> new Rite(spirit, mana, cd, rule, name.equals("passage")));
    }
    static void register(IEventBus bus) {
        SPELLS.register(bus);
        CHAINS.register(bus);
        NeoForge.EVENT_BUS.addListener((SpellChainEndEvent e) -> {
            if (!(e.caster() instanceof ServerPlayer p)) return;
            Life life = p.getExistingDataOrNull(LIVE);
            if (life == null) return;
            var chain = e.chain().value();
            if (chain == RECALL.get()) finish(p,false,true);
            if (chain == RETURN.get()) life.crossing = null;
            if (chain == SWAP.get() && life.mirror != null) { life.mirror.close(); life.mirror = null; }
            if (chain == TOLLS.get() && life.bell != null) life.bell.end(p);
        });
    }
    private static int stage(SpellCastContext ctx) { return ctx.chain() == null ? 0 : ctx.chain().segment(); }

    private static final class Rite extends Spell implements SpellIndicator.Layout {
        final int cost;
        final TargetRule rule;
        Rite(int spirit,int mana,int cd,TargetRule rule,boolean chant) {
            super(SpellProperties.builder(chant ? CastMode.CHANT_RELEASE : CastMode.INSTANT)
                    .level(1,1).cooldown(cd*20).manaCost(mana).chantTicks(chant ? 16 : 0)
                    .primaryElement(ElementTypes.DARK.getKey()).noBook().build());
            this.cost = spirit;
            this.rule = rule;
        }
        @Override public boolean characterSkill() { return true; }
        @Override public TargetRule targetRule() { return rule; }
        @Override public boolean reacquireOnManualRecast() { return true; }
        @Override public boolean skipChant(SpellCastContext ctx) { return stage(ctx)>0; }
        @Override public boolean sharesCharacterChainWindow(Spell other) {
            return other instanceof Rite && this != GHOST.get() && other != GHOST.get();
        }
        @Override public SpellTarget previewTarget(LivingEntity caster, int level, int stage) {
            if (this == PASSAGE.get()) return stage == 0 ? new SpellTarget.PositionTarget(Crossing.landing(caster)) : SpellTarget.NONE;
            if (this == MIRROR.get() && stage>0) return SpellTarget.NONE;
            if (this == KNELL.get() && stage!=7) return stage==0 ? SpellTarget.SELF : SpellTarget.NONE;
            return TargetSelector.acquire(caster,rule.targeting());
        }
        @Override public List<SpellIndicator.Placed> previewAreas(LivingEntity caster, SpellTarget target, int form) {
            if (this == PASSAGE.get() && target instanceof SpellTarget.PositionTarget at)
                return List.of(new SpellIndicator.Placed(SpellIndicator.ring(SpellIndicator.Anchor.TARGET,4,0xA058DFC7),at.pos()));
            if (this == KNELL.get()) {
                // The field stays where it was opened. Once active, show only the next attack.
                var area=switch (target) {
                    case SpellTarget.Self ignored -> new SpellIndicator.Placed(
                            SpellIndicator.ring(SpellIndicator.Anchor.CASTER,12,0x997B69CB),caster.position());
                    case SpellTarget.PositionTarget at -> new SpellIndicator.Placed(
                            SpellIndicator.ring(SpellIndicator.Anchor.TARGET,16,0xB7BB88EE),at.pos());
                    default -> new SpellIndicator.Placed(SpellIndicator.line(8,5,0xA7BC91DB),caster.position());
                };
                return List.of(area);
            }
            // Layout augments the static target rule. The renderer already draws its own indicators.
            return List.of();
        }
        @Override public CastResult checkPreCast(SpellCastContext ctx) {
            if (!(ctx.caster() instanceof ServerPlayer p) || !owner(p) || !p.isAlive() || p.isSpectator())
                return CastResult.fail(CastFailure.INVALID_CASTER);
            var life = p.getData(LIVE);
            int stage = stage(ctx);
            if (ctx.chain()==null && this != SOUL.get() || ghost(p) && this != GHOST.get())
                return CastResult.fail(CastFailure.SPELL_REJECTED);
            if (stage == 0) {
                if (this == KNELL.get() && DeathKnell.used(p)>=2) return CastResult.fail(CastFailure.SPELL_REJECTED,
                        Component.translatable("fun.knell.exhausted"));
                if (spirit(p) < cost) return CastResult.fail(CastFailure.SPELL_REJECTED,Component.translatable("fun.spirit.low",cost));
                if ((this==SOUL.get() || this==MIRROR.get()) && !ReaperFx.enemy(p,ctx.targetEntity()))
                    return CastResult.fail(CastFailure.NO_TARGET);
            } else if (this==GHOST.get() && (life.body == null || !life.body.isAlive())
                    || this==PASSAGE.get() && life.crossing == null || this==MIRROR.get() && life.mirror == null
                    || this==KNELL.get() && life.bell == null) return CastResult.fail(CastFailure.SPELL_REJECTED);
            // Only swapping has a two-second interval. A crouching finisher stays available.
            if (this==MIRROR.get() && stage>0 && !p.isShiftKeyDown()) {
                if (now(p)<ctx.data().getLong("next_swap")) return CastResult.fail(CastFailure.ON_COOLDOWN);
                if (!life.mirror.canSwap(p)) return CastResult.fail(CastFailure.SPELL_REJECTED);
            }
            if (stage==7 && !(ctx.target() instanceof SpellTarget.PositionTarget)) return CastResult.fail(CastFailure.NO_TARGET);
            return CastResult.success();
        }
        @Override public boolean canContinue(SpellCastContext ctx) {
            return ctx.caster() instanceof ServerPlayer p && owner(p) && (stage(ctx)>0 || spirit(p)>=cost);
        }
        @Override public void onChantStart(SpellCastContext ctx) {
            if (this==PASSAGE.get() && stage(ctx)==0 && ctx.caster() instanceof ServerPlayer p)
                ReaperCue.send(p,ReaperCue.Kind.CHANT,p.position(),Crossing.landing(p),0);
        }
        @Override public void onResolve(SpellCastContext ctx) {
            ServerPlayer p = (ServerPlayer)ctx.caster();
            Life life = p.getData(LIVE);
            int stage = stage(ctx);
            if (stage == 0 && this != GHOST.get()) change(p,-cost);
            if (this == GHOST.get()) {
                if (stage == 0) start(p,life);
                else finish(p,true,true);
            } else if (this == SOUL.get()) {
                if (life.link != null) life.link.close();
                life.link = new SoulLink(p,(LivingEntity)ctx.targetEntity());
            } else if (this == PASSAGE.get()) {
                if (stage == 0) life.crossing = new Crossing(p,ctx.aimDirection());
                else life.crossing.back(p);
            } else if (this == MIRROR.get()) {
                if (stage==0) life.mirror = new Reflection(p,(LivingEntity)ctx.targetEntity());
                else if (p.isShiftKeyDown()) { life.mirror.reap(p); ctx.finishChainOnCompletion(); }
                else life.mirror.swap(p);
                ctx.data().putLong("next_swap",now(p)+40);
            } else if (stage == 0) life.bell = new DeathKnell(p);
            else if (stage < 7) life.bell.slash(p,ctx.aimDirection());
            else life.bell.last(p,ctx.target().position(p.level()).orElseThrow());
        }
    }
}
