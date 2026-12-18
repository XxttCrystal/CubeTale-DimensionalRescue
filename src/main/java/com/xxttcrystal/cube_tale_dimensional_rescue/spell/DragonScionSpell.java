package com.xxttcrystal.cube_tale_dimensional_rescue.spell;

import com.xxttcrystal.cube_magic_content.network.DragonMomentumPayload;
import net.neoforged.neoforge.network.PacketDistributor;
import com.xxttcrystal.cube_magic_content.registry.ContentEffects;
import com.xxttcrystal.cube_tale_dimensional_rescue.DimensionalRescue;
import com.xxttcrystal.cube_tale_dimensional_rescue.character.BlackDragonBoss;
import com.xxttcrystal.cube_tale_magic_lib.api.animation.PlayerAnimations;
import com.xxttcrystal.cube_tale_magic_lib.api.combat.OffensiveSnapshot;
import com.xxttcrystal.cube_tale_magic_lib.api.spell.CastEndReason;
import com.xxttcrystal.cube_tale_magic_lib.api.spell.CastFailure;
import com.xxttcrystal.cube_tale_magic_lib.api.spell.CastMode;
import com.xxttcrystal.cube_tale_magic_lib.api.spell.CastResult;
import com.xxttcrystal.cube_tale_magic_lib.api.spell.Spell;
import com.xxttcrystal.cube_tale_magic_lib.api.spell.SpellArea;
import com.xxttcrystal.cube_tale_magic_lib.api.spell.SpellCastContext;
import com.xxttcrystal.cube_tale_magic_lib.api.spell.SpellDamage;
import com.xxttcrystal.cube_tale_magic_lib.api.spell.SpellInterruptRules;
import com.xxttcrystal.cube_tale_magic_lib.api.spell.SpellMovement;
import com.xxttcrystal.cube_tale_magic_lib.api.spell.SpellProperties;
import com.xxttcrystal.cube_tale_magic_lib.api.spell.TargetRule;
import com.xxttcrystal.cube_tale_magic_lib.registry.DamageBranches;
import com.xxttcrystal.cube_tale_magic_lib.registry.ElementTypes;
import com.xxttcrystal.cube_tale_magic_lib.registry.ModDamageTypes;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

final class DragonScionSpell extends Spell {
    static final int COOLDOWN = 440;
    static final int WINDOW = 80;
    static final double DASH_DISTANCE = 8;
    static final double SLASH_DAMAGE = 0.8;
    static final int AIRBORNE_TICKS = 160;
    static final int RISE_TICKS = 16;
    static final double RISE_HEIGHT = 7;
    private static final ResourceLocation[] SLASH_ANIMATIONS = {
            DimensionalRescue.id("dragon_scion_slash_1"),
            DimensionalRescue.id("dragon_scion_slash_2"),
            DimensionalRescue.id("dragon_scion_slash_3")
    };
    private static final ResourceLocation RISE_ANIMATION = DimensionalRescue.id("dragon_scion_rise");
    private static final ResourceLocation BREATH_ANIMATION = DimensionalRescue.id("dragon_scion_breath");
    private static final String ANIMATION = "ScionAnimation";

    DragonScionSpell() {
        super(SpellProperties.builder(CastMode.CONTINUOUS).manaCost(0).cooldown(COOLDOWN).chantTicks(RISE_TICKS)
                .resolveInterval(RISE_TICKS).interrupt(SpellInterruptRules.NONE)
                .primaryElement(ElementTypes.DARK.getKey()).noBook().build());
    }

    @Override public boolean sharesCharacterChainWindow(Spell other) {
        return other == com.xxttcrystal.cube_magic_content.registry.ContentSpells.DRAGON_MOMENTUM.get();
    }

    @Override public boolean allowsManualStop(SpellCastContext context) { return context.chain().segment() != 3; }

    @Override public boolean characterSkill() { return true; }

    @Override public TargetRule targetRule() { return TargetRule.NONE; }
    @Override public boolean fixedChannelTicks() { return true; }
    @Override public boolean resolveAtChannelStart() { return true; }
    @Override public boolean resolveWithoutChannel(SpellCastContext context) { return context.chain().segment() < 3; }
    @Override public boolean canContinue(SpellCastContext context) { return checkPreCast(context).succeeded(); }

    @Override public CastResult checkPreCast(SpellCastContext context) {
        var chain = context.chain();
        if (!(context.caster() instanceof ServerPlayer player) || !BlackDragonBoss.isBlackDragon(player)
                || !BlackDragonBoss.hasRoar(player) || chain == null
                || chain.chain().value() != BlackDragonSpells.DRAGON_SCION_CHAIN.get()) {
            return CastResult.fail(CastFailure.NOT_LEARNED);
        }
        return CastResult.success();
    }

