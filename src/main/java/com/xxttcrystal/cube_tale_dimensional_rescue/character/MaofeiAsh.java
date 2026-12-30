package com.xxttcrystal.cube_tale_dimensional_rescue.character;

import com.xxttcrystal.cube_tale_dimensional_rescue.ice.IceCombat;
import com.xxttcrystal.cube_tale_magic_lib.api.attribute.AttributeMath;
import com.xxttcrystal.cube_tale_magic_lib.api.damage.DamageHelper;
import com.xxttcrystal.cube_tale_magic_lib.registry.ModAttributes;
import com.xxttcrystal.cube_tale_magic_lib.registry.ModDamageTypes;
import com.xxttcrystal.cube_tale_magic_lib.api.effect.ActionRestrictions;
import com.xxttcrystal.cube_tale_magic_lib.api.spell.SpellCaster;
import com.mojang.serialization.Codec;
import java.util.Set;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.*;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.neoforged.neoforge.common.EffectCure;
import net.neoforged.neoforge.registries.DeferredHolder;

import static com.xxttcrystal.cube_tale_dimensional_rescue.DimensionalRescue.id;
import static net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation.*;

public final class MaofeiAsh {
    private MaofeiAsh() {}
    private static final ThreadLocal<Boolean> BUSY = ThreadLocal.withInitial(() -> false);
    public static final DeferredHolder<MobEffect, MobEffect> ASH = Maofei.EFFECTS.register("return_to_ash", () ->
            new MobEffect(MobEffectCategory.BENEFICIAL, 0xEF6338) {
                @Override public void fillEffectCures(Set<EffectCure> cures, MobEffectInstance instance) {}
            }.addAttributeModifier(Attributes.MAX_HEALTH, id("return_to_ash"), 2, ADD_MULTIPLIED_TOTAL)
             .addAttributeModifier(Attributes.ARMOR, id("maofei_power_lock"), 0, ADD_VALUE)
             .addAttributeModifier(ModAttributes.get("armor_penetration_ratio"), id("return_to_ash"), .65, ADD_VALUE));

    private static final Supplier<AttachmentType<Long>> LOCKED_UNTIL = Maofei.TYPES.register("maofei_ash_combat",
            () -> AttachmentType.builder(() -> 0L).serialize(Codec.LONG).copyOnDeath().build());

    static boolean available(ServerPlayer p) {
        return !p.hasEffect(ASH) && p.getData(LOCKED_UNTIL) <= p.server.overworld().getGameTime();
    }

    static void combat(ServerPlayer p) {
        if (p.getData(LOCKED_UNTIL) > p.server.overworld().getGameTime()) lock(p);
    }

    private static void lock(ServerPlayer p) {
        p.setData(LOCKED_UNTIL, p.server.overworld().getGameTime() + 300);
    }

    public static boolean rescue(ServerPlayer p) {
        if (!Maofei.owner(p) || CharacterSelection.locked(p) || p.isSpectator() || p.hasEffect(ASH)
                || SpellCaster.cooldown(p, MaofeiSkills.ASH) > 0) return false;
        SpellCaster.activeCast(p).filter(ctx -> ctx.spell() == MaofeiSkills.ASH.get())
                .ifPresent(ctx -> SpellCaster.cancel(p, ctx.castId()));
        SpellCaster.setCooldown(p, MaofeiSkills.ASH, 480 * 20);
        start(p, false);
        return true;
    }

    static boolean withoutStrike(BooleanSupplier action) {
        boolean busy = BUSY.get();
        BUSY.set(true);
        try { return action.getAsBoolean(); }
        finally { if (busy) BUSY.set(true); else BUSY.remove(); }
    }

    static void register() {
        ActionRestrictions.registerControlImmunity(entity -> entity.hasEffect(ASH));
        // Initialize ASH before the common effect registry freezes.
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(MaofeiAsh::maintain);
    }

    private static void maintain(net.neoforged.neoforge.event.tick.PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer p)) return;
        var ash = p.getEffect(ASH);
        if (ash == null) return;
        if (!Maofei.owner(p)) { end(p); return; }
        var regen = p.getEffect(MobEffects.REGENERATION);
        if (regen == null || regen.getAmplifier() < 4) regenerate(p, ash.getDuration());
    }

    private static void regenerate(ServerPlayer p, int ticks) {
        p.addEffect(new MobEffectInstance(MobEffects.REGENERATION, ticks, 4, true, false, true), p);
    }

    static void start(ServerPlayer p, boolean manual) {
        if (manual) lock(p);
        for (var q : MaofeiFire.enemies(p, p.position(), MaofeiSkills.ASH_HALF)) Maofei.mark(p, q, 400);
        for (var ally : p.serverLevel().players())
            if (Maofei.inside(p, ally, MaofeiSkills.ASH_HALF) && IceCombat.ally(p, ally)) MaofeiSkills.candle(p, ally, 5);
        withoutStrike(() -> {
            p.addEffect(new MobEffectInstance(ASH, 400, 0, false, false, true), p);
            regenerate(p, 400);
            p.setHealth(p.getMaxHealth() * .5f);
            return true;
        });
        MaofeiFire.circle(p, p.position(), 1.25, true);
    }

    static void end(ServerPlayer p) {
        var ash = p.getEffect(ASH);
        if (ash == null) return;
        var regen = p.getEffect(MobEffects.REGENERATION);
        if (regen != null && regen.isAmbient() && !regen.isVisible() && regen.getAmplifier() == 4
                && Math.abs(regen.getDuration() - ash.getDuration()) <= 1) p.removeEffect(MobEffects.REGENERATION);
        p.removeEffect(ASH);
        if (p.getHealth() > p.getMaxHealth()) p.setHealth(p.getMaxHealth());
    }

    // SynchedEntityData notifies only after an actual write. This also covers raw vitality writes.
    public static void changed(ServerPlayer p) {
        if (!p.hasEffect(ASH) || BUSY.get() || !Maofei.owner(p)) return;
        var choices = MaofeiFire.enemies(p, p.position(), MaofeiSkills.STRIKE_HALF);
        if (choices.isEmpty()) return;
        float damage = AttributeMath.amount(.25 * Maofei.fireAttack(p));
        if (damage <= 0) return;
        var victim = choices.get(p.getRandom().nextInt(choices.size()));
        int old = victim.invulnerableTime;
        boolean landed = false;
        BUSY.set(true);
        try {
            victim.invulnerableTime = 0;
            landed = victim.hurt(DamageHelper.source(p.level(), ModDamageTypes.FIRE, null, p, p, null), damage);
            p.serverLevel().sendParticles(ParticleTypes.FLAME, victim.getX(), victim.getY(.5), victim.getZ(), 9, .2, .3, .2, .03);
        } finally {
            if (!landed) victim.invulnerableTime = old;
            BUSY.remove();
        }
    }
}
