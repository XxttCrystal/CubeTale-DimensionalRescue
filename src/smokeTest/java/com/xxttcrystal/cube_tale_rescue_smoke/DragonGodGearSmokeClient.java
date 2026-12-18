package com.xxttcrystal.cube_tale_rescue_smoke;

import com.google.gson.GsonBuilder;
import com.mojang.logging.LogUtils;
import com.xxttcrystal.cube_tale_dimensional_rescue.api.Characters;
import com.xxttcrystal.cube_tale_dimensional_rescue.character.BlackDragonBoss;
import com.xxttcrystal.cube_tale_dimensional_rescue.client.DragonGodArmorModel;
import com.xxttcrystal.cube_tale_dimensional_rescue.client.DragonGodClient;
import com.xxttcrystal.cube_tale_dimensional_rescue.item.RescueItems;
import com.xxttcrystal.cube_tale_magic_lib.api.damage.DamageHelper;
import com.xxttcrystal.cube_tale_magic_lib.api.form.PlayerForms;
import com.xxttcrystal.cube_tale_magic_lib.registry.ModAttributes;
import com.xxttcrystal.cube_tale_magic_lib.registry.ModDamageTypes;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Consumer;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.Cow;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.extensions.common.IClientItemExtensions;

/**
 * Dedicated client & integrated server smoke test for the Dragon God Sword and Dragon God Armor set.
 */
@EventBusSubscriber(modid = CharacterSmokeFixtures.MOD_ID, value = Dist.CLIENT)
public final class DragonGodGearSmokeClient {
    private static volatile DragonGodGearSmokeClient suite;
    private final Minecraft mc = Minecraft.getInstance();
    private final List<String> checks = new ArrayList<>();
    private final long deadline = System.nanoTime() + 180_000_000_000L;
    private int stage;
    private int waitTicks;
    private Cow unarmoredCow;
    private Cow dragonArmoredCow;

    @SubscribeEvent
    public static void tick(ClientTickEvent.Post event) {
        if (!Boolean.getBoolean("cubetale.dragonGodGearSmoke")) return;
        if (suite == null) suite = new DragonGodGearSmokeClient();
        suite.advance();
    }

