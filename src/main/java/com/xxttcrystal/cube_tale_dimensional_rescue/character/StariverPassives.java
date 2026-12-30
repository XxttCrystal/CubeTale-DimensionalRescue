package com.xxttcrystal.cube_tale_dimensional_rescue.character;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.xxttcrystal.cube_tale_dimensional_rescue.DimensionalRescue;
import com.xxttcrystal.cube_tale_dimensional_rescue.api.Characters;
import com.xxttcrystal.cube_tale_dimensional_rescue.item.RescueItems;
import com.xxttcrystal.cube_tale_dimensional_rescue.mixin.EquipmentRefreshAccess;
import com.xxttcrystal.cube_tale_dimensional_rescue.spell.RelicSalvo;
import com.xxttcrystal.cube_tale_dimensional_rescue.spell.StariverBlades;
import com.xxttcrystal.cube_tale_dimensional_rescue.spell.StillClarity;
import com.xxttcrystal.cube_tale_dimensional_rescue.spell.ThreefoldRotation;
import com.xxttcrystal.cube_tale_magic_lib.api.attribute.PlayerAttributeModifiers.Entry;
import com.xxttcrystal.cube_tale_magic_lib.api.attribute.PlayerAttributeModifiers;
import com.xxttcrystal.cube_tale_magic_lib.api.damage.DamageClassification;
import com.xxttcrystal.cube_tale_magic_lib.api.damage.PeriodicDamage;
import com.xxttcrystal.cube_tale_magic_lib.api.spell.Spell;
import com.xxttcrystal.cube_tale_magic_lib.api.spell.event.SpellEvent;
import com.xxttcrystal.cube_tale_magic_lib.registry.ModAttributes;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.function.Consumer;
import java.util.function.Supplier;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

public final class StariverPassives {
    /** Shared by the fixed skill slots and the pre-selection preview. */
    public static List<DeferredHolder<Spell, ? extends Spell>> skills() {
        return List.of(ThreefoldRotation.SKILL, RelicSalvo.SKILL, StillClarity.SKILL,
                StariverBlades.DANCE, StariverBlades.COMBO);
    }

    public enum Weapon implements StringRepresentable {
        SPEAR(RescueItems.STORM_SPEAR, List.of(
                new Entry(ModAttributes.get("cooldown_multiplier"), -.15, Operation.ADD_MULTIPLIED_TOTAL),
                new Entry(Attributes.MOVEMENT_SPEED, .25, Operation.ADD_MULTIPLIED_TOTAL),
                new Entry(ModAttributes.get("lightning_power"), .20, Operation.ADD_MULTIPLIED_TOTAL))),
        SWORD(RescueItems.GALE_SWORD, List.of(
                new Entry(ModAttributes.get("chant_time_multiplier"), -.35, Operation.ADD_MULTIPLIED_TOTAL),
                new Entry(ModAttributes.get("spell_power"), .10, Operation.ADD_MULTIPLIED_TOTAL),
                new Entry(ModAttributes.get("wind_power"), .20, Operation.ADD_MULTIPLIED_TOTAL),
                new Entry(ModAttributes.get("armor_penetration"), 4, Operation.ADD_VALUE),
                new Entry(Attributes.ATTACK_SPEED, .15, Operation.ADD_MULTIPLIED_TOTAL))),
        AXE(RescueItems.EARTH_AXE, List.of(
                new Entry(Attributes.ARMOR, 8, Operation.ADD_VALUE),
                new Entry(ModAttributes.get("earth_power"), .20, Operation.ADD_MULTIPLIED_TOTAL),
                new Entry(Attributes.ATTACK_DAMAGE, .20, Operation.ADD_MULTIPLIED_TOTAL),
                new Entry(Attributes.KNOCKBACK_RESISTANCE, 10, Operation.ADD_VALUE)));

        private final DeferredItem<? extends Item> item;
        private final List<Entry> modifiers;
        private final ResourceLocation modifierId;

        Weapon(DeferredItem<? extends Item> item, List<Entry> modifiers) {
            this.item = item;
            this.modifiers = modifiers;
            this.modifierId = DimensionalRescue.id("stariver/" + getSerializedName());
        }

