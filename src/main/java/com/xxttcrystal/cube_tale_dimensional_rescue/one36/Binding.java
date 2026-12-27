package com.xxttcrystal.cube_tale_dimensional_rescue.one36;

import com.mojang.serialization.Codec;
import com.xxttcrystal.cube_tale_dimensional_rescue.ice.IceCombat;
import com.xxttcrystal.cube_tale_magic_lib.api.attribute.PlayerAttributeModifiers;
import com.xxttcrystal.cube_tale_magic_lib.api.attribute.PlayerAttributeModifiers.Entry;
import com.xxttcrystal.cube_tale_magic_lib.api.attribute.PlayerAttributesLoadedEvent;
import com.xxttcrystal.cube_tale_magic_lib.api.combat.CombatActions;
import com.xxttcrystal.cube_tale_magic_lib.api.effect.ActionRestrictions;
import com.xxttcrystal.cube_tale_magic_lib.api.spell.*;
import com.xxttcrystal.cube_tale_magic_lib.mana.Mana;
import com.xxttcrystal.cube_tale_magic_lib.registry.ModAttributes;
import java.util.List;
import java.util.WeakHashMap;
import java.util.function.Supplier;
import net.combat_roll.api.CombatRoll;
import net.minecraft.commands.arguments.EntityAnchorArgument.Anchor;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.player.AttackEntityEvent;

import com.xxttcrystal.cube_tale_dimensional_rescue.DimensionalRescue;
import static net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation.*;

public final class Binding extends One36.Skill {
    private static final ResourceLocation SOURCE = DimensionalRescue.id("heavenly_binding");
    private static final ResourceLocation CAP = DimensionalRescue.id("binding_mana_cap");
    private static final Supplier<AttachmentType<Boolean>> BOUND = One36.TYPES.register("heavenly_binding",
            () -> AttachmentType.builder(() -> false).serialize(Codec.BOOL).sync(ByteBufCodecs.BOOL).build());
    private record Swing(int id, long tick) {}
    private static final WeakHashMap<ServerPlayer, Swing> PRIMARY = new WeakHashMap<>();
    private static final TargetingSpec BLINK = TargetingSpec.entity(16).withAimAssist(0).filtered(IceCombat::enemy);

    Binding() { super(10, 1); }

    static void register(IEventBus bus) {
        bus.addListener((FMLCommonSetupEvent event) -> event.enqueueWork(() -> TargetSelector.registerLockFilter(
                (caster, target) -> !(target instanceof Player p) || !bound(p) || !SpellRelations.isAlly(caster, p))));
        var events = NeoForge.EVENT_BUS;
        events.addListener((PlayerAttributesLoadedEvent event) -> {
            if (!event.isDeath() && bound(event.source()) && One36.owner(event.source())) apply(event.player());
        });
        events.addListener(EventPriority.LOWEST, (AttackEntityEvent event) -> {
            if (!(event.getEntity() instanceof ServerPlayer p) || !bound(p)) return;
            if (p.getAttackStrengthScale(.5F) >= 1 && IceCombat.enemy(p, event.getTarget()))
                PRIMARY.put(p, new Swing(event.getTarget().getId(), p.level().getGameTime()));
            else PRIMARY.remove(p);
        });
        events.addListener(Binding::sweep);
    }

    public static boolean bound(Player p) { return Boolean.TRUE.equals(p.getExistingDataOrNull(BOUND)); }

    private static List<Entry> bonuses() {
        return List.of(
                new Entry(Attributes.MAX_HEALTH, 1, ADD_MULTIPLIED_TOTAL),
                new Entry(Attributes.ATTACK_DAMAGE, 1, ADD_MULTIPLIED_TOTAL),
                new Entry(ModAttributes.get("final_damage_resistance"), .3, ADD_VALUE),
                new Entry(ModAttributes.get("final_damage_multiplier"), .3, ADD_VALUE),
                new Entry(ModAttributes.get("effect_resistance"), .99, ADD_VALUE),
                new Entry(Attributes.MOVEMENT_SPEED, 1, ADD_MULTIPLIED_TOTAL),
                new Entry(CombatRoll.Attributes.COUNT.entry, 3, ADD_VALUE),
                new Entry(CombatRoll.Attributes.DISTANCE.entry, .30, ADD_MULTIPLIED_BASE),
                new Entry(CombatRoll.Attributes.RECHARGE.entry, .30, ADD_MULTIPLIED_BASE),
                new Entry(Attributes.ENTITY_INTERACTION_RANGE, 1.5, ADD_VALUE),
                new Entry(ModAttributes.get("magic_damage_resistance"), 1, ADD_VALUE),
                new Entry(Attributes.KNOCKBACK_RESISTANCE, 10, ADD_VALUE),
                new Entry(Attributes.ATTACK_SPEED, .35, ADD_MULTIPLIED_TOTAL),
                new Entry(ModAttributes.get("crit_chance"), .5, ADD_VALUE));
    }

    private static void apply(ServerPlayer p) {
        PlayerAttributeModifiers.apply(p, SOURCE, bonuses());
        var mana = p.getAttribute(ModAttributes.get("max_mana"));
        mana.removeModifier(CAP);
        mana.addTransientModifier(new AttributeModifier(CAP, 0, ADD_VALUE));
    }