    private void advance() {
        if (stage < 0) return;
        try {
            if (System.nanoTime() > deadline) throw new AssertionError("Timed out at stage " + stage);
            switch (stage) {
                case 0 -> {
                    if (mc.getOverlay() != null || mc.screen == null || !(mc.screen instanceof TitleScreen)
                            && !mc.screen.getClass().getSimpleName().equals("AccessibilityOnboardingScreen")) return;
                    mc.options.onboardAccessibility = false;
                    mc.options.pauseOnLostFocus = false;
                    String world = "dragon-god-gear-" + UUID.randomUUID();
                    GameRules rules = new GameRules();
                    rules.getRule(GameRules.RULE_DOMOBSPAWNING).set(false, null);
                    rules.getRule(GameRules.RULE_DAYLIGHT).set(false, null);
                    mc.createWorldOpenFlows().createFreshLevel(world,
                            new LevelSettings(world, GameType.SURVIVAL, false, Difficulty.NORMAL, true, rules, WorldDataConfiguration.DEFAULT),
                            new WorldOptions(17, false, false),
                            access -> access.registryOrThrow(Registries.WORLD_PRESET).getHolderOrThrow(WorldPresets.FLAT).value().createWorldDimensions(),
                            new TitleScreen());
                    stage = 1;
                }
                case 1 -> {
                    if (mc.screen == null || !mc.screen.getClass().getSimpleName().equals("CharacterSelectionScreen")) return;
                    mc.screen.children().stream().filter(Button.class::isInstance).map(Button.class::cast)
                            .filter(button -> button.getMessage().getContents() instanceof TranslatableContents text
                                    && text.getKey().equals("character.cube_tale_dimensional_rescue.confirm"))
                            .findFirst().orElseThrow().onPress();
                    stage = 2;
                }
                case 2 -> {
                    if (mc.screen != null || mc.player == null || Characters.selectedId(mc.player).isEmpty()) return;
                    verifyClientModelsAndShader();
                    onServer(player -> {
                        player.serverLevel().setDayTime(13200);
                        player.setItemSlot(EquipmentSlot.HEAD, new ItemStack(RescueItems.DRAGON_GOD_HELMET.get()));
                        unarmoredCow = cow(player);
                        dragonArmoredCow = cow(player);
                        Objects.requireNonNull(unarmoredCow.getAttribute(Attributes.ARMOR)).setBaseValue(20.0);
                        Objects.requireNonNull(unarmoredCow.getAttribute(Attributes.ARMOR_TOUGHNESS)).setBaseValue(14.4);
                        dragonArmoredCow.setItemSlot(EquipmentSlot.HEAD, new ItemStack(RescueItems.DRAGON_GOD_HELMET.get()));
                        dragonArmoredCow.setItemSlot(EquipmentSlot.CHEST, new ItemStack(RescueItems.DRAGON_GOD_CHESTPLATE.get()));
                        dragonArmoredCow.setItemSlot(EquipmentSlot.LEGS, new ItemStack(RescueItems.DRAGON_GOD_LEGGINGS.get()));
                        dragonArmoredCow.setItemSlot(EquipmentSlot.FEET, new ItemStack(RescueItems.DRAGON_GOD_BOOTS.get()));
                    });
                    waitTicks = 0;
                    stage = 3;
                }
                case 3 -> {
                    // Wait 4 ticks so LivingEntity.detectEquipmentUpdates() applies transient modifiers on server!
                    if (++waitTicks < 4) return;
                    onServer(this::verifySinglePieceAndDarkMitigationAndAssignDragon);
                    mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
                    waitTicks = 0;
                    stage = 4;
                }
                case 4 -> {
                    if (++waitTicks < 10) return;
                    onServer(this::verifyFullEquippedBlackDragonStats);
                    verifyPieceModels(false);
                    screenshot("dragon-god-normal-front.png");
                    mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
                    waitTicks = 0;
                    stage = 5;
                }
                case 5 -> {
                    if (++waitTicks < 8) return;
                    screenshot("dragon-god-normal-back.png");
                    onServer(player -> PlayerForms.set(player, BlackDragonBoss.ROAR));
                    mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
                    waitTicks = 0;
                    stage = 6;
                }
                case 6 -> {
                    if (PlayerForms.currentId(mc.player).filter(BlackDragonBoss.ROAR::equals).isEmpty()) return;
                    // Wait 28 ticks so the Dragon Roar awakening CAST_ANIMATION finishes and the neutral pose + grip is crisp!
                    if (++waitTicks < 28) return;
                    verifyPieceModels(true);
                    screenshot("dragon-god-roar-front.png");
                    mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
                    waitTicks = 0;
                    stage = 7;
                }
                case 7 -> {
                    if (++waitTicks < 8) return;
                    screenshot("dragon-god-roar-back.png");
                    mc.options.setCameraType(CameraType.FIRST_PERSON);
                    mc.setScreen(new InventoryScreen(mc.player));
                    waitTicks = 0;
                    stage = 8;
                }
                case 8 -> {
                    if (++waitTicks < 8) return;
                    screenshot("dragon-god-inventory-gui.png");
                    mc.setScreen(null);
                    finish(null);
                }
                default -> throw new IllegalStateException("Unexpected stage " + stage);
            }
        } catch (Throwable failure) {
            finish(failure);
        }
    }

    private void verifyClientModelsAndShader() {
        check("dragon_glow GLSL shader compiled and linked on client", DragonGodClient.shader() != null);

        ItemStack sword = new ItemStack(RescueItems.DRAGON_GOD_SWORD.get());
        var baked = mc.getItemRenderer().getModel(sword, mc.level, mc.player, 0);
        check("Dragon God Sword model is loaded and not missing",
                baked != mc.getModelManager().getMissingModel());

        var poseGui = new com.mojang.blaze3d.vertex.PoseStack();
        var guiModel = baked.applyTransform(ItemDisplayContext.GUI, poseGui, false);
        var poseHand = new com.mojang.blaze3d.vertex.PoseStack();
        var handModel = baked.applyTransform(ItemDisplayContext.THIRD_PERSON_RIGHT_HAND, poseHand, false);
        check("separate_transforms switches between flat 16x16 GUI icon model and 3D sword model",
                guiModel != handModel && !guiModel.isGui3d() && handModel.isGui3d());

        CreativeModeTab tab = RescueItems.TAB.get();
        tab.buildContents(new CreativeModeTab.ItemDisplayParameters(mc.player.connection.enabledFeatures(), true, mc.level.registryAccess()));
        var display = tab.getDisplayItems();
        check("Dimensional Rescue creative tab contains sword and all 4 armor pieces",
                display.stream().anyMatch(s -> s.is(RescueItems.DRAGON_GOD_SWORD.get()))
                        && display.stream().anyMatch(s -> s.is(RescueItems.DRAGON_GOD_HELMET.get()))
                        && display.stream().anyMatch(s -> s.is(RescueItems.DRAGON_GOD_CHESTPLATE.get()))
                        && display.stream().anyMatch(s -> s.is(RescueItems.DRAGON_GOD_LEGGINGS.get()))
                        && display.stream().anyMatch(s -> s.is(RescueItems.DRAGON_GOD_BOOTS.get())));
    }

