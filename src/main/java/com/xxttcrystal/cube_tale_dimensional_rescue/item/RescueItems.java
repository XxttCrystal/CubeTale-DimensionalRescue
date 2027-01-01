package com.xxttcrystal.cube_tale_dimensional_rescue.item;

import com.xxttcrystal.cube_tale_dimensional_rescue.DimensionalRescue;
import com.xxttcrystal.cube_tale_dimensional_rescue.character.BlackDragonBoss;
import com.xxttcrystal.cube_tale_dimensional_rescue.character.Maofei;
import com.xxttcrystal.cube_tale_dimensional_rescue.fun.Fun10156;
import com.xxttcrystal.cube_tale_dimensional_rescue.fun.ScytheWave;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.level.Level;
import com.xxttcrystal.cube_tale_magic_lib.registry.ModAttributes;
import java.util.EnumMap;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.Util;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.EquipmentSlotGroup;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.AxeItem;
import com.xxttcrystal.cube_tale_magic_lib.api.weapon.SpearItem;
import net.minecraft.world.item.ArmorMaterial;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.SwordItem;
import net.minecraft.world.item.Tiers;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.minecraft.world.item.crafting.Ingredient;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;
import org.jetbrains.annotations.Nullable;

/**
 * Dragon God Sword and Dragon God Armor set for Dimensional Rescue.
 * <ul>
 *   <li>Sword: Netherite Sword stats (Tier NETHERITE, +3 base bonus -> 8 attack damage, -2.4 attack speed, unbreakable, fire-resistant).</li>
 *   <li>Armor: Netherite Armor base stats (defense 3/8/6/3, toughness +3, knockback resistance +0.1, multiplier 37, fire-resistant)
 *       plus +3% Dark Element Resistance (ADD_VALUE 0.03) and +5% Armor Toughness (ADD_MULTIPLIED_BASE 0.05) per piece.</li>
 * </ul>
 */