        public String getSerializedName() { return name().toLowerCase(Locale.ROOT); }
        public Weapon next() { return switch (this) { case SPEAR -> SWORD; case SWORD -> AXE; case AXE -> SPEAR; }; }
    }

    private static final long HELD = Long.MAX_VALUE;
    private static final int LINGER_TICKS = 100;
    private static final Codec<Weapon> WEAPON_CODEC = StringRepresentable.fromEnum(Weapon::values);
    private record State(Weapon weapon, Weapon sequence, boolean guard, Map<Weapon, Long> effects) {
        State { effects = Map.copyOf(effects); }
        State guard(boolean value) { return new State(weapon, sequence, value, effects); }
    }
    private static final State INITIAL = new State(Weapon.SPEAR, Weapon.SPEAR, false, Map.of());
    private static final Codec<State> SAVE = RecordCodecBuilder.create(instance -> instance.group(
            WEAPON_CODEC.fieldOf("weapon").forGetter(State::weapon),
            Codec.BOOL.fieldOf("guard").forGetter(State::guard),
            Codec.unboundedMap(WEAPON_CODEC, Codec.LONG).fieldOf("effects").forGetter(State::effects),
            WEAPON_CODEC.optionalFieldOf("sequence").forGetter(state -> Optional.of(state.sequence()))
    ).apply(instance, (weapon, guard, effects, sequence) -> new State(weapon, sequence.orElse(weapon), guard, effects)));
    private static final DeferredRegister<AttachmentType<?>> TYPES = DeferredRegister.create(
            NeoForgeRegistries.Keys.ATTACHMENT_TYPES, DimensionalRescue.MOD_ID);
    private static final Supplier<AttachmentType<State>> STATE = TYPES.register("stariver_passives", () ->
            AttachmentType.builder(() -> INITIAL).serialize(SAVE).copyOnDeath()
                    .sync((owner, recipient) -> owner == recipient, ByteBufCodecs.fromCodec(SAVE)).build());
    private static final Supplier<AttachmentType<List<ItemStack>>> RESERVE = TYPES.register("stariver_reserve", () ->
            AttachmentType.builder(() -> List.<ItemStack>of()).serialize(ItemStack.CODEC.listOf(), list -> !list.isEmpty()).copyOnDeath().build());

    private StariverPassives() {}

    public static boolean isStariver(Player player) { return Characters.selectedId(player).filter(Characters.STARIVER::equals).isPresent(); }
    public static Optional<Weapon> weapon(Player player) { return Optional.ofNullable(player.getExistingDataOrNull(STATE)).map(State::weapon); }
    public static Optional<Weapon> sequenceWeapon(Player player) { return weapon(player); }
    public static boolean guarded(Player player) {
        var state = player.getExistingDataOrNull(STATE);
        return state != null && state.guard();
    }
    public static boolean hasEffect(Player player, Weapon weapon) {
        var state = player.getExistingDataOrNull(STATE);
        return state != null && (com.xxttcrystal.cube_tale_dimensional_rescue.spell.StariverBlades.threeStances(player) || state.effects().getOrDefault(weapon, 0L) > player.level().getGameTime());
    }

