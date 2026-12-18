package com.xxttcrystal.cube_tale_dimensional_rescue.ice;

import com.xxttcrystal.cube_tale_dimensional_rescue.item.RescueItems;
import com.xxttcrystal.cube_tale_magic_lib.api.spell.*;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

final class FrostCoffin extends IceSkills.Skill implements SpellIndicator.Layout {
    FrostCoffin() { super(SpellProperties.builder(CastMode.CHANT_RELEASE).manaCost(200).cooldown(4800).chantTicks(50)); }
    @Override public TargetRule targetRule() { return TargetRule.SELF; }

    private static boolean candidate(ServerPlayer caster, ServerPlayer other) {
        if (other == null || caster == other || !IceEntities.waiting(other)) return false;
        var statue = IceEntities.state(other).sealed;
        return statue == null || statue.isRemoved();
    }

    static boolean available(ServerPlayer caster) {
        return caster.server.getPlayerList().getPlayers().stream().anyMatch(p -> candidate(caster, p));
    }

    @Nullable private static ServerPlayer target(SpellCastContext ctx) {
        return ctx.level().getServer().getPlayerList().getPlayer(ctx.data().getUUID("soul"));
    }

    private static Vec3 desired(LivingEntity caster) {
        return caster.position().add(IceCombat.facing(caster).scale(2));
    }

    @Nullable private static Vec3 placement(LivingEntity caster, @Nullable SpellCastContext ctx) {
        var desired = desired(caster);
        if (ctx != null && ctx.data().contains("x"))
            desired = new Vec3(ctx.data().getDouble("x"), ctx.data().getDouble("y"), ctx.data().getDouble("z"));
        var point = SpellMovement.groundBelow(caster, desired.add(0, 1, 0), 3);
        if (point == null || point.distanceToSqr(caster.position()) > 16) return null;
        var box = IceEntities.STATUE.get().getDimensions().makeBoundingBox(point);
        return caster.level().noCollision(null, box) && !caster.level().containsAnyLiquid(box)
                && caster.level().getWorldBorder().isWithinBounds(box) ? point : null;
    }

    @Override public List<SpellIndicator.Placed> previewAreas(LivingEntity caster, SpellTarget target, int form) {
        if (caster.isShiftKeyDown()) {
            // An inventory item is created here. Its seven-block counter happens later, on lethal damage.
            return List.of(new SpellIndicator.Placed(SpellIndicator.ring(SpellIndicator.Anchor.CASTER,
                    .83f, 0xADF8CD73), caster.position()));
        }
        if (!IceEntities.readiness(caster).canSeal()) return List.of();
        var at = placement(caster, null);
        if (at == null) return List.of(IceSkills.blocked(desired(caster)));
        var size = IceEntities.STATUE.get().getDimensions();
        return List.of(new SpellIndicator.Placed(SpellIndicator.volume(SpellIndicator.Anchor.TARGET,
                SpellVolume.box(size.width(), size.width(), size.height()), 0x3966DDFF), at));
    }

    @Override CastResult prepare(ServerPlayer caster, SpellCastContext ctx) {
        if (sneaking(ctx)) return CastResult.success();
        var candidates = caster.server.getPlayerList().getPlayers().stream()
                .filter(p -> candidate(caster, p)).toList();
        if (candidates.isEmpty()) return reject(caster, "no_soul");
        var at = placement(caster, ctx);
        if (at == null) return reject(caster, "blocked");
        // Draw once. The chant stays bound to this UUID even if the pool changes.
        var soul = candidates.get(caster.getRandom().nextInt(candidates.size()));
        ctx.data().putUUID("soul", soul.getUUID());
        ctx.data().putDouble("x", at.x);
        ctx.data().putDouble("y", at.y);
        ctx.data().putDouble("z", at.z);
        caster.displayClientMessage(net.minecraft.network.chat.Component.translatable(
                "ice.cube_tale_dimensional_rescue.sealing", soul.getDisplayName()), true);
        return CastResult.success();
    }

    @Override public boolean canContinue(SpellCastContext ctx) {
        if (!super.canContinue(ctx)) return false;
        var player = (ServerPlayer) ctx.caster();
        return sneaking(ctx) || (candidate(player, target(ctx)) && placement(player, ctx) != null);
    }

    @Override public void onChantStart(SpellCastContext ctx) {
        ServerPlayer caster = (ServerPlayer) ctx.caster();
        boolean item = sneaking(ctx);
        IceFx.send(caster, item ? IceFx.Kind.CARVE : IceFx.Kind.SEAL, caster.position(),
                item ? caster.position() : placement(caster, ctx), item ? null : target(ctx), (float) ctx.chantLength());
    }

    @Override public void onResolve(SpellCastContext ctx) {
        var p = (ServerPlayer) ctx.caster();
        if (sneaking(ctx)) {
            var item = RescueItems.FROST_TOTEM.toStack();
            if (!p.addItem(item)) p.drop(item, false);
            IceFx.at(p, IceFx.Kind.TOTEM);
            return;
        }
        var member = target(ctx);
        var at = placement(p, ctx);
        if (at == null || !candidate(p, member)) return;
        var statue = new IceStatue(IceEntities.STATUE.get(), ctx.level());
        statue.seal(p, member, at);
        if (ctx.level().addFreshEntity(statue)) {
            IceEntities.state(p).statues.add(statue);
            IceEntities.state(member).sealed = statue;
        }
    }
}
