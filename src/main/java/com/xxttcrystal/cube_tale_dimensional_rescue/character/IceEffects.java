package com.xxttcrystal.cube_tale_dimensional_rescue.character;

import com.xxttcrystal.cube_tale_dimensional_rescue.DimensionalRescue;
import com.xxttcrystal.cube_tale_magic_lib.api.effect.TimedDebuff;
import com.xxttcrystal.cube_tale_magic_lib.registry.ModAttributes;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class IceEffects {
    private static final double SHIELD_PER_LAYER = .05;
    private static final DeferredRegister<MobEffect> EFFECTS = DeferredRegister.create(Registries.MOB_EFFECT, DimensionalRescue.MOD_ID);
    public static final DeferredHolder<MobEffect, MobEffect> BITE = EFFECTS.register("frostbite", () -> new TimedDebuff(0x568ABA) {
        @Override public boolean shouldApplyEffectTickThisTick(int duration, int amplifier) { return true; }
        @Override public boolean applyEffectTick(LivingEntity target, int amplifier) {
            // Vanilla removes two ticks just before testing the 40-tick pulse outside powder snow.
            if (!target.level().isClientSide && target.canFreeze()) target.setTicksFrozen(target.getTicksRequiredToFreeze() + 2);
            return true;
        }
    });
    public static final DeferredHolder<MobEffect, MobEffect> SHIELD = EFFECTS.register("frost_shield", () ->
            new MobEffect(MobEffectCategory.BENEFICIAL, 0x8ADCF4) {}
                    .addAttributeModifier(ModAttributes.get("final_damage_resistance"), DimensionalRescue.id("frost_shield"),
                            Operation.ADD_VALUE, a -> SHIELD_PER_LAYER * Math.min(3, a+1)));
    public static final DeferredHolder<MobEffect, MobEffect> DEVOUR = EFFECTS.register("frost_devour", () ->
            new MobEffect(MobEffectCategory.HARMFUL, 0x455884) {}
                    .addAttributeModifier(ModAttributes.get("final_damage_resistance"), DimensionalRescue.id("frost_devour"),
                            Operation.ADD_VALUE, a -> -.2)
                    .addAttributeModifier(ModAttributes.get("dodge_chance"), DimensionalRescue.id("frost_devour"),
                            Operation.ADD_VALUE, a -> -.6));
    public static final DeferredHolder<MobEffect, MobEffect> EDGE = EFFECTS.register("frost_edge", () -> boon(true));
    public static final DeferredHolder<MobEffect, MobEffect> PACT = EFFECTS.register("conspiracy", () -> boon(false));

    private static MobEffect boon(boolean edge) {
        var id = DimensionalRescue.id(edge ? "frost_edge" : "conspiracy");
        return new MobEffect(MobEffectCategory.BENEFICIAL, edge ? 0xF7CD54 : 0x81CFE6) {}
                .addAttributeModifier(ModAttributes.get("cooldown_multiplier"), id, Operation.ADD_MULTIPLIED_TOTAL, a -> edge ? -.25 : -.20)
                .addAttributeModifier(Attributes.MOVEMENT_SPEED, id, Operation.ADD_MULTIPLIED_TOTAL, a -> edge ? .35 : .25)
                .addAttributeModifier(ModAttributes.get("final_damage_multiplier"), id, Operation.ADD_MULTIPLIED_TOTAL, a -> edge ? .30 : .45)
                .addAttributeModifier(ModAttributes.get(edge ? "final_damage_resistance" : "final_damage_penetration"), id,
                        Operation.ADD_VALUE, a -> edge ? .25 : .20)
                .addAttributeModifier(ModAttributes.get("effect_resistance"), id, Operation.ADD_VALUE, a -> 1);
    }

    // Remote observers receive the attribute modifiers, not the owner's private effect list.
    public static int visibleShields(LivingEntity actor) {
        var resistance = actor.getAttribute(ModAttributes.get("final_damage_resistance"));
        var shield = resistance == null ? null : resistance.getModifier(SHIELD.getId());
        return shield == null ? 0 : Math.clamp((int) Math.round(shield.amount() / SHIELD_PER_LAYER), 0, 3);
    }

    public static boolean visibleBoon(LivingEntity actor, boolean edge) {
        var speed = actor.getAttribute(Attributes.MOVEMENT_SPEED);
        return speed != null && speed.getModifier(edge ? EDGE.getId() : PACT.getId()) != null;
    }

    private IceEffects() {}
    static void register(IEventBus bus) { EFFECTS.register(bus); }
}
