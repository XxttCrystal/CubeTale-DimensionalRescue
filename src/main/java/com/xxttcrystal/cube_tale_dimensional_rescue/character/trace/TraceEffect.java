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
    LIGHT(() -> ModAttributes.get("light_power"), .08),
    SPELL(() -> ModAttributes.get("spell_power"), .05),
    SPELL_MASTERY(() -> ModAttributes.get("spell_power"), .10),
    VITALITY(() -> Attributes.MAX_HEALTH, .15),
    SPEED(() -> Attributes.MOVEMENT_SPEED, .10),
    HEALING(() -> ModAttributes.get("healing_efficiency"), .05),
    MANA(() -> ModAttributes.get("max_mana"), 75),
    BALLISTICS(() -> ModAttributes.get("projectile_damage_bonus"), .20),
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
    PIERCE(() -> ModAttributes.get("armor_penetration"), 4),
    FIRE(() -> ModAttributes.get("fire_power"), .08),
    SPELL_GAIN(() -> ModAttributes.get("spell_power"), .05),
    LIGHT_GAIN(() -> ModAttributes.get("light_power"), .10),
    DARK_GAIN(() -> ModAttributes.get("dark_power"), .10),
    HASTE(() -> Attributes.ATTACK_SPEED, .08),
    DARK(() -> ModAttributes.get("dark_power"), .10),
    EVASION(() -> ModAttributes.get("dodge_chance"), .035),
    DARK_PIERCE(() -> ModAttributes.get("dark_damage_penetration"), .05),
    DARK_MASTERY(() -> ModAttributes.get("dark_damage_penetration"), .15),
    ATTACK_MASTERY(() -> Attributes.ATTACK_DAMAGE, .20),
    SPELL_SURGE(() -> ModAttributes.get("spell_power"), .15),
    SPELL_CODA(() -> ModAttributes.get("spell_power"), .25),
    HEALTH(() -> Attributes.MAX_HEALTH, .05),
    HEALTH_MASTERY(() -> Attributes.MAX_HEALTH, .10),
    CRITICAL(() -> ModAttributes.get("crit_chance"), .05),
    CRITICAL_MASTERY(() -> ModAttributes.get("crit_chance"), .10),
    HEALING_MASTERY(() -> ModAttributes.get("healing_efficiency"), .10),
    RESISTANCE_MASTERY(() -> ModAttributes.get("effect_resistance"), .30);

    private final Supplier<Holder<Attribute>> attribute;
    private final double amount;

    TraceEffect(Supplier<Holder<Attribute>> attribute, double amount) {
        this.attribute = attribute;
        this.amount = amount;
    }

    @Override public String getSerializedName() { return name().toLowerCase(Locale.ROOT); }

    List<PlayerAttributeModifiers.Entry> entries() {
        Operation operation = switch (this) {
            case HEALING, MANA, BALLISTICS, COUNT, PROJECTILE, VELOCITY, PRECISION, FOCUS, PIERCE,
                    FIRE, SPELL_GAIN, LIGHT_GAIN, DARK_GAIN, SPELL_CODA, CRITICAL, CRITICAL_MASTERY,
                    HEALING_MASTERY, RESISTANCE_MASTERY, DARK, EVASION, DARK_PIERCE,
                    DARK_MASTERY, SPELL_SURGE -> Operation.ADD_VALUE;
            default -> Operation.ADD_MULTIPLIED_BASE;
        };
        return List.of(new PlayerAttributeModifiers.Entry(attribute.get(), amount, operation));
    }
}
