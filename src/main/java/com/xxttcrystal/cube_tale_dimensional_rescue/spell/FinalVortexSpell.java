package com.xxttcrystal.cube_tale_dimensional_rescue.spell;

import com.xxttcrystal.cube_magic_content.registry.ContentEffects;
import com.xxttcrystal.cube_magic_content.spell.DragonMomentumSpell;
import com.xxttcrystal.cube_tale_dimensional_rescue.DimensionalRescue;
import com.xxttcrystal.cube_tale_dimensional_rescue.character.BlackDragonBoss;
import com.xxttcrystal.cube_tale_dimensional_rescue.character.CharacterSelection;
import com.xxttcrystal.cube_tale_magic_lib.api.combat.OffensiveSnapshot;
import com.xxttcrystal.cube_tale_magic_lib.api.effect.ActionRestrictions;
import com.xxttcrystal.cube_tale_magic_lib.api.spell.CastFailure;
import com.xxttcrystal.cube_tale_magic_lib.api.spell.CastMode;
import com.xxttcrystal.cube_tale_magic_lib.api.spell.CastResult;
import com.xxttcrystal.cube_tale_magic_lib.api.spell.Spell;
import com.xxttcrystal.cube_tale_magic_lib.api.spell.SpellArea;
import com.xxttcrystal.cube_tale_magic_lib.api.spell.SpellCastContext;
import com.xxttcrystal.cube_tale_magic_lib.api.spell.SpellDamage;
import com.xxttcrystal.cube_tale_magic_lib.api.spell.SpellIndicator;
import com.xxttcrystal.cube_tale_magic_lib.api.spell.SpellMovement;
import com.xxttcrystal.cube_tale_magic_lib.api.spell.SpellProperties;
import com.xxttcrystal.cube_tale_magic_lib.api.spell.SpellRelations;
import com.xxttcrystal.cube_tale_magic_lib.api.spell.SpellVolume;
import com.xxttcrystal.cube_tale_magic_lib.api.spell.TargetRule;
import com.xxttcrystal.cube_tale_magic_lib.api.spell.SpellPhase;
import com.xxttcrystal.cube_tale_magic_lib.api.spell.SpellTarget;
import com.xxttcrystal.cube_tale_magic_lib.api.spell.TargetSelector;
import com.xxttcrystal.cube_tale_magic_lib.api.spell.TargetingSpec;
import com.xxttcrystal.cube_tale_magic_lib.api.spell.domain.DomainContext;
import com.xxttcrystal.cube_tale_magic_lib.api.spell.domain.DomainVisual;
import com.xxttcrystal.cube_tale_magic_lib.api.spell.domain.SpellDomainBehavior;
import com.xxttcrystal.cube_tale_magic_lib.api.spell.domain.SpellDomains;
import com.xxttcrystal.cube_tale_magic_lib.registry.DamageBranches;
import com.xxttcrystal.cube_tale_magic_lib.registry.ElementTypes;
import com.xxttcrystal.cube_tale_magic_lib.registry.ModDamageTypes;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

final class FinalVortexSpell extends Spell {
    static final int CHANT_TICKS = 48;
    static final int COOLDOWN = 1200;
    static final float RADIUS = 6;
    static final int INTERVAL = 10;
    static final int PULSES = 10;
    static final int DURATION = INTERVAL * PULSES;
    static final int STUN_TICKS = 20;
    static final float STUN_CHANCE = 0.15f;
    static final double MAGIC_SCALE = 0.6;
    static final double PHYSICAL_SCALE = 0.8;
    private static final TargetingSpec ENTITY_TARGET = TargetingSpec.entity(28)
            .filtered((caster, target) -> BlackDragonSpells.enemy(caster, target)
                    && com.xxttcrystal.cube_magic_content.spell.LightningJudgmentSpell.canTarget(caster, target));
    private static final TargetingSpec MIXED_TARGET = new TargetingSpec(SpellTarget.Kind.POSITION, 28,
            true, true, true, 2, 0.6, ENTITY_TARGET.filter(), true).retainingLockBeyondRange();
    private static final TargetRule TARGET = TargetRule.of(MIXED_TARGET,
            SpellIndicator.tether(), SpellIndicator.sphere(SpellIndicator.Anchor.TARGET, RADIUS, 0xA07749BB))
            .withSelector(context -> selectTarget(context.caster()));
    private static final SpellVolume BOUNDS = SpellVolume.cylinder(RADIUS, 2 * RADIUS);

