package com.xxttcrystal.cube_tale_dimensional_rescue.spell;

import com.xxttcrystal.cube_magic_content.registry.ContentEffects;
import com.xxttcrystal.cube_tale_dimensional_rescue.DimensionalRescue;
import com.xxttcrystal.cube_tale_dimensional_rescue.character.StariverPassives;
import com.xxttcrystal.cube_tale_dimensional_rescue.character.StariverPassives.Weapon;
import com.xxttcrystal.cube_tale_magic_lib.api.animation.PlayerAnimations;
import com.xxttcrystal.cube_tale_magic_lib.api.attribute.AttributeMath;
import com.xxttcrystal.cube_tale_magic_lib.api.combat.OffensiveSnapshot;
import com.xxttcrystal.cube_tale_magic_lib.api.damage.DamageHelper;
import com.xxttcrystal.cube_tale_magic_lib.api.effect.ActionRestrictions;
import com.xxttcrystal.cube_tale_magic_lib.effect.ControlImmunity;
import com.xxttcrystal.cube_tale_magic_lib.effect.Invulnerability;
import net.minecraft.world.effect.MobEffectInstance;
import com.xxttcrystal.cube_tale_magic_lib.api.spell.*;
import com.xxttcrystal.cube_tale_magic_lib.api.spell.domain.GroundFracture;
import com.xxttcrystal.cube_tale_magic_lib.registry.DamageBranches;
import com.xxttcrystal.cube_tale_magic_lib.registry.ModDamageTypes;
import com.xxttcrystal.cube_tale_magic_lib.registry.Spells;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import java.util.function.Supplier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

public final class ThreefoldRotation extends Spell {
    private static final DeferredRegister<Spell> SPELLS = DeferredRegister.create(Spells.REGISTRY_KEY, DimensionalRescue.MOD_ID);
    public static final DeferredHolder<Spell, Spell> SKILL = SPELLS.register("threefold_rotation", ThreefoldRotation::new);
    private static final DeferredRegister<AttachmentType<?>> ATTACHMENTS = DeferredRegister.create(NeoForgeRegistries.Keys.ATTACHMENT_TYPES, DimensionalRescue.MOD_ID);
    private static final Supplier<AttachmentType<Motion>> MOTION = ATTACHMENTS.register("threefold_motion", () ->
            AttachmentType.<Motion>builder(() -> { throw new IllegalStateException("Motion requires a resolved cast"); }).build());

    private record Strike(Weapon weapon, float amount, OffensiveSnapshot offense) {}
    public static final int DASH_TICKS = 4;
    private static final float DASH_LENGTH = 8, DASH_PADDING = .70f;
    public static final double DASH_SPEED = DASH_LENGTH / DASH_TICKS;
    private static final float SWORD_RADIUS = 6, SWORD_ANGLE = 150, AXE_LENGTH = 8, AXE_WIDTH = 4;
    private static final TargetRule SPEAR_RANGE = TargetRule.NONE.withIndicators(SpellIndicator.path(DASH_PADDING, 0x985F9EF5));
    private static final TargetRule SWORD_RANGE = TargetRule.NONE.withIndicators(SpellIndicator.cone(SWORD_RADIUS, SWORD_ANGLE, 0x9861BCA6));
    private static final TargetRule AXE_RANGE = TargetRule.NONE.withIndicators(SpellIndicator.line(AXE_LENGTH, AXE_WIDTH, 0x989C723C));
    private record Motion(Strike strike, ResourceKey<Level> dimension, long started, Vec3 origin, Vec3 forward,
                          double limit, Vec3 previous, Set<UUID> hit) {
        Motion observed(Vec3 point) { return new Motion(strike, dimension, started, origin, forward, limit, point, hit); }
    }

    private ThreefoldRotation() { super(SpellProperties.builder(CastMode.INSTANT).charges(3, 50).cooldown(200).manaCost(35).noBook().build()); }
    @Override public boolean characterSkill() { return true; }
    @Override public TargetRule targetRule() { return TargetRule.NONE; }
    @Override public TargetRule targetRule(LivingEntity caster, int formIndex) {
        if (!(caster instanceof Player player)) return TargetRule.NONE;
        return StariverPassives.sequenceWeapon(player).map(weapon -> switch (weapon.next()) {
            case SPEAR -> SPEAR_RANGE; case SWORD -> SWORD_RANGE; case AXE -> AXE_RANGE;
        }).orElse(TargetRule.NONE);
    }
    @Override public SpellTarget previewTarget(LivingEntity caster, int spellLevel, int chainSegment) {
        return targetRule(caster, 0) == SPEAR_RANGE
                ? new SpellTarget.PositionTarget(SpellMovement.trace(caster, forward(caster), DASH_LENGTH).end()) : SpellTarget.NONE;
    }

