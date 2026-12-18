package com.xxttcrystal.cube_tale_dimensional_rescue.white;

import com.xxttcrystal.cube_tale_dimensional_rescue.DimensionalRescue;
import com.xxttcrystal.cube_tale_dimensional_rescue.api.Characters;
import com.xxttcrystal.cube_tale_dimensional_rescue.ice.IceCombat;
import com.xxttcrystal.cube_tale_magic_lib.api.attribute.PlayerAttributeModifiers.Entry;
import com.xxttcrystal.cube_tale_magic_lib.api.effect.PlayerRescue;
import com.xxttcrystal.cube_tale_magic_lib.api.spell.*;
import com.xxttcrystal.cube_tale_magic_lib.api.spell.event.SpellEvent;
import com.xxttcrystal.cube_tale_magic_lib.registry.ModAttributes;
import com.xxttcrystal.cube_tale_magic_lib.registry.Spells;
import com.xxttcrystal.cube_tale_magic_lib.spell.SpellPipeline;
import java.util.List;
import net.combat_roll.api.CombatRoll;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

import static net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation.*;

public final class WhiteMage {
    private static final DeferredRegister<Spell> SKILLS = DeferredRegister.create(Spells.REGISTRY_KEY, DimensionalRescue.MOD_ID);
    private static final DeferredRegister<SpellChain> CHAINS = DeferredRegister.create(Spells.CHAIN_REGISTRY_KEY, DimensionalRescue.MOD_ID);
    public static final DeferredHolder<Spell, Spell> STORM = SKILLS.register("blade_tempest", Tempest::new);
    public static final DeferredHolder<Spell, Spell> NIGHT = SKILLS.register("endless_night", Night::new);
    public static final DeferredHolder<Spell, Spell> BLOOM = SKILLS.register("falling_petals", Petals::new);
    public static final DeferredHolder<Spell, Spell> ARROW = SKILLS.register("dragonpiercer", Dragonpiercer::new);
    public static final DeferredHolder<Spell, Spell> SWORDS = SKILLS.register("infinite_blades", Swords::new);
    public static final List<DeferredHolder<Spell, Spell>> ORDER = List.of(STORM, NIGHT, BLOOM, ARROW, SWORDS);

    public static final DeferredHolder<SpellChain, SpellChain> RECALL = CHAINS.register("blade_tempest",
            () -> SpellChain.builder().head(STORM).thenManual(STORM, 140).build());
    public static final DeferredHolder<SpellChain, SpellChain> PETALS = CHAINS.register("falling_petals",
            () -> SpellChain.builder().head(BLOOM).thenManual(BLOOM, 100).loopTo(1).maxSegments(6).build());

    private WhiteMage() {}

    public static boolean owner(Player p) {
        return Characters.selectedId(p).filter(Characters.WHITE_MAGE::equals).isPresent();
    }

    public static List<Entry> modifiers() {
        return List.of(new Entry(CombatRoll.Attributes.COUNT.entry, 2, ADD_VALUE),
                new Entry(CombatRoll.Attributes.DISTANCE.entry, .15, ADD_MULTIPLIED_BASE),
                new Entry(CombatRoll.Attributes.RECHARGE.entry, .15, ADD_MULTIPLIED_BASE),
                new Entry(ModAttributes.get("physical_damage_resistance"), .15, ADD_VALUE),
                new Entry(ModAttributes.get("charge_speed"), .20, ADD_VALUE),
                new Entry(ModAttributes.get("dodge_chance"), .1, ADD_VALUE),
                new Entry(ModAttributes.get("crit_damage_multiplier"), .1, ADD_VALUE),
                new Entry(Attributes.ATTACK_SPEED, -.4, ADD_MULTIPLIED_TOTAL),
                new Entry(ModAttributes.get("spell_power"), -.6, ADD_MULTIPLIED_TOTAL));
    }

    public static void register(IEventBus bus) {
        SKILLS.register(bus);
        CHAINS.register(bus);
        Echo.register(bus);
        WhitePassives.register(bus);
        Arsenal.register(bus);
        WhiteBlade.register(bus);
        bus.addListener(WhiteFx::register);
        NeoForge.EVENT_BUS.addListener(Swords::validateAtRelease);
    }

    public static void leave(ServerPlayer p) {
        SpellPipeline.active(p).filter(ctx -> ctx.spell() instanceof Skill)
                .ifPresent(ctx -> SpellPipeline.cancel(p, CastEndReason.INTERRUPTED_CONDITION));
        clearWindows(p);
        Arsenal.clear(p);
        WhitePassives.leave(p);
    }

    static void clearWindows(ServerPlayer player) {
        SpellPipeline.cancelCharacterChain(player, RECALL, CastEndReason.INTERRUPTED_CONDITION);
        SpellPipeline.cancelCharacterChain(player, PETALS, CastEndReason.INTERRUPTED_CONDITION);
    }

    private abstract static class Skill extends Spell {
        Skill(CastMode mode, int ticks, int cost, int cooldownSeconds) {
            this(mode, ticks, cost, cooldownSeconds, SpellInterruptRules.NONE);
        }

        Skill(CastMode mode, int ticks, int cost, int cooldownSeconds, SpellInterruptRules rules) {
            super(SpellProperties.builder(mode).level(1, 1).noBook().manaCost(cost)
                    .chantTicks(ticks).cooldown(cooldownSeconds * 20).interrupt(rules).build());
        }

