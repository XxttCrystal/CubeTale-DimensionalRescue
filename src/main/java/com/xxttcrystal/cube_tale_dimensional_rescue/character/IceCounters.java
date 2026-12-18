package com.xxttcrystal.cube_tale_dimensional_rescue.character;

import com.xxttcrystal.cube_tale_dimensional_rescue.DimensionalRescue;
import com.xxttcrystal.cube_tale_magic_lib.registry.ModAttributes;
import net.combat_roll.api.CombatRoll;
import net.minecraft.core.Holder;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;

/** One transient inverse per harmful effect modifier. Never compensate equipment or the character's own curse. */
public final class IceCounters {
    private IceCounters() {}

    public static ResourceLocation id(ResourceLocation source) {
        return DimensionalRescue.id("ice_counter/" + source.getNamespace() + "/" + source.getPath());
    }

    private static boolean slows(Holder<Attribute> attr, double amount) {
        var attribute = attr.value();
        if (amount > 0) return attribute == ModAttributes.get("chant_time_multiplier").value()
                || attribute == ModAttributes.get("cooldown_multiplier").value();
        return amount < 0 && (attribute == CombatRoll.Attributes.RECHARGE.entry.value()
                || attribute == Attributes.MINING_EFFICIENCY.value() || attribute == Attributes.MOVEMENT_EFFICIENCY.value()
                || attribute == ModAttributes.get("projectile_velocity_multiplier").value()
                || attr.unwrapKey().map(key -> key.location().getPath().contains("speed")).orElse(false));
    }

    public static void refresh(ServerPlayer player) {
        refresh(player, IcePassives.active(player));
    }

    public static void tick(ServerPlayer player) {
        if (!player.getActiveEffects().isEmpty() && IcePassives.active(player)) refresh(player, true);
    }

    private static void refresh(ServerPlayer player, boolean enabled) {
        for (var effect : player.getActiveEffects()) reconcile(player, effect, enabled);
    }

    public static void applied(ServerPlayer player, MobEffectInstance effect) {
        if (effect.getEffect().is(IceEffects.PACT)) refresh(player);
        else if (IcePassives.active(player)) reconcile(player, effect, true);
    }

    public static void removed(ServerPlayer player, MobEffectInstance effect) {
        // removeAllEffects calls onEffectRemoved before deleting the entry from the active map.
        if (effect.getEffect().is(IceEffects.PACT)) refresh(player, IcePassives.owner(player));
        else reconcile(player, effect, false);
    }

    public static void guardEffect(com.xxttcrystal.cube_tale_dimensional_rescue.ice.FrostGuard guard,
                                   MobEffectInstance effect, boolean present) {
        reconcile(guard, effect, present);
    }

    private static void reconcile(net.minecraft.world.entity.LivingEntity player, MobEffectInstance effect, boolean enabled) {
        var type = effect.getEffect().value();
        if (type.getCategory() != MobEffectCategory.HARMFUL) return;
        type.createModifiers(effect.getAmplifier(), (attr, template) -> {
            var instance = player.getAttribute(attr);
            if (instance == null) return;
            // Ramp effects rewrite their live modifier after their template has been installed.
            var source = instance.getModifier(template.id());
            var key = id(template.id());
            var current = instance.getModifier(key);
            if (!enabled || source == null || !slows(attr, source.amount())) {
                if (current != null) instance.removeModifier(key);
                return;
            }
            double inverse = switch (source.operation()) {
                case ADD_VALUE, ADD_MULTIPLIED_BASE -> -source.amount();
                // The zero marker tells IceMultiplierMixin to skip just this non-invertible factor.
                case ADD_MULTIPLIED_TOTAL -> source.amount() == -1 ? 0 : 1 / (1 + source.amount()) - 1;
            };
            if (current != null && current.operation() == source.operation() && current.amount() == inverse) return;
            if (current != null) instance.removeModifier(key);
            instance.addTransientModifier(new AttributeModifier(key, inverse, source.operation()));
        });
    }
}