    private static void slash(SpellCastContext context, double distance) {
        var player = (ServerPlayer) context.caster();
        var level = context.level();
        var direction = Vec3.directionFromRotation(0, context.aimYaw());
        var path = SpellMovement.traceStanding(player, direction, distance);
        var travel = path.end().subtract(path.start());
        int hits = 0;
        // Fourth slash and ascent are one 16-tick clip, so ascent cannot erase the slash on this resolve.
        playAnimation(context, context.chain().segment() < 3
                ? SLASH_ANIMATIONS[context.chain().segment()] : RISE_ANIMATION);
        if (travel.lengthSqr() > 1e-8) {
            var victims = SpellArea.inSweep(player, path.start(), path.end(), 0.55,
                    (caster, target) -> BlackDragonSpells.enemy(caster, target));
            var source = BlackDragonSpells.source(level, ModDamageTypes.PHYSICAL, DamageBranches.PHYSICAL.getKey(),
                    player, player, path.start(), OffensiveSnapshot.capture(player));
            float amount = BlackDragonSpells.damage(player.getAttributeValue(Attributes.ATTACK_DAMAGE), SLASH_DAMAGE);
            move(player, path.end());
            for (var victim : victims) {
                Vec3 centre = victim.getBoundingBox().getCenter();
                double fraction = Mth.clamp(centre.subtract(path.start()).dot(travel) / travel.lengthSqr(), 0, 1);
                Vec3 feet = path.start().add(travel.scale(fraction));
                Vec3 slashPoint = new Vec3(feet.x, Mth.clamp(centre.y, feet.y + 0.05, feet.y + player.getBbHeight() - 0.05), feet.z);
                if (level.clip(new ClipContext(slashPoint, centre, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player))
                        .getType() != HitResult.Type.MISS) continue;
                if (SpellDamage.hurt(victim, source, amount)) {
                    hits++;
                    level.sendParticles(ParticleTypes.CRIT, centre.x, centre.y, centre.z, 8, 0.2, 0.3, 0.2, 0.1);
                }
            }
        }
        Vec3 end = player.position();
        PacketDistributor.sendToPlayersNear(level, null, end.x, end.y, end.z, 64,
                new DragonMomentumPayload(DragonMomentumPayload.KIND_DASH_SLASH, path.start(), end,
                        player.getId(), level.random.nextInt(), hits));
        level.sendParticles(ParticleTypes.DRAGON_BREATH, end.x, end.y + 0.65, end.z, 12, 0.4, 0.3, 0.4, 0.04);
        level.playSound(null, end.x, end.y, end.z, SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.PLAYERS, 1, 0.75f);
    }

    private static void move(ServerPlayer player, Vec3 point) {
        player.stopRiding();
        if (player.isFallFlying()) player.stopFallFlying();
        player.teleportTo(point.x, point.y, point.z);
        player.setDeltaMovement(Vec3.ZERO);
        player.resetFallDistance();
    }

    @Override public void onChantTick(SpellCastContext context) {
        var player = (ServerPlayer) context.caster();
        int tick = (int) context.progress();
        Vec3 movement = riseOffset(tick).subtract(riseOffset(tick - 1));
        Vec3 end = SpellMovement.traceStanding(player, movement, movement.length()).end();
        if (end.distanceToSqr(player.position()) > 1e-8) move(player, end);
        if (tick % 4 == 0) BlackDragonSpells.repel(player);
        if (tick % 2 == 0) {
            context.level().sendParticles(ParticleTypes.DRAGON_BREATH, end.x, end.y + 0.45, end.z, 4, 0.18, 0.18, 0.18, 0.02);
        }
    }

    @Override public void onResolve(SpellCastContext context) {
        if (context.chain().segment() < 3) {
            slash(context, DASH_DISTANCE);
            return;
        }
        var player = (ServerPlayer) context.caster();
        ServerLevel level = context.level();
        if (context.resolveCount() == 1) {
            slash(context, DASH_DISTANCE / 2);
            level.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.ENDER_DRAGON_FLAP, SoundSource.PLAYERS, 1, 1);
            return;
        }
        if (!DragonScionFireball.fire(level, player, context.aimDirection())) return;
        playAnimation(context, BREATH_ANIMATION);
        player.addEffect(new MobEffectInstance(ContentEffects.AIRBORNE, AIRBORNE_TICKS));
        if (com.xxttcrystal.cube_tale_magic_lib.utility.FlightRules.hasCreativeFlight(player)) {
            BlackDragonSpells.beginScionFlight(player);
            player.getAbilities().flying = true;
            player.onUpdateAbilities();
        }
        player.resetFallDistance();
        level.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.BLAZE_SHOOT, SoundSource.PLAYERS, 1, 0.7f);
    }

    private static void playAnimation(SpellCastContext context, ResourceLocation animation) {
        context.data().putString(ANIMATION, animation.toString());
        PlayerAnimations.play(context.caster(), animation);
    }

    @Override public void onComplete(SpellCastContext context, CastEndReason reason) {
        ResourceLocation animation = ResourceLocation.tryParse(context.data().getString(ANIMATION));
        if (animation == null) return;
        // Normal instant slashes and a successful breath finish their finite follow-through.
        // Also stop the rise on explicit early release (COMPLETED) or a failed fireball spawn.
        if (reason != CastEndReason.COMPLETED || animation.equals(RISE_ANIMATION)) {
            PlayerAnimations.stop(context.caster(), animation);
        }
    }

    static Vec3 riseOffset(int tick) {
        double progress = Math.clamp(tick / (double) RISE_TICKS, 0, 1);
        double angle = progress * Mth.TWO_PI;
        double radius = 0.55 * Math.sin(progress * Math.PI);
        return new Vec3(radius * Math.cos(angle), RISE_HEIGHT * progress, radius * Math.sin(angle));
    }
}