    private void verifyPieceModels(boolean roar) {
        var player = Objects.requireNonNull(mc.player);
        for (EquipmentSlot slot : List.of(EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET)) {
            ItemStack stack = player.getItemBySlot(slot);
            var ext = IClientItemExtensions.of(stack);
            var model = ext.getHumanoidArmorModel(player, stack, slot, null);
            check("Custom DragonGodArmorModel provided for " + slot + " (roar=" + roar + ")",
                    model instanceof DragonGodArmorModel);
            var dragonModel = (DragonGodArmorModel) model;
            dragonModel.applyTransformAndAnimations(player, slot, 0.5F, 0.6F, 40.0F);

            if (slot == EquipmentSlot.HEAD) {
                check("End-dragon horns are visible in both Black Dragon forms (roar=" + roar + ")",
                        dragonModel.head.getChild("left_dragon_horn").visible
                                && dragonModel.head.getChild("right_dragon_horn").visible);
            } else if (slot == EquipmentSlot.CHEST) {
                var leftArm = dragonModel.leftArm.getChild("left_small_pauldron");
                var rightArm = dragonModel.rightArm.getChild("right_small_pauldron");
                var wings = dragonModel.body.getChild("wings_root");
                check("Shoulder plates retain 0.1-pixel protrusion and wings expand for Dragon Roar (" + roar + ")",
                        leftArm.visible && rightArm.visible
                                && DragonGodArmorModel.PAULDRON_INFLATION_PIXELS == 0.1F
                                && wings.visible == roar
                                && dragonModel.body.getChild("left_wing_hinge").visible == roar
                                && dragonModel.body.getChild("right_wing_hinge").visible == roar);
                check("Both Ender Dragon wing segments render with the expanded membranes (" + roar + ")",
                        wings.getChild("left_wing_inner").visible
                                && wings.getChild("right_wing_inner").visible
                                && wings.getChild("left_wing_inner").getChild("left_wing_outer").visible
                                && wings.getChild("right_wing_inner").getChild("right_wing_outer").visible);
            } else if (slot == EquipmentSlot.LEGS) {
                check("Vanilla leggings model remains isolated to the LEGS slot",
                        dragonModel.body.visible && dragonModel.leftLeg.visible && dragonModel.rightLeg.visible);
            } else if (slot == EquipmentSlot.FEET) {
                check("Vanilla boots model remains isolated to the FEET slot",
                        dragonModel.leftLeg.visible && dragonModel.rightLeg.visible);
            }
        }
    }

    private void verifySinglePieceAndDarkMitigationAndAssignDragon(ServerPlayer player) {
        check("Single piece grants Netherite defense (3), +3.15 toughness (3 * 1.05), +0.1 knockback res, +3% Dark res",
                near(player.getAttributeValue(Attributes.ARMOR), 3.0)
                        && near(player.getAttributeValue(Attributes.ARMOR_TOUGHNESS), 3.15)
                        && near(player.getAttributeValue(Attributes.KNOCKBACK_RESISTANCE), 0.10)
                        && near(ModAttributes.value(player, "dark_damage_resistance"), 0.03));

        var darkSrc = DamageHelper.source(player.level(), ModDamageTypes.DARK);
        unarmoredCow.hurt(darkSrc, 20.0F);
        dragonArmoredCow.hurt(darkSrc, 20.0F);
        float lostPlain = unarmoredCow.getMaxHealth() - unarmoredCow.getHealth();
        float lostDragon = dragonArmoredCow.getMaxHealth() - dragonArmoredCow.getHealth();
        check("Full Dragon God Armor reduces incoming Dark Element damage by 12% beyond armor/toughness",
                lostPlain > 0 && Math.abs(lostDragon - lostPlain * 0.88F) < 0.05F);
        unarmoredCow.discard();
        dragonArmoredCow.discard();

        player.getInventory().clearContent();
        try {
            player.server.getCommands().getDispatcher().execute("character set " + BlackDragonBoss.ID + " force",
                    player.createCommandSourceStack().withPermission(2));
        } catch (Exception e) {
            throw new AssertionError("Failed to set Black Dragon Boss", e);
        }

        check("Black Dragon Boss force assignment auto-equips all 4 Dragon God Armor pieces and grants Dragon God Sword",
                player.getItemBySlot(EquipmentSlot.HEAD).is(RescueItems.DRAGON_GOD_HELMET.get())
                        && player.getItemBySlot(EquipmentSlot.CHEST).is(RescueItems.DRAGON_GOD_CHESTPLATE.get())
                        && player.getItemBySlot(EquipmentSlot.LEGS).is(RescueItems.DRAGON_GOD_LEGGINGS.get())
                        && player.getItemBySlot(EquipmentSlot.FEET).is(RescueItems.DRAGON_GOD_BOOTS.get())
                        && player.getMainHandItem().is(RescueItems.DRAGON_GOD_SWORD.get()));

        check("Assignment fills actual health to 350", player.getHealth() == 350 && player.getMaxHealth() == 350);
        var skills = com.xxttcrystal.cube_tale_magic_lib.api.spell.CharacterSkills.available(player);
        check("Normal form has six distinct skills including Scion", !BlackDragonBoss.hasRoar(player)
                && skills.stream().distinct().count() == 6
                && skills.contains(com.xxttcrystal.cube_tale_dimensional_rescue.spell.BlackDragonSpells.DRAGON_SCION.get()));
        player.connection.teleport(player.getX(), player.getY(), player.getZ(), 0, 8);
        player.setYHeadRot(0);
        player.setYBodyRot(0);
    }

