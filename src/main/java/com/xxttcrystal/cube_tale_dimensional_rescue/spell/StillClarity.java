package com.xxttcrystal.cube_tale_dimensional_rescue.spell;

import com.xxttcrystal.cube_magic_content.registry.ContentEffects;
import com.xxttcrystal.cube_tale_dimensional_rescue.DimensionalRescue;
import com.xxttcrystal.cube_tale_dimensional_rescue.character.StariverPassives;
import com.xxttcrystal.cube_tale_dimensional_rescue.mixin.EquipmentRefreshAccess;
import com.xxttcrystal.cube_tale_dimensional_rescue.monster.RescueTerrain;
import com.xxttcrystal.cube_tale_magic_lib.api.animation.PlayerAnimations;
import com.xxttcrystal.cube_tale_magic_lib.api.attribute.AttributeMath;
import com.xxttcrystal.cube_tale_magic_lib.api.combat.OffensiveSnapshot;
import com.xxttcrystal.cube_tale_magic_lib.api.damage.DamageHelper;
import com.xxttcrystal.cube_tale_magic_lib.api.damage.DamageTransformEvent;
import com.xxttcrystal.cube_tale_magic_lib.api.damage.PeriodicDamage;
import com.xxttcrystal.cube_tale_magic_lib.effect.ControlImmunity;
import com.xxttcrystal.cube_tale_magic_lib.effect.Invulnerability;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import com.xxttcrystal.cube_tale_magic_lib.api.spell.*;
import com.xxttcrystal.cube_tale_magic_lib.api.spell.event.SpellEvent;
import com.xxttcrystal.cube_tale_magic_lib.registry.*;
import java.util.Optional;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.*;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.living.MobEffectEvent;
import net.neoforged.neoforge.event.entity.player.AttackEntityEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.registries.*;

