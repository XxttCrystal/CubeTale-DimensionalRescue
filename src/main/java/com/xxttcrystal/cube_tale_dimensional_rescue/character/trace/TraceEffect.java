package com.xxttcrystal.cube_tale_dimensional_rescue.character.trace;

import com.xxttcrystal.cube_tale_magic_lib.api.attribute.PlayerAttributeModifiers;
import com.xxttcrystal.cube_tale_magic_lib.registry.ModAttributes;
import java.util.List;
import java.util.Locale;
import java.util.function.Supplier;
import net.combat_roll.api.CombatRoll;
import net.minecraft.core.Holder;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation;
import net.minecraft.world.entity.ai.attributes.Attributes;

/** Named, approved effects. Data packs arrange them without supplying arbitrary attribute operations. */
public enum TraceEffect implements StringRepresentable {
    LIGHTNING(() -> ModAttributes.get("lightning_power"), .08),
    WIND(() -> ModAttributes.get("wind_power"), .08),
    EARTH(() -> ModAttributes.get("earth_power"), .08),
    ATTACK(() -> Attributes.ATTACK_DAMAGE, .10),
    DISTANCE(() -> CombatRoll.Attributes.DISTANCE.entry, .10),
    RECHARGE(() -> CombatRoll.Attributes.RECHARGE.entry, .10),
    COUNT(() -> CombatRoll.Attributes.COUNT.entry, 1),
    POWER(() -> ModAttributes.get("spell_power"), .25),
    PROJECTILE(() -> ModAttributes.get("projectile_damage_bonus"), .10),
    VELOCITY(() -> ModAttributes.get("projectile_velocity_multiplier"), .10),
    PRECISION(() -> ModAttributes.get("crit_chance"), .06),
    FOCUS(() -> ModAttributes.get("crit_chance"), .25),
    PIERCE(() -> ModAttributes.get("armor_penetration"), 4);

    private final Supplier<Holder<Attribute>> attribute;
    private final double amount;

    TraceEffect(Supplier<Holder<Attribute>> attribute, double amount) {
        this.attribute = attribute;
        this.amount = amount;
    }

    @Override public String getSerializedName() { return name().toLowerCase(Locale.ROOT); }

    List<PlayerAttributeModifiers.Entry> entries() {
        Operation operation = switch (this) {
            case COUNT, PROJECTILE, VELOCITY, PRECISION, FOCUS, PIERCE -> Operation.ADD_VALUE;
            default -> Operation.ADD_MULTIPLIED_BASE;
        };
        return List.of(new PlayerAttributeModifiers.Entry(attribute.get(), amount, operation));
    }
}