    public static void register(IEventBus bus) {
        TYPES.register(bus);
        NeoForge.EVENT_BUS.addListener((SpellEvent.Resolved event) -> {
            if (event.context().resolveCount() == 1 && event.context().caster() instanceof ServerPlayer player
                    && isStariver(player) && !guarded(player)) player.setData(STATE, player.getData(STATE).guard(true));
        });
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, (LivingDamageEvent.Pre event) -> {
            if (event.getEntity() instanceof ServerPlayer player && !DamageClassification.usesForcedDamageRules(event.getSource())
                    && !DamageClassification.usesTrueDamageRules(event.getSource()) && !PeriodicDamage.isPeriodic(player, event.getSource()))
                event.setNewDamage(protect(player, event.getNewDamage()));
        });
        NeoForge.EVENT_BUS.addListener((PlayerTickEvent.Post event) -> {
            if (event.getEntity() instanceof ServerPlayer player && player.hasData(STATE)) expire(player);
        });
    }

    private static float protect(ServerPlayer player, float damage) {
        if (damage <= 0 || !guarded(player)) return damage;
        player.setData(STATE, player.getData(STATE).guard(false));
        return damage * .70F;
    }

    static void enter(ServerPlayer player, boolean firstLoadout) {
        player.setData(STATE, INITIAL);
        if (firstLoadout || existingSlot(player.getInventory(), Weapon.SPEAR) >= 0) equip(player, Weapon.SPEAR);
    }

    static void restore(ServerPlayer player) {
        if (!player.hasData(STATE)) player.setData(STATE, INITIAL);
        expire(player);
        for (var weapon : player.getData(STATE).effects().keySet())
            PlayerAttributeModifiers.apply(player, weapon.modifierId, weapon.modifiers);
    }

    static void leave(ServerPlayer player) {
        com.xxttcrystal.cube_tale_dimensional_rescue.spell.ThreefoldRotation.cancel(player);
        com.xxttcrystal.cube_tale_dimensional_rescue.spell.RelicSalvo.cancel(player);
        com.xxttcrystal.cube_tale_dimensional_rescue.spell.StillClarity.cancel(player);
        com.xxttcrystal.cube_tale_dimensional_rescue.spell.StariverBlades.clear(player);
        for (var weapon : Weapon.values()) PlayerAttributeModifiers.remove(player, weapon.modifierId, weapon.modifiers);
        player.removeData(STATE);
        var reserve = player.getExistingDataOrNull(RESERVE);
        player.removeData(RESERVE);
        if (reserve != null) reserve.forEach(stack -> player.getInventory().placeItemBackInInventory(stack));
    }

    public static void castInSequence(ServerPlayer player, Consumer<Weapon> resolve) {
        if (!isStariver(player)) return;
        Weapon current = player.getData(STATE).weapon();
        switchTo(player, current);
        activateCurrent(player);
        var equipment = (EquipmentRefreshAccess) player;
        equipment.rescue$refreshEquipment();
        resolve.accept(current);
        if (!isStariver(player)) return;
        Weapon next = current.next();
        switchTo(player, next, next);
        equipment.rescue$refreshEquipment();
    }

    public static void switchTo(ServerPlayer player, Weapon target) {
        if (!isStariver(player)) return;
        switchTo(player, target, target);
    }

    public static void castAfterSwitch(ServerPlayer player, Consumer<Weapon> resolve) {
        if (!isStariver(player)) return;
        Weapon next = player.getData(STATE).weapon().next();
        switchTo(player, next);
        activateCurrent(player);
        ((EquipmentRefreshAccess)player).rescue$refreshEquipment();
        resolve.accept(next);
    }

    public static void drawSwordKeepingOffhand(ServerPlayer player) {
        switchTo(player, Weapon.SWORD, Weapon.SWORD, true);
    }

    private static void switchTo(ServerPlayer player, Weapon target, Weapon sequence) {
        switchTo(player, target, sequence, false);
    }

    private static void switchTo(ServerPlayer player, Weapon target, Weapon sequence, boolean keepOffhand) {
        expire(player);
        State state = player.getData(STATE);
        equip(player, target, keepOffhand);
        if (state.weapon() == target && state.sequence() == sequence) return;
        var effects = new EnumMap<Weapon, Long>(Weapon.class);
        effects.putAll(state.effects());
        effects.replace(state.weapon(), HELD, player.level().getGameTime() + LINGER_TICKS);
        effects.computeIfPresent(target, (weapon, until) -> HELD);
        player.setData(STATE, new State(target, sequence, state.guard(), effects));
    }

    public static void activateCurrent(ServerPlayer player) {
        if (!isStariver(player)) return;
        var state = player.getData(STATE);
        var weapon = state.weapon();
        if (state.effects().getOrDefault(weapon, 0L) == HELD) return;
        var effects = new EnumMap<Weapon, Long>(Weapon.class);
        effects.putAll(state.effects());
        effects.put(weapon, HELD);
        PlayerAttributeModifiers.apply(player, weapon.modifierId, weapon.modifiers);
        player.setData(STATE, new State(weapon, state.sequence(), state.guard(), effects));
    }

    public static void refreshStances(ServerPlayer player) {
        for (var weapon : Weapon.values()) {
            if (hasEffect(player, weapon)) PlayerAttributeModifiers.apply(player, weapon.modifierId, weapon.modifiers);
            else PlayerAttributeModifiers.remove(player, weapon.modifierId, weapon.modifiers);
        }
    }

    /** Renew active stance bonuses without changing weapons or recreating a spent guard. */
    public static void renewBonuses(ServerPlayer player) {
        var state = player.getExistingDataOrNull(STATE);
        if (state != null) {
            var effects = new EnumMap<Weapon, Long>(Weapon.class);
            long end = player.level().getGameTime() + LINGER_TICKS;
            state.effects().forEach((weapon, until) -> effects.put(weapon, Math.max(until, end)));
            player.setData(STATE, new State(state.weapon(), state.sequence(), state.guard(), effects));
        }
        com.xxttcrystal.cube_tale_dimensional_rescue.spell.StillClarity.renew(player);
        com.xxttcrystal.cube_tale_dimensional_rescue.spell.StariverBlades.renew(player);
        com.xxttcrystal.cube_tale_dimensional_rescue.spell.RelicSalvo.renew(player);
    }

    private static void expire(ServerPlayer player) {
        if (com.xxttcrystal.cube_tale_dimensional_rescue.medical.Rebirth.sealed(player)) return;
        var state = player.getData(STATE);
        long now = player.level().getGameTime();
        EnumMap<Weapon, Long> remaining = null;
        for (var effect : state.effects().entrySet()) {
            if (effect.getValue() > now) continue;
            var weapon = effect.getKey();
            if (remaining == null) {
                remaining = new EnumMap<>(Weapon.class);
                remaining.putAll(state.effects());
            }
            remaining.remove(weapon);
            if (!com.xxttcrystal.cube_tale_dimensional_rescue.spell.StariverBlades.threeStances(player)) PlayerAttributeModifiers.remove(player, weapon.modifierId, weapon.modifiers);
        }
        if (remaining != null) player.setData(STATE, new State(state.weapon(), state.sequence(), state.guard(), remaining));
    }

    private static int existingSlot(Inventory inventory, Weapon weapon) {
        if (inventory.getSelected().is(weapon.item)) return inventory.selected;
        for (int slot = 0; slot < inventory.items.size(); slot++)
            if (inventory.getItem(slot).is(weapon.item)) return slot;
        return inventory.getItem(Inventory.SLOT_OFFHAND).is(weapon.item) ? Inventory.SLOT_OFFHAND : -1;
    }

    private static void equip(ServerPlayer player, Weapon target) { equip(player,target,false); }

    private static void equip(ServerPlayer player, Weapon target, boolean keepOffhand) {
        var inventory = player.getInventory();
        int slot = existingSlot(inventory, target);
        if (keepOffhand && slot == Inventory.SLOT_OFFHAND) slot = -1;
        var stored = player.getExistingDataOrNull(RESERVE);
        var reserve = new ArrayList<ItemStack>(stored == null ? List.of() : stored);
        if (slot != inventory.selected) {
            var displaced = inventory.getSelected();
            var replacement = reserve.stream().filter(stack -> stack.is(target.item)).findFirst();
            ItemStack equipped;
            if (slot >= 0) {
                equipped = inventory.getItem(slot);
                inventory.setItem(slot, ItemStack.EMPTY);
            } else {
                replacement.ifPresent(reserve::remove);
                equipped = replacement.orElseGet(target.item::toStack);
            }
            inventory.setItem(inventory.selected, equipped);
            if (!displaced.isEmpty()) {
                if (isWeapon(displaced)) reserve.add(displaced);
                else inventory.placeItemBackInInventory(displaced);
            }
        }
        for (int index = 0; index < inventory.getContainerSize(); index++) {
            if (index == inventory.selected || (keepOffhand && index == Inventory.SLOT_OFFHAND)) continue;
            var stack = inventory.getItem(index);
            if (isWeapon(stack) && !stack.is(target.item)) {
                reserve.add(stack);
                inventory.setItem(index, ItemStack.EMPTY);
            }
        }
        if (!reserve.isEmpty()) player.setData(RESERVE, List.copyOf(reserve));
        else if (stored != null) player.removeData(RESERVE);
        inventory.setChanged();
        player.inventoryMenu.broadcastChanges();
    }

    private static boolean isWeapon(ItemStack stack) {
        return stack.is(RescueItems.STORM_SPEAR) || stack.is(RescueItems.GALE_SWORD) || stack.is(RescueItems.EARTH_AXE);
    }
}