    FinalVortexSpell() {
        super(SpellProperties.builder(CastMode.CHANT_RELEASE).chantTicks(CHANT_TICKS).cooldown(COOLDOWN).manaCost(0)
                .primaryElement(ElementTypes.DARK.getKey()).noBook()
                .animation(SpellPhase.CHANT_START, DimensionalRescue.id("final_vortex_chant"))
                .animation(SpellPhase.RESOLVE, DimensionalRescue.id("final_vortex_cast")).build());
    }

    @Override public boolean characterSkill() { return true; }

    @Override public boolean skipChant(SpellCastContext context) {
        // A live mark grants the shortcut for both ground and entity casts. Collision/control immunity
        // only decide whether an entity can be relocated; they never consume or invalidate the mark.
        return context.caster() instanceof ServerPlayer player && DragonMomentumSpell.marker(player).isPresent();
    }
    @Override public void onChantStart(SpellCastContext context) {
        // Capture accepted activation, not preview/pre-cast; never announce a rejected resolve.
        context.data().putBoolean("MarkedInstantCast", context.chantLength() <= 0 && skipChant(context));
    }

    @Override public TargetRule targetRule() { return TARGET; }

    private static SpellTarget selectTarget(LivingEntity caster) {
        SpellTarget entity = TargetSelector.acquire(caster, ENTITY_TARGET);
        return entity instanceof SpellTarget.EntityTarget ? entity : TargetSelector.acquire(caster, MIXED_TARGET);
    }

    @Override public SpellTarget previewTarget(LivingEntity caster, int spellLevel, int chainSegment) {
        return selectTarget(caster);
    }
    @Override public boolean canContinue(SpellCastContext context) {
        return context.caster() instanceof ServerPlayer player && BlackDragonBoss.isBlackDragon(player)
                && !CharacterSelection.locked(player);
    }

    @Override public CastResult checkPreCast(SpellCastContext context) {
        if (!canContinue(context)) return CastResult.fail(CastFailure.INVALID_CASTER);
        return context.target() instanceof SpellTarget.EntityTarget || context.target() instanceof SpellTarget.PositionTarget
                ? CastResult.success() : CastResult.fail(CastFailure.NO_GROUND);
    }

    @Override public void onResolve(SpellCastContext context) {
        LivingEntity target = context.targetEntity() instanceof LivingEntity living ? living : null;
        if (target != null && !ENTITY_TARGET.filter().test(context.caster(), target)) return;
        var caster = (ServerPlayer) context.caster();
        var level = context.level();
        Vec3 centre = target != null ? target.position() : context.target().position(level).orElse(null);
        if (centre == null) return;
        if (target != null && !ActionRestrictions.controlImmune(target)) {
            var mark = DragonMomentumSpell.marker(caster).filter(point -> SpellMovement.canStandAt(target, point));
            if (mark.isPresent()) {
                Vec3 destination = mark.get();
                var before = centre;
                target.stopRiding();
                if (target instanceof Player player && player.isFallFlying()) player.stopFallFlying();
                target.teleportTo(destination.x, destination.y, destination.z);
                target.setDeltaMovement(Vec3.ZERO);
                target.resetFallDistance();
                centre = target.position();
                level.sendParticles(ParticleTypes.REVERSE_PORTAL, before.x, before.y + 1, before.z, 18, 0.35, 0.4, 0.35, 0.08);
                level.playSound(null, centre.x, centre.y, centre.z, SoundEvents.ENDERMAN_TELEPORT, SoundSource.PLAYERS, 0.9f, 0.65f);
            }
        }
        CompoundTag data = new CompoundTag();
        data.putLong("Start", level.getGameTime());
        data.putDouble("Attack", caster.getAttributeValue(Attributes.ATTACK_DAMAGE));
        data.put("Offense", OffensiveSnapshot.capture(caster).save());
        SpellDomains.spawn(level, BlackDragonSpells.VORTEX, centre.add(0, -RADIUS, 0), BOUNDS, DURATION + 1,
                SpellRelations.DamageOrigin.capture(caster), data,
                new DomainVisual(DimensionalRescue.id("textures/gui/spell/final_vortex.png"), 0x007849AE, level.random.nextInt(), false));
        if (context.data().getBoolean("MarkedInstantCast")) {
            level.playSound(null, caster.getX(), caster.getY(), caster.getZ(),
                    SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 0.9f, 1.35f);
        }
        level.playSound(null, centre.x, centre.y, centre.z, SoundEvents.WARDEN_SONIC_BOOM, SoundSource.PLAYERS, 0.8f, 0.65f);
    }

