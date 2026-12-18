package com.xxttcrystal.cube_tale_dimensional_rescue.ice;

import com.xxttcrystal.cube_tale_magic_lib.api.spell.*;
import com.xxttcrystal.cube_tale_magic_lib.effect.ColdEffects;
import com.xxttcrystal.cube_tale_magic_lib.registry.ModDamageTypes;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;

final class RendingFrost extends IceSkills.Skill {
    static final float RADIUS = 7.5f;
    private static final TargetRule RULE = TargetRule.of(TargetingSpec.SELF, SpellIndicator.cone(RADIUS, 180, 0x3C64DEFF));

    RendingFrost() { super(SpellProperties.builder(CastMode.INSTANT).manaCost(45).cooldown(260).charges(2, 20)); }
    @Override public TargetRule targetRule() { return RULE; }

    @Override public void onResolve(SpellCastContext ctx) {
        var p = (ServerPlayer) ctx.caster();
        var facing = IceCombat.facing(p);
        var damage = IceCombat.attack(p) * IceCombat.factor(p);
        IceFx.send(p, IceFx.Kind.SLASH, p.position(), facing, null, RADIUS);
        for (var enemy : ctx.level().getEntitiesOfClass(LivingEntity.class, p.getBoundingBox().inflate(RADIUS),
                e -> IceCombat.damageTarget(p, e) && IceCombat.inArc(p, e, facing, RADIUS, false))) {
            boolean cold = enemy.hasEffect(ColdEffects.CHILL);
            IceCombat.hit(p, enemy, ModDamageTypes.PHYSICAL, damage * 1.8, false);
            IceCombat.hit(p, enemy, ModDamageTypes.WATER, damage * 2, false);
            if (!(enemy instanceof IceStatue)) IceCombat.chill(p, enemy, 140, 60, cold);
        }
    }
}
