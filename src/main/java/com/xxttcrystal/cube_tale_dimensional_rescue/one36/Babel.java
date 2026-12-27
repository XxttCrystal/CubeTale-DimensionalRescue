package com.xxttcrystal.cube_tale_dimensional_rescue.one36;

import com.xxttcrystal.cube_tale_magic_lib.api.spell.*;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.EntityMountEvent;

final class Babel extends One36.Skill {
    private static final TargetRule LOCK = TargetRule.of(TargetingSpec.entity(36).optional(), SpellIndicator.tether(0xD6F7C769));

    Babel() { super(36, 136); }
    @Override public TargetRule targetRule() { return LOCK; }
    @Override public boolean sharesCharacterChainWindow(Spell other) { return other instanceof DoorMaker; }

    private static LivingEntity selected(ServerPlayer p, SpellCastContext ctx) {
        return ctx.targetEntity() instanceof LivingEntity e ? e : p;
    }

    private static LivingEntity rider(SpellCastContext ctx) {
        return ctx.data().hasUUID("rider") && ctx.level().getEntity(ctx.data().getUUID("rider")) instanceof LivingEntity e ? e : null;
    }

    @Override CastResult check(ServerPlayer p, SpellCastContext ctx) {
        if (ctx.chain() == null) return CastResult.fail(CastFailure.SPELL_REJECTED);
        var target = selected(p, ctx);
        if (!One36.valid(target)) return CastResult.fail(CastFailure.NO_TARGET);
        if (stage(ctx) == 0) return CastResult.success();
        var rider = rider(ctx);
        if (!One36.valid(rider) || !TargetSelector.canLock(p, rider)) return reject("lost");
        if (target == rider || rider.hasIndirectPassenger(target) || One36.world(p).rides.locked(rider))
            return reject("cycle");
        return CastResult.success();
    }

    @Override public void onResolve(SpellCastContext ctx) {
        var p = (ServerPlayer)ctx.caster();
        LivingEntity target = selected(p, ctx);
        if (stage(ctx) == 0) {
            ctx.data().putUUID("rider", target.getUUID());
            p.displayClientMessage(One36.text("rider", target.getDisplayName()), true);
        } else {
            var rider = rider(ctx);
            if (rider == null || (rider.getVehicle() != target && !rider.startRiding(target, true))) {
                p.displayClientMessage(One36.text("blocked"), true);
                return;
            }
            One36.world(p).rides.bind(p, rider, target);
            target.positionRider(rider);
            p.displayClientMessage(One36.text("ride", rider.getDisplayName(), target.getDisplayName()), true);
        }
        ctx.level().sendParticles(ParticleTypes.ENCHANT, target.getX(), target.getY(1), target.getZ(), 28, .45, .45, .45, .45);
        ctx.level().playSound(null, target.blockPosition(), SoundEvents.CHAIN_PLACE, SoundSource.PLAYERS, 1, stage(ctx) == 0 ? .8F : 1.35F);
    }

    static void register() {
        NeoForge.EVENT_BUS.addListener((EntityMountEvent event) -> {
            if (!(event.getEntityMounting() instanceof LivingEntity rider) || rider.level().isClientSide
                    || !rider.isAlive() || !event.getEntityBeingMounted().isAlive() || rider.isRemoved()
                    || rider.level() != event.getEntityBeingMounted().level()) return;
            var world = One36.existing(rider.getServer());
            if (world == null || !world.rides.locked(rider)) return;
            if (event.isMounting() || rider.getVehicle() == event.getEntityBeingMounted()) event.setCanceled(true);
        });
    }

    static final class Rides {
        private record Link(UUID owner, LivingEntity rider, LivingEntity mount, long until) {
            boolean valid(long now) {
                return rider.isAlive() && mount.isAlive() && !rider.isRemoved() && !mount.isRemoved()
                        && rider.level() == mount.level() && rider.getVehicle() == mount && now < until;
            }
            void release() {
                if (rider.getVehicle() == mount) rider.stopRiding();
            }
        }
        private final Map<UUID, Link> links = new HashMap<>();

        void bind(ServerPlayer p, LivingEntity rider, LivingEntity mount) {
            links.put(rider.getUUID(), new Link(p.getUUID(), rider, mount, p.level().getGameTime() + 600));
        }
        boolean locked(LivingEntity rider) {
            var link = links.get(rider.getUUID());
            return link != null && link.rider == rider && link.valid(rider.level().getGameTime());
        }
        void remove(ServerPlayer p) {
            releaseIf(l -> l.owner.equals(p.getUUID()) || l.mount == p || l.rider == p);
        }
        void clear() { releaseIf(link -> true); }
        void tick(MinecraftServer server) {
            releaseIf(link -> !link.valid(server.overworld().getGameTime()) ||
                    !One36.active(server.getPlayerList().getPlayer(link.owner)));
        }
        private void releaseIf(java.util.function.Predicate<Link> end) {
            var it = links.values().iterator();
            while (it.hasNext()) {
                var link = it.next();
                if (!end.test(link)) continue;
                it.remove();
                link.release();
            }
        }
    }
}