        @Override public boolean characterSkill() { return true; }
        @Override public boolean continuesThroughStun() { return properties().mode() != CastMode.INSTANT; }

        @Override public boolean canContinue(SpellCastContext ctx) {
            return ctx.caster() instanceof ServerPlayer p && owner(p) && p.isAlive() && !PlayerRescue.downed(p);
        }

        @Override public CastResult checkPreCast(SpellCastContext ctx) {
            return canContinue(ctx) ? CastResult.success() : CastResult.fail(CastFailure.NOT_LEARNED);
        }
    }

    static boolean recalling(SpellCastContext ctx) {
        return ctx.spell() == STORM.get() && ctx.chain() != null && ctx.chain().segment() == 1;
    }

    private static final class Tempest extends Skill {
        Tempest() { super(CastMode.INSTANT, 0, 65, 18); }
        @Override public boolean sharesCharacterChainWindow(Spell other) { return other == BLOOM.get(); }
        @Override public TargetRule targetRule() { return TargetRule.NONE; }

        @Override public void onResolve(SpellCastContext ctx) {
            ServerPlayer p = (ServerPlayer) ctx.caster();
            if (recalling(ctx)) {
                Echo.grant(p, Echo.SHADOW, 120);
                Arsenal.of(p).recall(p);
            } else {
                Echo.grant(p, Echo.PIERCE, 120);
                Arsenal.of(p).storm(p, p.isShiftKeyDown());
            }
            SpellCaster.refreshManualWindow(p, PETALS);
        }
    }

    private static final class Night extends Skill {
        Night() { super(CastMode.INSTANT, 0, 0, 32); }
        @Override public TargetRule targetRule() { return TargetRule.NONE; }

        @Override public void onResolve(SpellCastContext ctx) {
            ServerPlayer p = (ServerPlayer) ctx.caster();
            Echo.grant(p, Echo.DUSK, 100);
            WhiteFx.night(p);
        }
    }

    private static final class Petals extends Skill {
        Petals() { super(CastMode.INSTANT, 0, 120, 36); }
        @Override public boolean sharesCharacterChainWindow(Spell other) { return other == STORM.get(); }
        @Override public TargetRule targetRule() { return TargetRule.NONE; }

        @Override public void onResolve(SpellCastContext ctx) {
            ServerPlayer p = (ServerPlayer) ctx.caster();
            Arsenal.of(p).petals(p);
            SpellCaster.refreshManualWindow(p, RECALL);
        }
    }

    private static final class Dragonpiercer extends Skill {
        Dragonpiercer() { super(CastMode.CHARGE_HOLD, 100, 150, 45, SpellInterruptRules.NONE.withSlow(.90)); }
        @Override public boolean allowsManualStop(SpellCastContext ctx) { return false; }
        @Override public boolean timedCharge() { return true; }
        @Override public boolean prepayCharge() { return true; }
        @Override public TargetRule targetRule() {
            return TargetRule.NONE.withIndicators(SpellIndicator.line(64, 2.6f, 0x477FC6CE));
        }

        @Override public void onChantStart(SpellCastContext ctx) {
            ServerPlayer p = (ServerPlayer) ctx.caster();
            WhitePassives.arrowSpeed(p);
            Echo.grant(p, Echo.PIERCE, 200);
            Echo.grant(p, Echo.SHADOW, 200);
            WhiteFx.draw(p, 0);
        }

        @Override public void onChantTick(SpellCastContext ctx) {
            WhiteFx.draw((ServerPlayer) ctx.caster(), (int) ctx.progress());
        }

        @Override public void onResolve(SpellCastContext ctx) {
            ServerPlayer p = (ServerPlayer) ctx.caster();
            Arsenal.of(p).arrow(p, ctx.aimDirection(), Math.min(50, (int)ctx.progress()));
        }
    }

    private static final class Swords extends Skill {
        private static final TargetRule LOCK = TargetRule.of(TargetingSpec.entity(24).filtered(IceCombat::damageTarget).unlocked(),
                SpellIndicator.tether(0x9698BCC9));
        Swords() { super(CastMode.CHANT_RELEASE, 24, 200, 240); }
        @Override public boolean allowsManualStop(SpellCastContext ctx) { return false; }
        @Override public boolean spendRemainingMana() { return true; }
        @Override public TargetRule targetRule() { return LOCK; }

        @Override public boolean canContinue(SpellCastContext ctx) {
            return super.canContinue(ctx) && ctx.targetEntity() instanceof LivingEntity target && target.isAlive();
        }

        // Keep the same target through brief occlusion. Check the original 24-block lock before payment.
        private static void validateAtRelease(SpellEvent.Resolve event) {
            var ctx = event.context();
            if (ctx.spell() == SWORDS.get() &&
                    TargetSelector.validate(ctx.caster(), LOCK.targeting(), ctx.target(), false).isPresent())
                event.setCanceled(true);
        }

        @Override public void onResolve(SpellCastContext ctx) {
            ServerPlayer p = (ServerPlayer) ctx.caster();
            int levels = (int)Math.floor((ctx.extraManaSpent() + 1e-9) / 10);
            if (levels > 0) Echo.seal(p, levels);
            Arsenal.of(p).swords(p, (LivingEntity) ctx.targetEntity());
        }
    }
}
