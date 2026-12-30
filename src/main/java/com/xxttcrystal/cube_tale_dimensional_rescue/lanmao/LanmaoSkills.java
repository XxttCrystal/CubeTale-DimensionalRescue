package com.xxttcrystal.cube_tale_dimensional_rescue.lanmao;

import com.xxttcrystal.cube_tale_dimensional_rescue.DimensionalRescue;
import com.xxttcrystal.cube_tale_dimensional_rescue.ice.IceCombat;
import com.xxttcrystal.cube_tale_magic_lib.api.spell.*;
import com.xxttcrystal.cube_tale_magic_lib.registry.ElementTypes;
import com.xxttcrystal.cube_tale_magic_lib.registry.Spells;
import java.util.List;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

import static com.xxttcrystal.cube_tale_dimensional_rescue.lanmao.Lanmao.*;
import static com.xxttcrystal.cube_tale_dimensional_rescue.lanmao.MusicNote.Pattern.*;

public final class LanmaoSkills {
    private LanmaoSkills() {}
    private static final DeferredRegister<Spell> SKILLS = DeferredRegister.create(Spells.REGISTRY_KEY, DimensionalRescue.MOD_ID);
    private static final DeferredRegister<SpellChain> CHAINS = DeferredRegister.create(Spells.CHAIN_REGISTRY_KEY, DimensionalRescue.MOD_ID);
    public static final DeferredHolder<Spell, Spell> CREATE = SKILLS.register("lanmao_creation", Creation::new);
    public static final DeferredHolder<Spell, Spell> GATHER = SKILLS.register("lanmao_gathering", Gathering::new);
    public static final DeferredHolder<Spell, Spell> ASCENT = SKILLS.register("lanmao_ascent", Ascent::new);
    public static final DeferredHolder<Spell, Spell> POLYPHONY = SKILLS.register("lanmao_polyphony", Polyphony::new);
    public static final DeferredHolder<Spell, Spell> FINISH = SKILLS.register("lanmao_finale", Finale::new);
    public static final List<DeferredHolder<Spell, Spell>> ORDER = List.of(CREATE, GATHER, ASCENT, POLYPHONY, FINISH);
    public static final DeferredHolder<SpellChain, SpellChain> CURTAIN = CHAINS.register("lanmao_finale",
            () -> SpellChain.builder().head(FINISH).thenManual(FINISH, 1200).maxSegments(2).build());

    static void register(IEventBus bus) { SKILLS.register(bus); CHAINS.register(bus); }

    public static boolean affordable(Player p, Spell spell, boolean next) {
        if (spell == GATHER.get()) return melody(p) > 0;
        if (spell == ASCENT.get()) return melody(p) >= 30;
        if (spell != FINISH.get()) return true;
        return next ? left(p, FINALE) > 0 : finaleTicks(p) == 0 && melody(p) >= 800 && uses(p) < 2;
    }

    public static Component cost(Player p, Spell spell) {
        String key = spell == CREATE.get() ? (melody(p) < 350 ? "gain" : "fan")
                : spell == GATHER.get() ? "gather" : spell == ASCENT.get() ? "ascent"
                : spell == POLYPHONY.get() ? "free" : left(p, FINALE) > 0 ? "burst" : "finale";
        return Component.translatable("melody.cube_tale_dimensional_rescue." + key);
    }

    private abstract static class Act extends Spell implements SpellIndicator.Layout {
        Act(SpellProperties.Builder builder) {
            super(builder.level(1, 1).primaryElement(ElementTypes.LIGHT.getKey()).noBook().build());
        }
        Act(int seconds) { this(SpellProperties.builder(CastMode.INSTANT).cooldown(seconds * 20)); }
        @Override public boolean characterSkill() { return true; }
        @Override public TargetRule targetRule() { return TargetRule.NONE; }
        @Override public CastResult checkPreCast(SpellCastContext ctx) {
            if (!(ctx.caster() instanceof ServerPlayer p) || !active(p))
                return CastResult.fail(CastFailure.INVALID_CASTER);
            boolean next = ctx.chain() != null && ctx.chain().segment() > 0;
            if (affordable(p, this, next)) return CastResult.success();
            String key = this == FINISH.get() && uses(p) >= 2 ? "limit" : "low";
            return CastResult.fail(CastFailure.SPELL_REJECTED,
                    Component.translatable("melody.cube_tale_dimensional_rescue." + key));
        }
        @Override public List<SpellIndicator.Placed> previewAreas(LivingEntity entity, SpellTarget target, int form) {
            if (!(entity instanceof Player p) || !affordable(p, this, left(p, FINALE) > 0)) return List.of();
            int color = finaleTicks(p) > 0 ? 0xE8FF4965 : dark(p) ? 0xE88B7EFF : 0xE866D9FF;
            var at = p.position();
            if (this == ASCENT.get()) return List.of(
                    new SpellIndicator.Placed(SpellIndicator.ring(SpellIndicator.Anchor.CASTER, 10, color), at),
                    new SpellIndicator.Placed(SpellIndicator.ring(SpellIndicator.Anchor.CASTER, 16, 0x8FFFF0AD), at));
            var area = this == CREATE.get() ? SpellIndicator.cone(FAN.range, FAN_ANGLE, color)
                    : this == GATHER.get() ? SpellIndicator.line(GIANT.range, (float)GIANT.radius * 2, color)
                    : this == POLYPHONY.get() ? SpellIndicator.ring(SpellIndicator.Anchor.TARGET, .58f, color)
                    : SpellIndicator.ring(SpellIndicator.Anchor.CASTER, 16, color);
            return List.of(new SpellIndicator.Placed(area, this == POLYPHONY.get() ? Performance.behind(p).with(
                    net.minecraft.core.Direction.Axis.Y, p.getY()) : at));
        }
    }