public final class RescueItems {
    private static final DeferredRegister<ArmorMaterial> ARMOR_MATERIALS =
            DeferredRegister.create(Registries.ARMOR_MATERIAL, DimensionalRescue.MOD_ID);
    public static final DeferredRegister.Items ITEMS =
            DeferredRegister.createItems(DimensionalRescue.MOD_ID);
    public static final DeferredItem<Item> HORMONE_INJECTOR = ITEMS.register("hormone_injector",
            () -> new Item(weaponProperties().stacksTo(1).rarity(Rarity.EPIC)) {
                @Override public boolean canAttackBlock(net.minecraft.world.level.block.state.BlockState state,
                        net.minecraft.world.level.Level level, net.minecraft.core.BlockPos pos, Player player) { return false; }
                @Override public boolean onLeftClickEntity(ItemStack stack, Player player, Entity entity) { return true; }
                @Override public boolean supportsEnchantment(ItemStack stack,
                        Holder<net.minecraft.world.item.enchantment.Enchantment> enchantment) { return false; }
            });
    public static final DeferredItem<SwordItem> ABYSSAL_CIRCULAR_SAW = ITEMS.register("abyssal_circular_saw",
            () -> new SwordItem(Tiers.IRON, weapon(8, 1.2, Attributes.ENTITY_INTERACTION_RANGE, .5,
                    AttributeModifier.Operation.ADD_VALUE).rarity(Rarity.EPIC)));
    public static final DeferredItem<EmpressBow> EMPRESS_STYX = ITEMS.register("empress_styx", EmpressBow::new);
    public static final DeferredItem<Item> LIUFENG = ITEMS.register("liufeng",
            () -> new com.xxttcrystal.cube_tale_dimensional_rescue.lanmao.Liufeng());
    public static final DeferredItem<SwordItem> MAOFEI_BLADE = ITEMS.register("maofei_blade",
            () -> new SwordItem(Tiers.IRON, weaponProperties()
                    .attributes(SwordItem.createAttributes(Tiers.IRON, 4, -2.4F))) {
                @Override public net.minecraft.world.InteractionResultHolder<ItemStack> use(Level level, Player player,
                        net.minecraft.world.InteractionHand hand) {
                    var stack = player.getItemInHand(hand);
                    if (hand != net.minecraft.world.InteractionHand.MAIN_HAND || !Maofei.owner(player))
                        return net.minecraft.world.InteractionResultHolder.pass(stack);
                    if (player instanceof net.minecraft.server.level.ServerPlayer p && !Maofei.toggle(p))
                        return net.minecraft.world.InteractionResultHolder.fail(stack);
                    return net.minecraft.world.InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
                }

                @Override public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
                    lines.add(Component.translatable("item.cube_tale_dimensional_rescue.maofei_blade.use").withStyle(ChatFormatting.GOLD));
                }
            });
    public static final DeferredItem<SwordItem> ECLIPSE_SCYTHE = ITEMS.register("eclipse_scythe",
            () -> new SwordItem(Tiers.IRON, weapon(10, 1.1, null, 0, AttributeModifier.Operation.ADD_VALUE)) {
                @Override public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
                    var stack = player.getItemInHand(hand);
                    if (hand != InteractionHand.MAIN_HAND || !Fun10156.owner(player))
                        return InteractionResultHolder.pass(stack);
                    if (player instanceof ServerPlayer owner && !ScytheWave.fire(owner, 1, 20, .5f, 1.2f))
                        return InteractionResultHolder.fail(stack);
                    return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
                }

                @Override public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
                    lines.add(Component.translatable(getDescriptionId() + ".wave").withStyle(ChatFormatting.AQUA));
                    lines.add(Component.translatable(getDescriptionId() + ".pierce").withStyle(ChatFormatting.DARK_AQUA));
                    lines.add(Component.translatable(getDescriptionId() + ".ghost").withStyle(ChatFormatting.LIGHT_PURPLE));
                }
            });
    public static final DeferredItem<SwordItem> FANG_KNIFE = ITEMS.register("fang_knife",
            () -> new SwordItem(Tiers.IRON, weaponProperties()
                    .attributes(SwordItem.createAttributes(Tiers.IRON, 3, -2.4F))));
    private static final DeferredRegister<CreativeModeTab> TABS =
            DeferredRegister.create(Registries.CREATIVE_MODE_TAB, DimensionalRescue.MOD_ID);

    private static final ResourceLocation ROAR_LAYER_1 =
            DimensionalRescue.id("textures/models/armor/dragon_god_roar_layer_1.png");
    private static final ResourceLocation ROAR_LAYER_2 =
            DimensionalRescue.id("textures/models/armor/dragon_god_roar_layer_2.png");

    public static final DeferredHolder<ArmorMaterial, ArmorMaterial> DRAGON_GOD_MATERIAL =
            ARMOR_MATERIALS.register("dragon_god", () -> new ArmorMaterial(
                    Util.make(new EnumMap<>(ArmorItem.Type.class), map -> {
                        map.put(ArmorItem.Type.BOOTS, 3);
                        map.put(ArmorItem.Type.LEGGINGS, 6);
                        map.put(ArmorItem.Type.CHESTPLATE, 8);
                        map.put(ArmorItem.Type.HELMET, 3);
                        map.put(ArmorItem.Type.BODY, 11);
                    }),
                    15,
                    SoundEvents.ARMOR_EQUIP_NETHERITE,
                    () -> Ingredient.of(Items.NETHERITE_INGOT),
                    List.of(new ArmorMaterial.Layer(DimensionalRescue.id("dragon_god"))),
                    3.0F,
                    0.1F
            ));

    public static final DeferredItem<SwordItem> DRAGON_GOD_SWORD = ITEMS.register("dragon_god_sword",
            () -> new SwordItem(Tiers.NETHERITE, weaponProperties()
                    .fireResistant()
                    .rarity(Rarity.EPIC)
                    .attributes(SwordItem.createAttributes(Tiers.NETHERITE, 3, -2.4F))));

    public static final DeferredItem<SpearItem> STORM_SPEAR = ITEMS.register("storm_spear", () ->
            new SpearItem(SpearItem.Material.IRON, weapon(6.5, 1.4, ModAttributes.get("armor_penetration"), 1, AttributeModifier.Operation.ADD_VALUE)));
    public static final DeferredItem<SwordItem> GALE_SWORD = ITEMS.register("gale_sword", () ->
            new SwordItem(Tiers.IRON, weapon(7.5, 1.6, Attributes.MOVEMENT_SPEED, 0.025, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL)));
    public static final DeferredItem<AxeItem> BURIAL = ITEMS.register("burial", () ->
            new AxeItem(Tiers.NETHERITE, new Item.Properties().fireResistant()
                    .attributes(AxeItem.createAttributes(Tiers.NETHERITE, 5.0F, -3.0F))));
    public static final DeferredItem<AxeItem> EARTH_AXE = ITEMS.register("earth_axe", () ->
            new AxeItem(Tiers.IRON, weapon(9, 1.1, null, 0, AttributeModifier.Operation.ADD_VALUE)));

    static Item.Properties weaponProperties() {
        return new Item.Properties().component(net.minecraft.core.component.DataComponents.UNBREAKABLE,
                new net.minecraft.world.item.component.Unbreakable(true));
    }

    private static Item.Properties weapon(double damage, double speed, @Nullable Holder<net.minecraft.world.entity.ai.attributes.Attribute> bonus,
                                          double amount, AttributeModifier.Operation operation) {
        var stats = ItemAttributeModifiers.builder();
        stats.add(Attributes.ATTACK_DAMAGE, new AttributeModifier(Item.BASE_ATTACK_DAMAGE_ID, damage - 1, AttributeModifier.Operation.ADD_VALUE), EquipmentSlotGroup.MAINHAND);
        stats.add(Attributes.ATTACK_SPEED, new AttributeModifier(Item.BASE_ATTACK_SPEED_ID, speed - 4, AttributeModifier.Operation.ADD_VALUE), EquipmentSlotGroup.MAINHAND);
        if (bonus != null) stats.add(bonus, new AttributeModifier(DimensionalRescue.id(bonus == Attributes.ENTITY_INTERACTION_RANGE ? "saw_reach" : "stariver_weapon_bonus"), amount, operation), EquipmentSlotGroup.MAINHAND);
        return weaponProperties().durability(Tiers.IRON.getUses()).attributes(stats.build());
    }

    public static final DeferredItem<SwordItem> SILVER_ASH = ITEMS.register("silver_ash", () ->
            new SwordItem(Tiers.IRON, weapon(7.5, 1.8, null, 0, AttributeModifier.Operation.ADD_VALUE)
                    .rarity(Rarity.EPIC)) {
                @Override public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
                    lines.add(Component.translatable(getDescriptionId() + ".freeze").withStyle(ChatFormatting.AQUA));
                }
            });

    public static final DeferredItem<Item> FROST_TOTEM = ITEMS.register("frost_totem",
            () -> new Item(new Item.Properties().stacksTo(1).rarity(Rarity.EPIC)) {
                @Override public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
                    var key = getDescriptionId();
                    lines.add(Component.translatable(key + ".inventory").withStyle(ChatFormatting.GOLD));
                    lines.add(Component.translatable(key + ".rescue").withStyle(ChatFormatting.AQUA));
                    lines.add(Component.translatable(key + ".cost").withStyle(ChatFormatting.GRAY));
                    lines.add(Component.translatable(key + ".counter").withStyle(ChatFormatting.GRAY));
                }
            });
    public static final DeferredItem<BlackDragonTransformer> BLACK_DRAGON_TRANSFORMER = ITEMS.register(
            "black_dragon_transformer", () -> new BlackDragonTransformer(new Item.Properties().stacksTo(1).rarity(Rarity.EPIC)));
    public static final DeferredHolder<CreativeModeTab, CreativeModeTab> FIELD_CONTROL = TABS.register("field_control", () ->
            CreativeModeTab.builder().title(Component.translatable("tab.cube_tale_dimensional_rescue.field_control"))
                    .icon(BLACK_DRAGON_TRANSFORMER::toStack)
                    .displayItems((parameters, output) -> output.accept(BLACK_DRAGON_TRANSFORMER.get())).build());

    public static final DeferredItem<DragonGodArmorItem> DRAGON_GOD_HELMET = registerArmor("dragon_god_helmet", ArmorItem.Type.HELMET);
    public static final DeferredItem<DragonGodArmorItem> DRAGON_GOD_CHESTPLATE = registerArmor("dragon_god_chestplate", ArmorItem.Type.CHESTPLATE);
    public static final DeferredItem<DragonGodArmorItem> DRAGON_GOD_LEGGINGS = registerArmor("dragon_god_leggings", ArmorItem.Type.LEGGINGS);
    public static final DeferredItem<DragonGodArmorItem> DRAGON_GOD_BOOTS = registerArmor("dragon_god_boots", ArmorItem.Type.BOOTS);

    public static final DeferredHolder<CreativeModeTab, CreativeModeTab> TAB = TABS.register("dimensional_rescue", () ->
            CreativeModeTab.builder()
                    .title(Component.translatable("itemGroup.cube_tale_dimensional_rescue.dimensional_rescue"))
                    .icon(() -> new ItemStack(DRAGON_GOD_SWORD.get()))
                    .displayItems((parameters, output) -> {
                        output.accept(HORMONE_INJECTOR.get());
                        output.accept(ABYSSAL_CIRCULAR_SAW.get());
                        output.accept(STORM_SPEAR.get());
                        output.accept(GALE_SWORD.get());
                        output.accept(EARTH_AXE.get());
                        output.accept(SILVER_ASH.get());
                        output.accept(FROST_TOTEM.get());
                        output.accept(DRAGON_GOD_SWORD.get());
                        output.accept(EMPRESS_STYX.get());
                        output.accept(FANG_KNIFE.get());
                        output.accept(ECLIPSE_SCYTHE.get());
                        output.accept(MAOFEI_BLADE.get());
                        output.accept(LIUFENG.get());
                        output.accept(BURIAL.get());
                        output.accept(DRAGON_GOD_HELMET.get());
                        output.accept(DRAGON_GOD_CHESTPLATE.get());
                        output.accept(DRAGON_GOD_LEGGINGS.get());
                        output.accept(DRAGON_GOD_BOOTS.get());
                    })
                    .build());

    private RescueItems() {}

    private static DeferredItem<DragonGodArmorItem> registerArmor(String name, ArmorItem.Type type) {
        return ITEMS.register(name, () -> new DragonGodArmorItem(DRAGON_GOD_MATERIAL, type,
                new Item.Properties()
                        .fireResistant()
                        .rarity(Rarity.EPIC)
                        .durability(type.getDurability(37))));
    }

    public static void register(IEventBus bus) {
        EmpressBow.register(bus);
        ARMOR_MATERIALS.register(bus);
        ITEMS.register(bus);
        TABS.register(bus);
        bus.addListener(net.neoforged.bus.api.EventPriority.LOW, (net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent event) -> {
            if (event.getTabKey()==net.minecraft.world.item.CreativeModeTabs.COMBAT)
                com.xxttcrystal.cube_tale_magic_lib.item.Spears.insertCombatSpear(event,STORM_SPEAR.get());
        });
    }

    public static boolean isRoarActive(@Nullable Entity entity) {
        return entity instanceof Player player && (BlackDragonBoss.hasRoarAura(player) || BlackDragonBoss.hasRoar(player));
    }

    public static final class DragonGodArmorItem extends ArmorItem {
        private final java.util.function.Supplier<ItemAttributeModifiers> dragonModifiers;

        public DragonGodArmorItem(Holder<ArmorMaterial> material, Type type, Properties properties) {
            super(material, type, properties);
            this.dragonModifiers = com.google.common.base.Suppliers.memoize(() -> {
                ArmorMaterial mat = material.value();
                EquipmentSlotGroup slotGroup = EquipmentSlotGroup.bySlot(type.getSlot());
                ResourceLocation vanillaId = ResourceLocation.withDefaultNamespace("armor." + type.getName());
                ResourceLocation bonusId = DimensionalRescue.id("dragon_god_" + type.getName());

                ItemAttributeModifiers.Builder builder = ItemAttributeModifiers.builder();
                builder.add(Attributes.ARMOR,
                        new AttributeModifier(vanillaId, mat.getDefense(type), AttributeModifier.Operation.ADD_VALUE),
                        slotGroup);
                builder.add(Attributes.ARMOR_TOUGHNESS,
                        new AttributeModifier(vanillaId, mat.toughness(), AttributeModifier.Operation.ADD_VALUE),
                        slotGroup);
                if (mat.knockbackResistance() > 0.0F) {
                    builder.add(Attributes.KNOCKBACK_RESISTANCE,
                            new AttributeModifier(vanillaId, mat.knockbackResistance(), AttributeModifier.Operation.ADD_VALUE),
                            slotGroup);
                }
                // +5% Armor Toughness (multiplicative base) & +3% Dark Element Resistance per piece
                builder.add(Attributes.ARMOR_TOUGHNESS,
                        new AttributeModifier(bonusId.withSuffix("_toughness"), 0.05, AttributeModifier.Operation.ADD_MULTIPLIED_BASE),
                        slotGroup);
                builder.add(ModAttributes.get("dark_damage_resistance"),
                        new AttributeModifier(bonusId.withSuffix("_dark_res"), 0.03, AttributeModifier.Operation.ADD_VALUE),
                        slotGroup);
                return builder.build();
            });
        }

        @Override
        public ItemAttributeModifiers getDefaultAttributeModifiers() {
            return this.dragonModifiers.get();
        }

        @Override
        public @Nullable ResourceLocation getArmorTexture(ItemStack stack, Entity entity, EquipmentSlot slot,
                                                          ArmorMaterial.Layer layer, boolean innerModel) {
            if (isRoarActive(entity)) {
                return innerModel ? ROAR_LAYER_2 : ROAR_LAYER_1;
            }
            return null;
        }
    }
}