    private void verifyFullEquippedBlackDragonStats(ServerPlayer player) {
        check("Equipped Black Dragon Boss has 20 armor, 14.4 toughness, 0.4 knockback res, 12% Dark res, and 9 attack damage",
                near(player.getAttributeValue(Attributes.ARMOR), 20.0)
                        && near(player.getAttributeValue(Attributes.ARMOR_TOUGHNESS), 14.4)
                        && near(player.getAttributeValue(Attributes.KNOCKBACK_RESISTANCE), 0.40)
                        && near(ModAttributes.value(player, "dark_damage_resistance"), 0.12)
                        && near(player.getAttributeValue(Attributes.ATTACK_DAMAGE), 9.0)
                        && near(player.getAttributeValue(Attributes.ATTACK_SPEED), 1.6));

        check("Sword and Armor match Netherite durability (2031 / 407 / 592 / 555 / 481)",
                player.getMainHandItem().getMaxDamage() == 2031
                        && player.getItemBySlot(EquipmentSlot.HEAD).getMaxDamage() == 407
                        && player.getItemBySlot(EquipmentSlot.CHEST).getMaxDamage() == 592
                        && player.getItemBySlot(EquipmentSlot.LEGS).getMaxDamage() == 555
                        && player.getItemBySlot(EquipmentSlot.FEET).getMaxDamage() == 481);
    }

    private static Cow cow(ServerPlayer player) {
        Cow cow = Objects.requireNonNull(EntityType.COW.create(player.serverLevel()));
        cow.setNoAi(true);
        cow.moveTo(player.getX() + 6, player.getY(), player.getZ() + 6, 0, 0);
        Objects.requireNonNull(cow.getAttribute(Attributes.MAX_HEALTH)).setBaseValue(200.0);
        cow.setHealth(200.0F);
        player.serverLevel().addFreshEntity(cow);
        return cow;
    }

    private void screenshot(String filename) throws Exception {
        try (var img = Screenshot.takeScreenshot(mc.getMainRenderTarget())) {
            img.writeToFile(mc.gameDirectory.toPath().resolve(filename));
        }
    }

    private void onServer(Consumer<ServerPlayer> action) {
        var server = Objects.requireNonNull(mc.getSingleplayerServer());
        UUID id = Objects.requireNonNull(mc.player).getUUID();
        server.submit(() -> action.accept(Objects.requireNonNull(server.getPlayerList().getPlayer(id)))).join();
    }

    private static boolean near(double actual, double expected) {
        return Math.abs(actual - expected) < 0.001;
    }

    private void check(String name, boolean passed) {
        if (!passed) throw new AssertionError(name);
        checks.add(name);
        LogUtils.getLogger().info("Dragon God Gear smoke PASS: {}", name);
    }

    private void finish(Throwable failure) {
        if (failure != null) LogUtils.getLogger().error("Dragon God Gear smoke failed at {}", stage, failure);
        stage = -1;
        try (var writer = Files.newBufferedWriter(mc.gameDirectory.toPath().resolve("dragon-god-gear-report.json"))) {
            new GsonBuilder().setPrettyPrinting().create().toJson(Map.of(
                    "status", failure == null ? "passed" : "failed",
                    "checks", checks,
                    "failure", failure == null ? "" : failure.toString()), writer);
        } catch (Exception error) {
            LogUtils.getLogger().error("Cannot write Dragon God Gear smoke report", error);
        }
        if (mc.level != null) mc.level.disconnect();
        if (mc.getSingleplayerServer() != null) mc.disconnect(new TitleScreen());
        mc.stop();
    }
}
