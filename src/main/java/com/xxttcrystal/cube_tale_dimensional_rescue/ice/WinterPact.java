package com.xxttcrystal.cube_tale_dimensional_rescue.ice;

import com.xxttcrystal.cube_tale_magic_lib.api.effect.ForcedEffects;
import com.xxttcrystal.cube_tale_magic_lib.api.effect.PlayerRescue;
import com.xxttcrystal.cube_tale_magic_lib.api.spell.*;
import com.xxttcrystal.cube_tale_magic_lib.effect.ColdEffects;
import java.util.List;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;

final class WinterPact extends IceSkills.Skill implements SpellIndicator.Layout {
    private static final int RANGE = 64;
    private static final TargetRule RULE = TargetRule.of(TargetingSpec.entity(RANGE).filtered((p, entity) ->
            IceCombat.ally(p, entity) && !PlayerRescue.downed((Player) entity)),
            SpellIndicator.tether(0xCE83DAFF), SpellIndicator.ring(SpellIndicator.Anchor.TARGET, 1.1f, 0x80F9D585));

    WinterPact() { super(SpellProperties.builder(CastMode.CHANT_RELEASE).manaCost(325).cooldown(1800).chantTicks(20)); }
    @Override public TargetRule targetRule() { return RULE; }

    @Override public List<SpellIndicator.Placed> previewAreas(LivingEntity p, SpellTarget target, int form) {
        return List.of(new SpellIndicator.Placed(
                SpellIndicator.ring(SpellIndicator.Anchor.CASTER, RANGE, 0x9766D8FF), p.position()));
    }

    @Override CastResult prepare(ServerPlayer caster, SpellCastContext ctx) {
        if (!(ctx.targetEntity() instanceof ServerPlayer ally)) return CastResult.fail(CastFailure.NO_TARGET);
        return IcePacts.free(caster) && IcePacts.free(ally) ? CastResult.success() : reject(caster, "already_bound");
    }

    @Override public boolean canContinue(SpellCastContext ctx) {
        return super.canContinue(ctx) && ctx.targetEntity() instanceof ServerPlayer ally
                && IcePacts.free((ServerPlayer) ctx.caster()) && IcePacts.free(ally);
    }

    @Override public void onChantStart(SpellCastContext ctx) {
        var p = ctx.caster();
        var target = ctx.targetEntity();
        IceFx.send(p, IceFx.Kind.OATH, p.position(), target.position(), target, (float) ctx.chantLength());
    }

    @Override public void onResolve(SpellCastContext ctx) {
        var caster = (ServerPlayer) ctx.caster();
        var ally = (ServerPlayer) ctx.targetEntity();
        IcePacts.start(caster, ally);
        // Traverse only the loaded level, once, without a world-sized spatial query or forced chunk loads.
        for (var entity : ctx.level().getAllEntities()) {
            if (!(entity instanceof LivingEntity e) || !IceCombat.enemy(caster, e)) continue;
            ForcedEffects.apply(e, new MobEffectInstance(ColdEffects.FROZEN, 100), caster);
            e.addEffect(new MobEffectInstance(ColdEffects.CHILL, 600), caster);
        }
        IceFx.send(caster, IceFx.Kind.PACT, caster.position(), ally.position(), ally, 1);
    }
}