    public static void register(IEventBus bus) {
        SPELLS.register(bus);
        ATTACHMENTS.register(bus);
        bus.addListener(ThreefoldCue::register);
        NeoForge.EVENT_BUS.addListener((PlayerTickEvent.Pre event) -> {
            if (event.getEntity() instanceof ServerPlayer player) advance(player, true);
        });
        NeoForge.EVENT_BUS.addListener((PlayerTickEvent.Post event) -> {
            if (event.getEntity() instanceof ServerPlayer player) advance(player, false);
        });
        NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerLoggedOutEvent event) -> { if (event.getEntity() instanceof ServerPlayer player) cancel(player); });
        NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerChangedDimensionEvent event) -> { if (event.getEntity() instanceof ServerPlayer player) cancel(player); });
    }
    public static void cancel(ServerPlayer player) { if (player.hasData(MOTION)) player.removeData(MOTION); }

    @Override public void onResolve(SpellCastContext context) {
        if (context.caster() instanceof ServerPlayer player)
            StariverPassives.castAfterSwitch(player, weapon -> strike(context, player, weapon));
    }

    private void strike(SpellCastContext context, ServerPlayer player, Weapon weapon) {
        double attack = player.getAttributeValue(Attributes.ATTACK_DAMAGE);
        var strike = new Strike(weapon, AttributeMath.amount(switch (weapon) {
            case SPEAR -> 1.70 * attack * Math.sqrt(context.power() * context.elementPower("lightning"));
            case SWORD -> 1.625 * attack * Math.sqrt(context.power() * context.elementPower("wind"));
            case AXE -> 4.15 * attack * Math.sqrt(context.power() * context.elementPower("earth"));
        }), OffensiveSnapshot.capture(player));
        Vec3 origin = player.position(), direction = forward(player);
        long now = player.level().getGameTime();
        double limit = weapon == Weapon.SPEAR ? SpellMovement.trace(player, direction, DASH_LENGTH).distance() : 0;
        if (weapon == Weapon.SWORD || limit > 1e-4) player.setData(MOTION, new Motion(strike, player.level().dimension(), now,
                origin, direction, limit, origin, new HashSet<>()));
        switch (weapon) {
            case SWORD -> sweep(player, strike, false);
            case AXE -> {
                ControlImmunity.grant(player, 69);
                ContentEffects.clearControls(player);
                cleave(player, strike);
            }
            case SPEAR -> {
                player.addEffect(new MobEffectInstance(Invulnerability.EFFECT, DASH_TICKS + 1, 0, false, false));
                if (limit > 1e-4) ThreefoldCue.drive(player, now, origin, origin.add(direction.scale(limit)));
                PlayerAnimations.play(player, DimensionalRescue.id("threefold_lunge"));
                sound(player, SoundEvents.TRIDENT_THROW.value(), 1.25f);
            }
        }
    }

    private static void advance(ServerPlayer player, boolean beforeTravel) {
        var motion = player.getExistingDataOrNull(MOTION);
        if (motion == null || beforeTravel != (motion.strike().weapon() == Weapon.SPEAR)) return;
        if (!player.isAlive() || !StariverPassives.isStariver(player) || player.level().dimension() != motion.dimension()) { cancel(player); return; }
        long age = player.level().getGameTime() - motion.started();
        if (age <= 0) return;
        if (motion.strike().weapon() == Weapon.SWORD) {
            if (age < 6) return;
            cancel(player);
            sweep(player, motion.strike(), true);
        } else if (age > DASH_TICKS + 6 + Math.clamp((player.connection.latency() + 49) / 50, 0, 32) || player.isPassenger() || ActionRestrictions.stunned(player)) cancel(player);
        else observeDash(player, motion);
    }

    static void finishDash(ServerPlayer player, long castTick) {
        var motion = player.getExistingDataOrNull(MOTION);
        if (motion == null || motion.strike().weapon() != Weapon.SPEAR || motion.started() != castTick) return;
        if (player.isAlive() && !player.isPassenger() && !ActionRestrictions.stunned(player) && StariverPassives.isStariver(player)
                && motion.dimension() == player.level().dimension()) observeDash(player, motion);
        cancel(player);
    }

    private static void observeDash(ServerPlayer player, Motion motion) {
        Vec3 from = motion.previous(), to = player.position(), offset = to.subtract(motion.origin());
        double progress = offset.dot(motion.forward()), advance = to.subtract(from).dot(motion.forward());
        double lateral = offset.x * motion.forward().z - offset.z * motion.forward().x;
        if (Math.abs(lateral) > player.getBbWidth() + DASH_PADDING || Math.abs(offset.y) > 3 || progress > motion.limit() + .5 || progress < -.5) { cancel(player); return; }
        if (advance < 1e-4) return;
        if (progress > motion.limit()) to = from.lerp(to, Math.clamp(1 - (progress - motion.limit()) / advance, 0, 1));
        Vec3 delta = to.subtract(from);
        if (delta.lengthSqr() > 1e-8) {
            for (var target : SpellArea.inSweep(player, from, to, DASH_PADDING, BlackDragonSpells::enemy)) {
                Vec3 centre = target.getBoundingBox().getCenter();
                double fraction = Math.clamp(centre.subtract(from).dot(delta) / delta.lengthSqr(), 0, 1);
                if (clear(player, from.add(delta.scale(fraction)).add(0, player.getBbHeight()*.55, 0), centre) && motion.hit().add(target.getUUID())) hit(player, target, motion.strike());
            }
            ThreefoldCue.segment(player, motion.started(), from, to);
        }
        if (progress >= motion.limit() - 1e-4) cancel(player);
        else player.setData(MOTION, motion.observed(to));
    }

    private static Vec3 forward(LivingEntity caster) { return Vec3.directionFromRotation(0, caster.getYRot()); }
    private static boolean clear(ServerPlayer player, Vec3 from, Vec3 to) {
        return player.level().clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player)).getType() == HitResult.Type.MISS;
    }
    private static void sweep(ServerPlayer player, Strike strike, boolean reverse) {
        Vec3 origin = player.position().add(0, 1, 0), direction = forward(player);
        for (var target : player.level().getEntitiesOfClass(LivingEntity.class, new AABB(origin, origin).inflate(SWORD_RADIUS, 1.5, SWORD_RADIUS), entity -> BlackDragonSpells.enemy(player, entity))) {
            if (SpellSector.intersects(origin, direction, SWORD_RADIUS, SWORD_ANGLE / 2, 1.5, target.getBoundingBox()) && clear(player, origin, target.getBoundingBox().getCenter())) hit(player, target, strike);
        }
        PlayerAnimations.play(player, DimensionalRescue.id(reverse ? "threefold_backhand" : "threefold_forehand"));
        ThreefoldCue.send(player, reverse ? ThreefoldCue.Style.BACKHAND : ThreefoldCue.Style.FOREHAND, origin, origin.add(direction));
        sound(player, SoundEvents.PLAYER_ATTACK_SWEEP, reverse ? 1.15f : .9f);
    }
    private static void cleave(ServerPlayer player, Strike strike) {
        Vec3 origin = player.position(), direction = forward(player);
        for (var target : SpellArea.inRect(player, origin, player.getYRot(), AXE_WIDTH, AXE_LENGTH, 2.5, BlackDragonSpells::enemy)) {
            if (clear(player, origin.add(0, 1, 0), target.getBoundingBox().getCenter())) hit(player, target, strike);
        }
        PlayerAnimations.play(player, DimensionalRescue.id("threefold_cleave"));
        var fracture = GroundFracture.trace(player, direction, AXE_LENGTH, AXE_WIDTH);
        ThreefoldCue.cleave(player, origin, origin.add(direction), fracture);
        Vec3 impact = fracture == null ? origin.add(direction.scale(AXE_LENGTH * .5)) : fracture.tiles().stream()
                .filter(tile -> tile.lane() == 0).reduce((first, last) -> last).orElseThrow().center();
        player.level().playSound(null, impact.x, impact.y, impact.z, SoundEvents.GENERIC_EXPLODE.value(), SoundSource.PLAYERS, .95f, .8f);
        sound(player, SoundEvents.STONE_BREAK, .75f);
    }
    private static void sound(ServerPlayer player, net.minecraft.sounds.SoundEvent sound, float pitch) {
        player.level().playSound(null, player.blockPosition(), sound, SoundSource.PLAYERS, .85f, pitch);
    }
    private static void hit(ServerPlayer player, Entity target, Strike strike) {
        var type = switch (strike.weapon()) { case SWORD -> ModDamageTypes.WIND; case AXE -> ModDamageTypes.EARTH; case SPEAR -> ModDamageTypes.LIGHTNING; };
        var branch = switch (strike.weapon()) { case SWORD -> DamageBranches.WIND; case AXE -> DamageBranches.EARTH; case SPEAR -> DamageBranches.LIGHTNING; };
        SpellDamage.hurt(target, DamageHelper.source(player.level(), type, branch.getKey(), player, player, player.position(), strike.offense()), strike.amount());
    }
}
