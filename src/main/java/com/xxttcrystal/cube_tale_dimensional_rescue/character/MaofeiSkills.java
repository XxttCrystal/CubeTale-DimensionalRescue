package com.xxttcrystal.cube_tale_dimensional_rescue.character;

import com.xxttcrystal.cube_tale_dimensional_rescue.DimensionalRescue;
import com.xxttcrystal.cube_tale_dimensional_rescue.ice.IceCombat;
import com.xxttcrystal.cube_tale_magic_lib.api.combat.OffensiveSnapshot;
import com.xxttcrystal.cube_tale_magic_lib.api.damage.BeforeAbsorptionEvent;
import com.xxttcrystal.cube_tale_magic_lib.api.damage.DamageClassification;
import com.xxttcrystal.cube_tale_magic_lib.api.effect.PlayerRescue;
import com.xxttcrystal.cube_tale_magic_lib.api.form.PlayerForms;
import com.xxttcrystal.cube_tale_magic_lib.api.spell.*;
import com.xxttcrystal.cube_tale_magic_lib.api.vitality.Vitality;
import com.xxttcrystal.cube_tale_magic_lib.effect.BleedingEffect;
import com.xxttcrystal.cube_tale_magic_lib.mana.Mana;
import com.xxttcrystal.cube_tale_magic_lib.registry.ElementTypes;
import com.xxttcrystal.cube_tale_magic_lib.registry.Spells;
import com.xxttcrystal.cube_tale_magic_lib.spell.SpellPipeline;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

import static com.xxttcrystal.cube_tale_dimensional_rescue.DimensionalRescue.id;

public final class MaofeiSkills {
    private MaofeiSkills() {}
    private static final int REACH = 16;
    private static final double VIGIL_HALF = 3.5;
    static final double ASH_HALF = 7.5, STRIKE_HALF = 4;
    private static final int GOLD = 0xD9FFCC56, FIRE = 0xE9FF6626, SECONDARY = 0x85FFD877;
    private static final SpellIndicator.Anchor TARGET = SpellIndicator.Anchor.TARGET;
    private static final SpellIndicator.Anchor CASTER = SpellIndicator.Anchor.CASTER;

    private static SpellIndicator.Placed square(Vec3 feet, double half, int color) {
        return new SpellIndicator.Placed(SpellIndicator.volume(TARGET, SpellVolume.box(half * 2, half * 2, .055), color), feet);
    }

    private static SpellIndicator.Placed reach(LivingEntity caster) {
        return new SpellIndicator.Placed(SpellIndicator.ring(CASTER, REACH, GOLD), caster.position());
    }
    private static final DeferredRegister<Spell> SKILLS = DeferredRegister.create(Spells.REGISTRY_KEY, DimensionalRescue.MOD_ID);
    private static final DeferredRegister<SpellChain> CHAINS = DeferredRegister.create(Spells.CHAIN_REGISTRY_KEY, DimensionalRescue.MOD_ID);
    public static final DeferredHolder<Spell, Spell> VIGIL = SKILLS.register("candle_vigil", Vigil::new);
    public static final DeferredHolder<Spell, Spell> SHARE = SKILLS.register("share_candle", Share::new);
    public static final DeferredHolder<Spell, Spell> FLAME = SKILLS.register("flying_flame", Flame::new);
    public static final DeferredHolder<Spell, Spell> RAIN = SKILLS.register("fire_rain", Rain::new);
    public static final DeferredHolder<Spell, Spell> ASH = SKILLS.register("return_to_ash", Ash::new);
    public static final DeferredHolder<Spell, Spell> RELAY = SKILLS.register("pass_lantern", Relay::new);
    public static final DeferredHolder<Spell, Spell> SLASH = SKILLS.register("flame_slash", Slash::new);
    public static final List<DeferredHolder<Spell, Spell>> ORDER = List.of(VIGIL, SHARE, RELAY, FLAME, RAIN, SLASH, ASH);
    public static final DeferredHolder<SpellChain, SpellChain> STORM = CHAINS.register("fire_rain",
            () -> SpellChain.builder().head(RAIN).thenManual(RAIN, 20, 640).loopTo(1).maxSegments(11).exclusive().build());
    private static final ResourceLocation SPEED = id("candle_vigil");