    static final int FAN_ANGLE = 56;
    private static final class Creation extends Act {
        Creation() { super(SpellProperties.builder(CastMode.INSTANT).cooldown(160).charges(3, 40)); }
        @Override public void onResolve(SpellCastContext ctx) {
            ServerPlayer p = (ServerPlayer)ctx.caster();
            boolean low = melody(p) < 350;
            adjust(p, low ? 100 : -150);
            int count = low ? 8 : 12;
            Vec3 side = Vec3.directionFromRotation(0, ctx.aimYaw() + 90);
            Vec3 forward = ctx.aimDirection().normalize();
            for (int i = 0; i < count; i++) {
                double angle = Math.toRadians((i / (count - 1d) - .5) * FAN_ANGLE);
                Vec3 ray = forward.scale(Math.cos(angle)).add(side.scale(Math.sin(angle)));
                p.getData(LIVE).play(p, FAN, ray, null, low ? 6 : 9, low ? 2 : 3);
            }
            ScoreSound.play(p, "fan", .62f, low ? .9f : 1);
            ScoreCue.cast(p, ScoreCue.Kind.FAN);
        }
    }

    private static final class Gathering extends Act {
        Gathering() { super(12); }
        @Override public void onResolve(SpellCastContext ctx) {
            ServerPlayer p = (ServerPlayer)ctx.caster();
            int spent = Math.min(300, melody(p));
            adjust(p, -spent);
            p.getData(LIVE).play(p, GIANT, ctx.aimDirection(), null, spent / 5d, 6);
            ScoreSound.play(p, "chord", .68f, .79f);
            ScoreCue.cast(p, ScoreCue.Kind.GATHER);
        }
    }

    private static final class Ascent extends Act {
        Ascent() { super(SpellProperties.builder(CastMode.CONTINUOUS).cooldown(240).chantTicks(600).resolveInterval(20)); }
        @Override public boolean fixedChannelTicks() { return true; }
        @Override public boolean resolveAtChannelStart() { return true; }
        @Override public boolean canContinue(SpellCastContext ctx) {
            return ctx.caster() instanceof ServerPlayer p && active(p) && (ctx.resolveCount() >= 30
                    || ctx.progress() + 1 < ctx.resolveCount() * 20 || melody(p) >= 30);
        }
        @Override public void onResolve(SpellCastContext ctx) {
            // The instantaneous first beat pays for [0, 1). Do not charge again at the right endpoint of 30 s.
            if (ctx.resolveCount() > 30) return;
            var p = (ServerPlayer)ctx.caster();
            adjust(p, -30);
            p.getData(LIVE).track(p);
            ScoreCue.cast(p, ScoreCue.Kind.ASCENT);
            ScoreSound.beat(p, ctx.resolveCount());
        }
        @Override public void onComplete(SpellCastContext ctx, CastEndReason reason) {
            if (ctx.resolveCount() == 0 || !(ctx.caster() instanceof ServerPlayer p) || !active(p)) return;
            int seconds = Math.clamp((int)Math.ceil(ctx.progress() / 20), 1, 30);
            for (var ally : p.serverLevel().players())
                if (p.distanceToSqr(ally) <= 256 && IceCombat.ally(p, ally)) ScoreEffects.concert(p, ally, 2, seconds * 20);
            ScoreCue.cast(p, ScoreCue.Kind.CADENCE);
        }
    }

    private static final class Polyphony extends Act {
        Polyphony() { super(30); }
        @Override public void onResolve(SpellCastContext ctx) {
            var p = (ServerPlayer)ctx.caster();
            p.getData(LIVE).echo(p, burst(p) ? at(p, BURST) : now(p) + 240);
        }
    }

    private static final class Finale extends Act {
        Finale() { super(360); }
        @Override public void onResolve(SpellCastContext ctx) {
            var p = (ServerPlayer)ctx.caster();
            if (ctx.chain() != null && ctx.chain().segment() > 0) p.getData(LIVE).release(p);
            else p.getData(LIVE).start(p);
        }
    }
}