public final class StillClarity extends Spell {
    private static final DeferredRegister<Spell> SPELLS = DeferredRegister.create(Spells.REGISTRY_KEY, DimensionalRescue.MOD_ID);
    public static final DeferredHolder<Spell, StillClarity> SKILL = SPELLS.register("still_clarity", StillClarity::new);
    private static final DeferredRegister<MobEffect> EFFECTS = DeferredRegister.create(Registries.MOB_EFFECT, DimensionalRescue.MOD_ID);
    public static final DeferredHolder<MobEffect, MobEffect> EFFECT = EFFECTS.register("clarity", () -> new MobEffect(MobEffectCategory.BENEFICIAL, 0x92D8BC) {}
            .addAttributeModifier(Attributes.MOVEMENT_SPEED, DimensionalRescue.id("clarity_speed"), .40, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
    private static final DeferredRegister<AttachmentType<?>> TYPES = DeferredRegister.create(NeoForgeRegistries.Keys.ATTACHMENT_TYPES, DimensionalRescue.MOD_ID);
    private static final DeferredHolder<AttachmentType<?>, AttachmentType<Long>> UNTIL = TYPES.register("clarity_until", () -> AttachmentType.builder(() -> 0L).sync(ByteBufCodecs.VAR_LONG).build());
    public static final int DURATION = 50;

    private StillClarity() { super(SpellProperties.builder(CastMode.INSTANT).cooldown(440).manaCost(0).noBook().build()); }
    @Override public boolean characterSkill() { return true; }
    @Override public boolean canReplaceCast(Spell active) { return active == StariverBlades.DANCE.get(); }
    @Override public TargetRule targetRule() { return TargetRule.NONE; }

    public static long remaining(Player player) {
        Long end = player.getExistingDataOrNull(UNTIL);
        return end == null ? 0 : Math.max(0, end - player.level().getGameTime());
    }

    public static void register(IEventBus bus) {
        SPELLS.register(bus); EFFECTS.register(bus); TYPES.register(bus);
        com.xxttcrystal.cube_tale_magic_lib.effect.Invulnerability.registerGoldenState(player -> remaining(player)>0);
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, (AttackEntityEvent event) -> {
            if (remaining(event.getEntity()) > 0) event.setCanceled(true);
        });
        NeoForge.EVENT_BUS.addListener((SpellEvent.PreCast event) -> {
            if (active(event.context().caster())) event.setCanceled(true);
        });
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, StillClarity::intercept);
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, (MobEffectEvent.Remove event) -> {
            if (event.getEffect().is(EFFECT) && event.getEntity() instanceof ServerPlayer player) player.removeData(UNTIL);
        });
        NeoForge.EVENT_BUS.addListener((MobEffectEvent.Expired event) -> {
            if (event.getEffectInstance() != null && event.getEffectInstance().is(EFFECT) && event.getEntity() instanceof ServerPlayer player) player.removeData(UNTIL);
        });
        NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerChangedDimensionEvent event) -> { if (event.getEntity() instanceof ServerPlayer player) cancel(player); });
        NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerLoggedOutEvent event) -> { if (event.getEntity() instanceof ServerPlayer player) cancel(player); });
        NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerLoggedInEvent event) -> { if (event.getEntity() instanceof ServerPlayer player) cancel(player); });
        NeoForge.EVENT_BUS.addListener((LivingDeathEvent event) -> { if (event.getEntity() instanceof ServerPlayer player) cancel(player); });
    }
    private static boolean active(LivingEntity caster) {
        return caster instanceof ServerPlayer player && remaining(player) > 0 && player.hasEffect(EFFECT);
    }
    public static void renew(ServerPlayer player) {
        if (player.hasEffect(EFFECT)) player.setData(UNTIL, player.level().getGameTime() + DURATION);
    }

    public static void cancel(ServerPlayer player) {
        player.removeEffect(EFFECT);
        if (player.hasData(UNTIL)) player.removeData(UNTIL);
    }
    @Override public void onResolve(SpellCastContext context) {
        if (!(context.caster() instanceof ServerPlayer player) || !StariverPassives.isStariver(player)) return;
        StariverPassives.switchTo(player, StariverPassives.Weapon.SWORD);
        StariverPassives.activateCurrent(player);
        ((EquipmentRefreshAccess)player).rescue$refreshEquipment();
        if (player.addEffect(new MobEffectInstance(EFFECT, DURATION, 0, false, false, true)))
            player.setData(UNTIL, player.level().getGameTime() + DURATION);
    }
    private static void intercept(DamageTransformEvent event) {
        if (com.xxttcrystal.cube_tale_dimensional_rescue.white.WhiteBlade.piercesGuard(event.getSource())) return;
        if (!(event.getEntity() instanceof ServerPlayer player) || !active(player) || PeriodicDamage.isPeriodic(player, event.getSource())) return;
        event.setCanceled(true);
        if (event.getAmount() <= 0 || !(event.getSource().getEntity() instanceof LivingEntity attacker)
                || attacker.level() != player.level() || !TargetSelector.canLock(player, attacker)
                || !BlackDragonSpells.enemy(player, attacker)) return;
        var landing = landing(player, attacker, true);
        if (landing.isEmpty()) return;
        cancel(player);
        player.addEffect(new MobEffectInstance(Invulnerability.EFFECT, 20, 0, false, false));
        ControlImmunity.grant(player, 20);
        ContentEffects.clearControls(player);
        Vec3 origin = player.position(), feet = landing.get();
        Vec3 delta = attacker.getEyePosition().subtract(feet.add(0, player.getEyeHeight(), 0));
        float yaw = (float)Math.toDegrees(Math.atan2(-delta.x, delta.z));
        float pitch = (float)-Math.toDegrees(Math.atan2(delta.y, delta.horizontalDistance()));
        player.stopRiding();
        player.connection.teleport(feet.x, feet.y, feet.z, yaw, pitch);
        player.setDeltaMovement(Vec3.ZERO); player.hurtMarked = true; player.fallDistance = 0;
        player.swing(InteractionHand.MAIN_HAND, true);
        PlayerAnimations.play(player, DimensionalRescue.id("threefold_forehand"));
        ThreefoldCue.send(player, ThreefoldCue.Style.CLARITY, origin, feet);
        player.level().playSound(null, feet.x, feet.y, feet.z, SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.PLAYERS, .85f, 1.3f);
        float amount = AttributeMath.amount(3.25 * player.getAttributeValue(Attributes.ATTACK_DAMAGE) * ModAttributes.value(player, "spell_power"));
        var source = DamageHelper.source(player.level(), ModDamageTypes.MAGIC, DamageBranches.MAGIC.getKey(), player, player, feet, OffensiveSnapshot.capture(player));
        if (SpellDamage.hurt(attacker, source, amount)) {
            attacker.knockback(.9, -delta.x, -delta.z);
            attacker.hurtMarked = true;
        }
        SpellCaster.restoreCharges(player, ThreefoldRotation.SKILL, 1);
        SpellCaster.restoreCharges(player, RelicSalvo.SKILL, 1);
    }
    static Optional<Vec3> landing(ServerPlayer player, LivingEntity attacker, boolean behind) {
        Vec3 back = Vec3.directionFromRotation(0, attacker.getYRot()).scale(behind ? -1 : 1);
        double distance = (attacker.getBbWidth() + player.getBbWidth()) * .5 + .65;
        for (int angle : new int[]{0, 30, -30, 60, -60, 80, -80}) {
            Vec3 side = back.yRot((float)Math.toRadians(angle)).scale(distance);
            for (int height : new int[]{0, 1, -1, -2}) {
                Vec3 feet = attacker.position().add(side).add(0, height, 0);
                if (RescueTerrain.safe(player, feet) && TargetSelector.onGround(player.level(), feet)
                        && !player.getBoundingBox().move(feet.subtract(player.position())).intersects(attacker.getBoundingBox())
                        && player.level().clip(new ClipContext(attacker.getEyePosition(), feet.add(0, player.getEyeHeight(), 0),
                                ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player)).getType() == HitResult.Type.MISS)
                    return Optional.of(feet);
            }
        }
        return Optional.empty();
    }
}
