package com.xxttcrystal.cube_tale_dimensional_rescue.api;

import com.xxttcrystal.cube_tale_dimensional_rescue.DimensionalRescue;
import com.xxttcrystal.cube_tale_dimensional_rescue.character.CharacterSelection;
import com.xxttcrystal.cube_tale_dimensional_rescue.character.BlackDragonBoss;
import com.xxttcrystal.cube_tale_dimensional_rescue.item.RescueItems;
import com.xxttcrystal.cube_tale_magic_lib.api.attribute.PlayerAttributeModifiers.Entry;
import com.xxttcrystal.cube_tale_magic_lib.registry.ModAttributes;
import com.xxttcrystal.cube_tale_magic_lib.registry.Spells;
import java.util.List;
import java.util.Optional;
import net.combat_roll.api.CombatRoll;
import net.minecraft.network.chat.Component;
import net.minecraft.core.Registry;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class Characters {
    public static final int MAX_ENTRIES = 4096;
    public static final ResourceKey<Registry<CharacterDefinition>> KEY = ResourceKey.createRegistryKey(DimensionalRescue.id("character"));
    public static final ResourceLocation EMPTY = DimensionalRescue.id("empty");
    public static final ResourceLocation ICE = DimensionalRescue.id("ice_emoji");
    public static final ResourceLocation WHITE_MAGE = DimensionalRescue.id("white_mage");
    public static final ResourceLocation STARIVER = DimensionalRescue.id("stariver");
    public static final ResourceLocation MAOFEI = DimensionalRescue.id("maofei");
    public static final ResourceLocation ONE36 = DimensionalRescue.id("136");
    public static final ResourceLocation LANMAO = DimensionalRescue.id("lanmao");
    public static final ResourceLocation FUN = DimensionalRescue.id("fun10156");
    public static final ResourceLocation BINGTANG = DimensionalRescue.id("bingtang");
    private static final DeferredRegister<CharacterDefinition> DEFINITIONS = DeferredRegister.create(KEY, DimensionalRescue.MOD_ID);
    public static final Registry<CharacterDefinition> REGISTRY = DEFINITIONS.makeRegistry(builder -> builder.sync(true));

    private Characters() {}

    public static Optional<ResourceLocation> selectedId(Player player) { return CharacterSelection.selectedId(player); }
    public static Optional<CharacterDefinition> selected(Player player) { return selectedId(player).map(REGISTRY::get); }

    public static void register(IEventBus bus) {
        DEFINITIONS.register(EMPTY.getPath(), () -> new CharacterDefinition(
                Component.translatable("character.cube_tale_dimensional_rescue.empty.name"),
                Component.translatable("character.cube_tale_dimensional_rescue.empty.description"),
                null, List.of(), List.of(), List.of()));
        DEFINITIONS.register(ICE.getPath(), () -> new CharacterDefinition(
                Component.translatable("character.cube_tale_dimensional_rescue.ice_emoji.name"),
                Component.translatable("character.cube_tale_dimensional_rescue.ice_emoji.description"),
                null, List.of(RescueItems.SILVER_ASH.toStack()), List.of(),
                com.xxttcrystal.cube_tale_dimensional_rescue.character.IcePassives.modifiers()));
        DEFINITIONS.register(WHITE_MAGE.getPath(), () -> new CharacterDefinition(
                Component.translatable("character.cube_tale_dimensional_rescue.white_mage.name"),
                Component.translatable("character.cube_tale_dimensional_rescue.white_mage.description"),
                DimensionalRescue.id("gui/white_mage"),
                List.of(RescueItems.EMPRESS_STYX.toStack(), RescueItems.FANG_KNIFE.toStack()), List.of(),
                com.xxttcrystal.cube_tale_dimensional_rescue.white.WhiteMage.modifiers()));
        DEFINITIONS.register(STARIVER.getPath(), () -> new CharacterDefinition(
                Component.translatable("character.cube_tale_dimensional_rescue.stariver.name"),
                Component.translatable("character.cube_tale_dimensional_rescue.stariver.description"),
                null, List.of(new ItemStack(RescueItems.STORM_SPEAR.get())), List.of(), List.of(
                        new Entry(Attributes.ATTACK_SPEED, 0.15, Operation.ADD_MULTIPLIED_TOTAL),
                        new Entry(ModAttributes.get("max_mana"), 135, Operation.ADD_VALUE),
                        new Entry(ModAttributes.get("magic_damage_resistance"), 0.20, Operation.ADD_VALUE),
                        new Entry(ModAttributes.get("armor_penetration"), 4, Operation.ADD_VALUE),
                        new Entry(ModAttributes.get("dodge_chance"), 0.15, Operation.ADD_VALUE),
                        new Entry(CombatRoll.Attributes.COUNT.entry, 1, Operation.ADD_VALUE),
                        new Entry(ModAttributes.get("fire_power"), -1, Operation.ADD_MULTIPLIED_TOTAL),
                        new Entry(ModAttributes.get("dark_power"), -1, Operation.ADD_MULTIPLIED_TOTAL),
                        new Entry(ModAttributes.get("water_power"), -1, Operation.ADD_MULTIPLIED_TOTAL),
                        new Entry(ModAttributes.get("light_power"), -1, Operation.ADD_MULTIPLIED_TOTAL)
                )));
        DEFINITIONS.register(MAOFEI.getPath(), () -> new CharacterDefinition(
                Component.translatable("character.cube_tale_dimensional_rescue.maofei.name"),
                Component.translatable("character.cube_tale_dimensional_rescue.maofei.description"),
                ResourceLocation.withDefaultNamespace("item/fire_charge"),
                List.of(RescueItems.MAOFEI_BLADE.toStack()), List.of(),
                com.xxttcrystal.cube_tale_dimensional_rescue.character.Maofei.modifiers()));
        DEFINITIONS.register(FUN.getPath(), () -> new CharacterDefinition(
                Component.translatable("character.cube_tale_dimensional_rescue.fun10156.name"),
                Component.translatable("character.cube_tale_dimensional_rescue.fun10156.description"),
                DimensionalRescue.id("gui/fun10156"), List.of(RescueItems.ECLIPSE_SCYTHE.toStack()), List.of(),
                com.xxttcrystal.cube_tale_dimensional_rescue.fun.Fun10156.modifiers()));
        DEFINITIONS.register(LANMAO.getPath(), () -> new CharacterDefinition(
                Component.translatable("character.cube_tale_dimensional_rescue.lanmao.name"),
                Component.translatable("character.cube_tale_dimensional_rescue.lanmao.description"),
                DimensionalRescue.id("gui/lanmao"),
                List.of(RescueItems.LIUFENG.toStack()), List.of(),
                com.xxttcrystal.cube_tale_dimensional_rescue.lanmao.Lanmao.modifiers()));
        DEFINITIONS.register(BINGTANG.getPath(), () -> new CharacterDefinition(
                Component.translatable("character.cube_tale_dimensional_rescue.bingtang.name"),
                Component.translatable("character.cube_tale_dimensional_rescue.bingtang.description"),
                DimensionalRescue.id("gui/bingtang"),
                List.of(RescueItems.HORMONE_INJECTOR.toStack(), RescueItems.ABYSSAL_CIRCULAR_SAW.toStack()), List.of(),
                com.xxttcrystal.cube_tale_dimensional_rescue.character.Bingtang.modifiers()));
        DEFINITIONS.register(ONE36.getPath(), () -> new CharacterDefinition(
                Component.translatable("character.cube_tale_dimensional_rescue.136.name"),
                Component.translatable("character.cube_tale_dimensional_rescue.136.description"),
                DimensionalRescue.id("gui/136"), List.of(RescueItems.BURIAL.toStack()), List.of(), List.of()));
        DEFINITIONS.register(BlackDragonBoss.ID.getPath(), () -> new CharacterDefinition(
                Component.translatable("character.cube_tale_dimensional_rescue.black_dragon_boss.name"),
                Component.translatable("character.cube_tale_dimensional_rescue.black_dragon_boss.description"),
                null, List.of(
                        new ItemStack(RescueItems.DRAGON_GOD_SWORD.get()),
                        new ItemStack(RescueItems.DRAGON_GOD_HELMET.get()),
                        new ItemStack(RescueItems.DRAGON_GOD_CHESTPLATE.get()),
                        new ItemStack(RescueItems.DRAGON_GOD_LEGGINGS.get()),
                        new ItemStack(RescueItems.DRAGON_GOD_BOOTS.get())
                ), List.of(), List.of(
                        new Entry(Attributes.MAX_HEALTH, 330, Operation.ADD_VALUE),
                        new Entry(Attributes.ATTACK_DAMAGE, 1, Operation.ADD_VALUE)
                ), eligibility -> false));
        DEFINITIONS.register(bus);
        bus.addListener(Characters::validate);
    }

    private static void validate(FMLCommonSetupEvent event) {
        event.enqueueWork(() -> {
            if (REGISTRY.size() > MAX_ENTRIES) throw new IllegalStateException("Character registry exceeds " + MAX_ENTRIES);
            REGISTRY.entrySet().forEach(entry -> {
                for (CharacterDefinition.StartingSpell starting : entry.getValue().startingSpells()) {
                    var spell = Spells.REGISTRY.get(starting.id());
                    if (spell == null || starting.level() < spell.properties().level() || starting.level() > spell.properties().maxLevel())
                        throw new IllegalStateException("Invalid starting spell in " + entry.getKey().location() + ": " + starting);
                }
            });
        });
    }
}