    static void clear(ServerPlayer p) {
        PRIMARY.remove(p);
        if (!bound(p)) return;
        p.removeData(BOUND);
        PlayerAttributeModifiers.remove(p, SOURCE, bonuses());
        p.getAttribute(ModAttributes.get("max_mana")).removeModifier(CAP);
        if (p.getHealth() > p.getMaxHealth()) p.setHealth(p.getMaxHealth());
    }

    @Override public TargetRule targetRule() { return TargetRule.SELF; }
    // The exit must remain usable even when passive regeneration is too slow to restore one point in 10 s.
    @Override public double manaCost(LivingEntity caster, int level, int stage) {
        return caster instanceof Player p && bound(p) ? 0 : 1;
    }
    @Override public void onResolve(SpellCastContext ctx) {
        var p = (ServerPlayer)ctx.caster();
        boolean ending = bound(p);
        if (ending) clear(p);
        else {
            Mana.set(p, 0);
            apply(p);
            // Login already deserializes this flag before the network connection exists.
            // Only a live cast changes the synchronized attachment.
            p.setData(BOUND, true);
        }
        p.displayClientMessage(One36.text(ending ? "unbound" : "bound"), true);
        p.serverLevel().sendParticles(ParticleTypes.ENCHANT, p.getX(), p.getY() + .8, p.getZ(), 50, .6, .9, .6, .3);
        p.level().playSound(null, p.blockPosition(), SoundEvents.BEACON_POWER_SELECT, SoundSource.PLAYERS, .7F, ending ? .7F : 1.3F);
    }

    private static void sweep(LivingDamageEvent.Post event) {
        var source = event.getSource();
        if (!source.is(DamageTypes.PLAYER_ATTACK) || !(source.getDirectEntity() instanceof ServerPlayer p) || !bound(p)) return;
        var hit = PRIMARY.get(p);
        var main = event.getEntity();
        if (hit == null || hit.id != main.getId() || hit.tick != p.level().getGameTime()) return;
        PRIMARY.remove(p);
        float amount = (float)(p.getAttributeValue(Attributes.ATTACK_DAMAGE) * .6);
        for (var victim : p.level().getEntitiesOfClass(LivingEntity.class, main.getBoundingBox().inflate(2, 1, 2),
                e -> e != main && e.distanceToSqr(main) <= 4 && IceCombat.enemy(p, e) && main.hasLineOfSight(e))) {
            CombatActions.hurt(victim, p.damageSources().playerAttack(p), amount);
        }
        p.serverLevel().sendParticles(ParticleTypes.SWEEP_ATTACK, main.getX(), main.getY(.5), main.getZ(), 1, 0, 0, 0, 0);
    }

    public static LivingEntity blinkTarget(Player p) {
        if (!bound(p) || p.isPassenger() || p.isUsingItem() || ActionRestrictions.stunned(p) || Edicts.disarmed(p)) return null;
        Vec3 look = p.getLookAngle();
        if (!p.level().getEntitiesOfClass(LivingEntity.class, p.getBoundingBox().inflate(5),
                e -> IceCombat.enemy(p, e) && p.distanceToSqr(e) <= 25
                        && e.position().subtract(p.position()).dot(look) > 0 && p.hasLineOfSight(e)).isEmpty()) return null;
        if (TargetSelector.acquire(p, BLINK) instanceof SpellTarget.EntityTarget lock
                && lock.resolve(p.level()) instanceof LivingEntity e && p.distanceToSqr(e) > 25 && p.distanceToSqr(e) <= 256) return e;
        return null;
    }

    static void blink(ServerPlayer p) {
        LivingEntity e = blinkTarget(p);
        if (e == null) return;
        Vec3 front = Vec3.directionFromRotation(0, e.getYHeadRot());
        double gap = .55 + (p.getBbWidth() + e.getBbWidth()) * .5;
        for (int step = 0; step < 6; step++) {
            var feet = e.position().add(front.scale(gap + step * .35));
            var box = p.getBoundingBox().move(feet.subtract(p.position()));
            if (!p.level().getWorldBorder().isWithinBounds(box) || !p.level().noCollision(p, box)
                    || p.level().isOutsideBuildHeight(net.minecraft.core.BlockPos.containing(feet))) continue;
            Vec3 eye = feet.add(0, p.getEyeHeight(), 0);
            if (p.level().clip(new ClipContext(eye, e.getEyePosition(), ClipContext.Block.COLLIDER,
                    ClipContext.Fluid.NONE, p)).getType() != HitResult.Type.MISS) continue;
            p.serverLevel().sendParticles(ParticleTypes.REVERSE_PORTAL, p.getX(), p.getY(.5), p.getZ(), 18, .35, .6, .35, .04);
            p.teleportTo(feet.x, feet.y, feet.z);
            p.lookAt(Anchor.EYES, e, Anchor.EYES);
            p.level().playSound(null, p.blockPosition(), SoundEvents.ENDERMAN_TELEPORT, SoundSource.PLAYERS, .7F, 1.35F);
            if (p.hasLineOfSight(e) && p.canInteractWithEntity(e, 0)) {
                p.attack(e);
                p.swing(InteractionHand.MAIN_HAND, true);
            }
            return;
        }
    }
}