    static boolean pulseAt(long elapsed) { return elapsed > 0 && elapsed <= DURATION && elapsed % INTERVAL == 0; }

    static final class Vortex extends SpellDomainBehavior {
        @Override public void onTick(DomainContext context) {
            if (!(context.caster() instanceof ServerPlayer caster) || !caster.isAlive() || !BlackDragonBoss.isBlackDragon(caster)
                    || caster.level() != context.level() || CharacterSelection.locked(caster)) {
                SpellDomains.cancel(context.level(), context.id());
                return;
            }
            Vec3 centre = context.anchor().add(0, RADIUS, 0);
            if (context.age() % 2 == 0) spiral(context, centre);
            var level = context.level();
            long elapsed = level.getGameTime() - context.data().getLong("Start");
            if (!pulseAt(elapsed)) return;
            var offense = OffensiveSnapshot.load(context.data().getCompound("Offense"));
            double attack = context.data().getDouble("Attack");
            var magic = BlackDragonSpells.source(level, ModDamageTypes.MAGIC, DamageBranches.MAGIC.getKey(), null, caster, centre, offense);
            var physical = BlackDragonSpells.source(level, ModDamageTypes.PHYSICAL, DamageBranches.PHYSICAL.getKey(), null, caster, centre, offense);
            for (var entity : SpellArea.inSphere(level, centre, RADIUS, candidate -> BlackDragonSpells.enemy(caster, candidate))) {
                var target = (LivingEntity) entity;
                boolean hit = SpellDamage.hurt(target, magic, BlackDragonSpells.damage(attack, MAGIC_SCALE),
                        physical, BlackDragonSpells.damage(attack, PHYSICAL_SCALE));
                if (!target.isAlive() || ActionRestrictions.controlImmune(target)) continue;
                Vec3 delta = centre.subtract(target.position());
                if (delta.lengthSqr() > 0.04) {
                    target.setDeltaMovement(target.getDeltaMovement().scale(0.5).add(delta.normalize().scale(Math.min(0.68, delta.length() * 0.25))));
                    target.hurtMarked = true;
                }
                if (hit && level.random.nextFloat() < STUN_CHANCE) {
                    target.addEffect(new MobEffectInstance(ContentEffects.STUN, STUN_TICKS), caster);
                }
            }
            if (elapsed == DURATION) {
                for (var entity : SpellArea.inSphere(level, centre, RADIUS, candidate -> BlackDragonSpells.enemy(caster, candidate))) {
                    SpellDamage.hurt((LivingEntity) entity, physical, BlackDragonSpells.damage(attack, 1.2),
                            magic, BlackDragonSpells.damage(attack, 0.8));
                }
                level.sendParticles(com.xxttcrystal.cube_magic_content.registry.ContentParticles.VORTEX_EXPLOSION.get(),
                        centre.x, centre.y + 0.6, centre.z, 9, 1.25, 0.8, 1.25, 0);
                level.sendParticles(ParticleTypes.PORTAL, centre.x, centre.y + 0.6, centre.z, 100, 1.8, 1, 1.8, 0.6);
                level.playSound(null, centre.x, centre.y, centre.z, SoundEvents.GENERIC_EXPLODE.value(), SoundSource.PLAYERS, 1.1f, 0.82f);
                SpellDomains.cancel(level, context.id());
            }
        }

        @Override public void onPause(DomainContext context) { SpellDomains.cancel(context.level(), context.id()); }
        @Override public void onResume(DomainContext context) { SpellDomains.cancel(context.level(), context.id()); }

        private static void spiral(DomainContext context, Vec3 centre) {
            var level = context.level();
            double rotation = context.age() * 0.2;
            for (int step = 0; step < 8; step++) {
                double angle = rotation + step * Math.PI / 4;
                double radius = RADIUS - step * 0.56;
                Vec3 point = centre.add(Math.cos(angle) * radius, 0.15 + step * 0.22, Math.sin(angle) * radius);
                level.sendParticles(step % 2 == 0 ? ParticleTypes.DRAGON_BREATH : ParticleTypes.REVERSE_PORTAL,
                        point.x, point.y, point.z, 2, 0.13, 0.08, 0.13, 0.02);
            }
        }
    }
}