    static void register(IEventBus bus) {
        SKILLS.register(bus);
        CHAINS.register(bus);
        MaofeiAsh.register();
        MaofeiStorm.register();
        MaofeiRelay.register();
        MaofeiFire.register(bus);
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, MaofeiSkills::protect);
    }

    public static boolean allowed(Player player, Spell spell) {
        return Maofei.owner(player) && PlayerForms.currentId(player).filter(form -> belongs(form, spell)
                || spell == ASH.get() && (form.equals(Maofei.WICK) || form.equals(Maofei.EMBERS))).isPresent();
    }

    private static boolean belongs(ResourceLocation form, Spell spell) {
        return form.equals(Maofei.WICK) && (spell == VIGIL.get() || spell == SHARE.get() || spell == RELAY.get())
                || form.equals(Maofei.EMBERS) && (spell == FLAME.get() || spell == RAIN.get() || spell == SLASH.get());
    }

    static boolean switchLocked(ServerPlayer p) {
        return MaofeiStorm.active(p) || SpellCaster.activeCast(p).filter(ctx -> ctx.spell() == SLASH.get()).isPresent();
    }

    static void stop(ServerPlayer p, ResourceLocation form) {
        SpellCaster.activeCast(p).filter(ctx -> belongs(form, ctx.spell())).ifPresent(ctx -> SpellCaster.cancel(p, ctx.castId()));
        if (form.equals(Maofei.EMBERS)) SpellPipeline.cancelCharacterChain(p, STORM, CastEndReason.INTERRUPTED_CONDITION);
    }

    static void refresh(ServerPlayer p) {
        SpellCaster.refresh(p, ORDER.stream().map(DeferredHolder::get).toList());
    }

    static void leave(ServerPlayer p) {
        MaofeiRelay.clear(p);
        MaofeiAsh.end(p);
        MaofeiFire.clear(p);
        p.getAttribute(Attributes.MOVEMENT_SPEED).removeModifier(SPEED);
    }

    private abstract static class Skill extends Spell implements SpellIndicator.Layout {
        Skill(CastMode mode, int cost, int seconds, int ticks) {
            this(SpellProperties.builder(mode).manaCost(cost).cooldown(seconds * 20).chantTicks(ticks));
        }
        Skill(SpellProperties.Builder builder) {
            super(builder.primaryElement(ElementTypes.FIRE.getKey()).level(1, 1).noBook().resolveInterval(20).build());
        }
        @Override public boolean characterSkill() { return true; }
        @Override public TargetRule targetRule() { return TargetRule.NONE; }
        @Override public boolean canContinue(SpellCastContext ctx) {
            return ctx.caster() instanceof ServerPlayer p && allowed(p, this)
                    && p.isAlive() && !p.isSpectator() && !PlayerRescue.downed(p);
        }
        @Override public CastResult checkPreCast(SpellCastContext ctx) {
            return canContinue(ctx) ? CastResult.success() : CastResult.fail(CastFailure.SPELL_REJECTED);
        }
    }

    private static void protect(BeforeAbsorptionEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer ally) || event.amount() <= 0
                || DamageClassification.usesTrueDamageRules(event.source())
                || DamageClassification.usesForcedDamageRules(event.source())) return;
        for (var p : ally.serverLevel().players()) {
            if (!Maofei.inside(p, ally, VIGIL_HALF) || !Maofei.owner(p) || !IceCombat.ally(p, ally)) continue;
            var ctx = SpellCaster.activeCast(p).orElse(null);
            if (ctx == null || ctx.spell() != VIGIL.get() || ctx.resolveCount() == 0 || ctx.ended()
                    || !ctx.spell().canContinue(ctx)) continue;
            float before = event.amount();
            event.reduce(before * .5f);
            ctx.data().putDouble("blocked", ctx.data().getDouble("blocked") + (before - event.amount()));
            return;
        }
    }

    private static final class Vigil extends Skill {
        Vigil() { super(CastMode.CONTINUOUS, 35, 20, 0); }
        @Override public List<SpellIndicator.Placed> previewAreas(LivingEntity p, SpellTarget target, int form) {
            return List.of(square(p.position(), VIGIL_HALF, GOLD));
        }
        @Override public boolean fixedChannelTicks() { return true; }
        @Override public boolean resolveAtChannelStart() { return true; }
        @Override public void onResolve(SpellCastContext ctx) {
            var p = (ServerPlayer)ctx.caster();
            var speed = p.getAttribute(Attributes.MOVEMENT_SPEED);
            if (!speed.hasModifier(SPEED)) speed.addTransientModifier(new AttributeModifier(SPEED, 1,
                    AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
            for (var ally : p.serverLevel().players()) {
                if (!Maofei.inside(p, ally, VIGIL_HALF) || !IceCombat.ally(p, ally)) continue;
                Vitality.healFrom(p, ally, 3);
                Maofei.inspire(p, ally, 200);
                if (Mana.get(ally) < Mana.max(ally)) Mana.set(ally, Mana.get(ally) + 10);
                ctx.level().sendParticles(ParticleTypes.HAPPY_VILLAGER, ally.getX(), ally.getY(0.7), ally.getZ(), 5, .3, .4, .3, 0);
            }
            MaofeiFire.circle(p, p.position(), 2.5, false);
        }
        @Override public void onComplete(SpellCastContext ctx, CastEndReason reason) {
            var p = (ServerPlayer)ctx.caster();
            p.getAttribute(Attributes.MOVEMENT_SPEED).removeModifier(SPEED);
            int ticks = (int)(20 * Math.ceil(ctx.data().getDouble("blocked")));
            if (ticks > 0 && p.isAlive()) BleedingEffect.apply(p, p, OffensiveSnapshot.capture(p), ticks);
        }
    }

    static void candle(ServerPlayer p, ServerPlayer target, int layers) {
        target.addEffect(new MobEffectInstance(Maofei.CANDLE, 400, layers - 1, false, false, true), p);
        p.serverLevel().sendParticles(ParticleTypes.SMALL_FLAME, target.getX(), target.getY(.35), target.getZ(), 8, .25, .25, .25, .01);
    }

    private static final class Share extends Skill {
        Share() { super(CastMode.CHANT_RELEASE, 135, 35, 30); }
        private static final TargetingSpec ALLY = TargetingSpec.entity(REACH).filtered((p, q) ->
                q instanceof Player ally && IceCombat.ally(p, ally) && !PlayerRescue.downed(ally));
        private static final TargetRule RULE = TargetRule.of(ALLY).withSelector(ctx -> TargetSelector.acquire(ctx.caster(), ALLY));
        @Override public List<SpellIndicator.Placed> previewAreas(LivingEntity p, SpellTarget target, int form) {
            if (!(target instanceof SpellTarget.EntityTarget)) return List.of(reach(p));
            return List.of(reach(p), new SpellIndicator.Placed(SpellIndicator.tether(GOLD), p.position()));
        }
        @Override public TargetRule targetRule() { return RULE; }
        @Override public void onResolve(SpellCastContext ctx) {
            var p = (ServerPlayer)ctx.caster();
            if (!(ctx.targetEntity() instanceof ServerPlayer ally) || !IceCombat.ally(p, ally) || PlayerRescue.downed(ally)) return;
            float half = p.getHealth() * .5f;
            p.setHealth(Math.max(Float.MIN_VALUE, p.getHealth() - Math.min(20, half)));
            int layers = Math.max(1, (int)half);
            candle(p, p, layers);
            candle(p, ally, layers);
        }
    }

    private static final class Flame extends Skill {
        Flame() { super(SpellProperties.builder(CastMode.INSTANT).manaCost(60).cooldown(340).charges(2, 40)); }
        @Override public List<SpellIndicator.Placed> previewAreas(LivingEntity p, SpellTarget target, int form) {
            Vec3 end = MaofeiFire.flameEnd(p);
            float distance = (float)end.distanceTo(p.getEyePosition());
            double size = MaofeiFire.FLAME_SIZE;
            return List.of(new SpellIndicator.Placed(SpellIndicator.line(distance, .24f, FIRE), p.position()),
                    new SpellIndicator.Placed(SpellIndicator.volume(TARGET, SpellVolume.box(size, size, size), GOLD),
                            end.add(0, -size / 2, 0)));
        }
        @Override public void onResolve(SpellCastContext ctx) { MaofeiFire.launch((ServerPlayer)ctx.caster()); }
    }

    private static final class Rain extends Skill {
        Rain() { super(CastMode.INSTANT, 260, 50, 0); }
        private static final TargetRule RULE = TargetRule.of(TargetingSpec.position(REACH))
                .withSelector(TargetSelector.aimSelector(REACH));
        @Override public SpellTarget previewTarget(LivingEntity p, int level, int segment) {
            return new SpellTarget.PositionTarget(TargetSelector.aimPoint(p, REACH, TargetingSpec.LIVING_OTHERS));
        }
        @Override public List<SpellIndicator.Placed> previewAreas(LivingEntity p, SpellTarget target, int form) {
            var areas = new ArrayList<SpellIndicator.Placed>();
            areas.add(reach(p));
            target.position(p.level()).ifPresent(center -> {
                var ground = MaofeiFire.terrain(p, center.add(0, MaofeiFire.MAIN_HEIGHT, 0));
                areas.add(square(ground.getType() == HitResult.Type.BLOCK ? ground.getLocation() : center,
                        MaofeiFire.MAIN_RADIUS, FIRE));
                for (var enemy : MaofeiFire.enemies(p, center, MaofeiFire.MAIN_RADIUS)) {
                    var surface = MaofeiFire.terrain(p, enemy.position().add(0, MaofeiFire.FOLLOW_HEIGHT, 0));
                    if (surface.getType() == HitResult.Type.BLOCK)
                        areas.add(square(surface.getLocation().add(0, .025, 0), MaofeiFire.FOLLOW_RADIUS, SECONDARY));
                }
            });
            return areas;
        }
        @Override public TargetRule targetRule() { return RULE; }
        @Override public CastResult checkPreCast(SpellCastContext ctx) {
            if (ctx.chain() == null || ctx.chain().segment() > 0 && !MaofeiStorm.active(ctx.caster()))
                return CastResult.fail(CastFailure.SPELL_REJECTED);
            return super.checkPreCast(ctx);
        }
        @Override public boolean reacquireOnManualRecast() { return true; }
        @Override public void onResolve(SpellCastContext ctx) { MaofeiStorm.resolve(ctx); }
    }

    private static final class Relay extends Skill {
        Relay() { super(CastMode.INSTANT, 80, 25, 0); }
        @Override public CastResult checkPreCast(SpellCastContext ctx) {
            return MaofeiRelay.targets(ctx.caster()).isEmpty() ? CastResult.fail(CastFailure.SPELL_REJECTED)
                    : super.checkPreCast(ctx);
        }
        @Override public List<SpellIndicator.Placed> previewAreas(LivingEntity p, SpellTarget target, int form) {
            return MaofeiRelay.targets(p).stream().map(ally ->
                    new SpellIndicator.Placed(SpellIndicator.ring(TARGET, .65f, GOLD), ally.position())).toList();
        }
        @Override public void onResolve(SpellCastContext ctx) { MaofeiRelay.start((ServerPlayer)ctx.caster()); }
    }

    private static final class Slash extends Skill {
        Slash() { super(SpellProperties.builder(CastMode.CHANT_RELEASE).manaCost(30).cooldown(40)
                .chantTicks(6).interrupt(SpellInterruptRules.NONE)); }
        @Override public boolean allowsManualStop(SpellCastContext ctx) { return false; }
        @Override public boolean continuesThroughStun() { return true; }
        @Override public List<SpellIndicator.Placed> previewAreas(LivingEntity p, SpellTarget target, int form) {
            var at = MaofeiSlash.destination(p);
            return List.of(new SpellIndicator.Placed(SpellIndicator.line((float)p.position().distanceTo(at), .25f, GOLD), p.position()),
                    new SpellIndicator.Placed(SpellIndicator.cone(MaofeiSlash.RADIUS, MaofeiSlash.ANGLE, FIRE), at));
        }
        @Override public void onResolve(SpellCastContext ctx) { MaofeiSlash.cast((ServerPlayer)ctx.caster()); }
    }

    private static final class Ash extends Skill {
        Ash() { super(CastMode.CHANT_RELEASE, 400, 300, 40); }
        @Override public List<SpellIndicator.Placed> previewAreas(LivingEntity p, SpellTarget target, int form) {
            return List.of(square(p.position(), ASH_HALF, GOLD), square(p.position(), STRIKE_HALF, FIRE));
        }
        @Override public CastResult checkPreCast(SpellCastContext ctx) {
            return ctx.caster() instanceof ServerPlayer p && MaofeiAsh.available(p)
                    ? super.checkPreCast(ctx) : CastResult.fail(CastFailure.SPELL_REJECTED);
        }
        @Override public void onResolve(SpellCastContext ctx) { MaofeiAsh.start((ServerPlayer)ctx.caster(), true); }
    }
}
