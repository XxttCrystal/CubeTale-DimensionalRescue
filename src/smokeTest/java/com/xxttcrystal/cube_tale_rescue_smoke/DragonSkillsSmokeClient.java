package com.xxttcrystal.cube_tale_rescue_smoke;

import com.google.gson.GsonBuilder;
import com.mojang.authlib.GameProfile;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.logging.LogUtils;
import com.xxttcrystal.cube_magic_content.registry.ContentEffects;
import com.xxttcrystal.cube_magic_content.registry.ContentSpells;
import com.xxttcrystal.cube_magic_content.spell.DragonMomentumSpell;
import com.xxttcrystal.cube_tale_dimensional_rescue.api.Characters;
import com.xxttcrystal.cube_tale_dimensional_rescue.character.BlackDragonBoss;
import com.xxttcrystal.cube_tale_dimensional_rescue.item.RescueItems;
import com.xxttcrystal.cube_tale_dimensional_rescue.spell.BlackDragonSpells;
import com.xxttcrystal.cube_tale_dimensional_rescue.spell.DragonScionFireball;
import com.xxttcrystal.cube_tale_magic_lib.api.damage.DamageClassification;
import com.xxttcrystal.cube_tale_magic_lib.api.damage.DamageTransformEvent;
import com.xxttcrystal.cube_tale_magic_lib.api.form.PlayerForms;
import com.xxttcrystal.cube_tale_magic_lib.api.spell.CastSource;
import com.xxttcrystal.cube_tale_magic_lib.api.spell.SpellCaster;
import com.xxttcrystal.cube_tale_magic_lib.api.spell.SpellTarget;
import com.xxttcrystal.cube_tale_magic_lib.api.spell.domain.SpellDomains;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.Cow;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;

@EventBusSubscriber(modid = CharacterSmokeFixtures.MOD_ID, value = Dist.CLIENT)
public final class DragonSkillsSmokeClient {
    private static volatile DragonSkillsSmokeClient suite;
    private final Minecraft mc = Minecraft.getInstance();
    private final List<String> checks = new ArrayList<>();
    private final List<Hit> hits = new ArrayList<>();
    private final long deadline = System.nanoTime() + 180_000_000_000L;
    private int stage;
    private FakePlayer target;
    private Cow slashTarget;
    private Cow fireTarget;
    private Cow pulseTarget, flightTarget;
    private long flightStart;
    private Vec3 origin;
    private Vec3 centre;
    private Vec3 mark;
    private Vec3 firingPosition;
    private Vec3 firingVelocity;
    private int visualWait;
    private net.minecraft.world.entity.monster.Zombie hostile;
    private boolean expiredMarkCast;
    private double previousScreenScale;
    private float fullScreenStrength;
    private long visualReleases;
    private boolean previousHideGui;
    private net.minecraft.client.CameraType previousCamera;

    private record Hit(UUID target, String branch, float amount, long tick) {}

    @SubscribeEvent
    public static void clientTick(ClientTickEvent.Post event) {
        if (!Boolean.getBoolean("cubetale.dragonSkillsSmoke")) return;
        if (suite == null) suite = new DragonSkillsSmokeClient();
        suite.advance();
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void damage(DamageTransformEvent event) {
        var run = suite;
        if (run != null && !event.getEntity().level().isClientSide) {
            run.hits.add(new Hit(event.getEntity().getUUID(), DamageClassification.branch(event.getSource()).location().getPath(),
                    event.getAmount(), event.getEntity().level().getGameTime()));
        }
    }

    @SubscribeEvent
    public static void launched(EntityJoinLevelEvent event) {
        var run = suite;
        if (run != null && !event.getLevel().isClientSide && event.getEntity() instanceof DragonScionFireball shot) {
            run.firingPosition = shot.position();
            run.firingVelocity = shot.getDeltaMovement();
        }
    }

    private void advance() {
        if (stage < 0) return;
        try {
            if (System.nanoTime() > deadline) throw new AssertionError("Timed out at step " + stage);
            if (stage == 0) {
                if (mc.getOverlay() != null || mc.screen == null || !(mc.screen instanceof TitleScreen)
                        && !mc.screen.getClass().getSimpleName().equals("AccessibilityOnboardingScreen")) return;
                mc.options.onboardAccessibility = false;
                mc.options.pauseOnLostFocus = false;
                previousScreenScale = mc.options.screenEffectScale().get();
                mc.options.screenEffectScale().set(1.0);
                String world = "dragon-skills-" + UUID.randomUUID();
                GameRules rules = new GameRules();
                rules.getRule(GameRules.RULE_DOMOBSPAWNING).set(false, null);
                mc.createWorldOpenFlows().createFreshLevel(world,
                        new LevelSettings(world, GameType.SURVIVAL, false, Difficulty.NORMAL, true, rules, WorldDataConfiguration.DEFAULT),
                        new WorldOptions(17, false, false),
                        access -> access.registryOrThrow(Registries.WORLD_PRESET).getHolderOrThrow(WorldPresets.FLAT).value().createWorldDimensions(),
                        new TitleScreen());
                stage = 1;
            } else if (stage == 1) {
                if (mc.screen == null || !mc.screen.getClass().getSimpleName().equals("CharacterSelectionScreen")) return;
                mc.screen.children().stream().filter(Button.class::isInstance).map(Button.class::cast)
                        .filter(button -> button.getMessage().getContents() instanceof TranslatableContents text
                                && text.getKey().equals("character.cube_tale_dimensional_rescue.confirm"))
                        .findFirst().orElseThrow().onPress();
                stage = 2;
            } else if (mc.screen == null && mc.player != null && Characters.selectedId(mc.player).isPresent()) {
                if (stage >= 14 && stage <= 19 && !visualStep()) return;
                if (stage == 20) {
                    var screen = com.xxttcrystal.cube_tale_dimensional_rescue.client.FinalVortexScreenEffects.state();
                    if (++visualWait < 4 || screen.nearbyDomains() > 0) return;
                    check("Removing the vortex clears the screen texture and ground runes", !screen.hasSnapshot()
                            && screen.strength() == 0 && screen.allocations() == screen.releases()
                            && com.xxttcrystal.cube_tale_dimensional_rescue.client.FinalVortexEffects.state().runeRings() == 0);
                    stage = 22;
                    visualWait = 0;
                    return;
                }
                if (stage == 23 && visualWait == 0) {
                    previousCamera = mc.options.getCameraType();
                    previousHideGui = mc.options.hideGui;
                    mc.options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON);
                    mc.options.hideGui = true;
                    var camera = EntityType.MARKER.create(mc.level);
                    camera.moveTo(origin.x + 9.5, origin.y + 4.0, origin.z + 3.2, 90, 21);
                    camera.setOldPosAndRot();
                    mc.setCameraEntity(camera);
                }
                if (stage == 23 || stage == 25 || stage == 27) {
                    if (++visualWait < (stage == 25 ? 30 : 18)) return;
                    visualWait = 0;
                }
                if (stage == 24 || stage == 26 || stage == 28 || stage == 30) {
                    String skill = stage == 24 ? "claws" : stage == 26 ? "sweep" : stage == 28 ? "scion" : "air";
                    if (++visualWait <= 15) {
                        var path = mc.gameDirectory.toPath().resolve("violet-blades");
                        Files.createDirectories(path);
                        try (var image = net.minecraft.client.Screenshot.takeScreenshot(mc.getMainRenderTarget())) {
                            image.writeToFile(path.resolve("%s-%02d.png".formatted(skill, visualWait)));
                        }
                        return;
                    }
                    visualWait = 0;
                    if (stage == 30) { finish(null); return; }
                }
                var server = mc.getSingleplayerServer();
                UUID id = mc.player.getUUID();
                if (server.submit(() -> step(server.getPlayerList().getPlayer(id))).join()) finish(null);
            }
        } catch (Throwable failure) {
            finish(failure);
        }
    }

    private boolean step(ServerPlayer player) {
        var level = player.serverLevel();
        switch (stage) {
            case 2 -> {
                try {
                    player.server.getCommands().getDispatcher().execute("character set " + BlackDragonBoss.ID + " force",
                            player.createCommandSourceStack().withPermission(2));
                } catch (CommandSyntaxException failure) {
                    throw new AssertionError("Cannot assign Black Dragon", failure);
                }
                check("Scion requires Dragon Roar", !scion(player));
                player.getInventory().clearContent();
                player.setHealth(player.getMaxHealth());
                // Let vanilla apply the changed standing dimensions before tracing the first dash.
                stage = 21;
            }
            case 21 -> {
                if (!near(player.getBbHeight(), 1.8)) return false;
                origin = player.position();
                look(player, 0);
                player.getAttribute(Attributes.ATTACK_DAMAGE).setBaseValue(7);
                PlayerForms.set(player, BlackDragonBoss.ROAR);
                slashTarget = cow(player, origin.add(0, 0, 2));
                check("Stage 1 dashes eight blocks and hits for 80% physical", scion(player)
                        && near(player.getZ() - origin.z, 8) && hasHit(slashTarget, "physical", 8));
                check("First stage opens the 80 tick window", SpellCaster.chainStatus(player).orElseThrow().remainingTicks() == 80);
                look(player, 45);
                check("Momentum can open during the Scion window", SpellCaster.castChain(player, ContentSpells.DRAGON_MOMENTUM_CHAIN, CastSource.PLAYER).succeeded());
                check("Momentum remains available for other linked skills while Scion waits", SpellCaster.chainStatus(player).orElseThrow().chain().value() == ContentSpells.DRAGON_MOMENTUM_CHAIN.get());
                Vec3 keptMark = DragonMomentumSpell.marker(player).orElseThrow();
                look(player, 0);
                check("Stage 2 dashes eight blocks", scion(player) && near(player.getZ() - origin.z, 16));
                check("Scion did not consume or replace Momentum's mark", DragonMomentumSpell.marker(player).orElseThrow().equals(keptMark));
                com.xxttcrystal.cube_tale_magic_lib.spell.SpellPipeline.cancelCharacterChain(player, ContentSpells.DRAGON_MOMENTUM_CHAIN,
                        com.xxttcrystal.cube_tale_magic_lib.api.spell.CastEndReason.REPLACED);
                BlockPos wall = BlockPos.containing(origin.add(0, 0, 20));
                level.setBlockAndUpdate(wall, Blocks.STONE.defaultBlockState());
                level.setBlockAndUpdate(wall.above(), Blocks.STONE.defaultBlockState());
                check("Stage 3 stops at a wall", scion(player) && player.getZ() < wall.getZ() && player.getZ() > origin.z + 18);
                level.removeBlock(wall, false);
                level.removeBlock(wall.above(), false);
                Vec3 before = player.position();
                slashTarget = cow(player, before.add(0, 0, 2));
                fireTarget = cow(player, before.add(0.05, 0, 13));
                check("Stage 4 slashes for 80% while dashing four blocks before takeoff", scion(player)
                        && near(player.getZ() - before.z, 4) && hasHit(slashTarget, "physical", 8)
                        && firingPosition == null && !player.hasEffect(ContentEffects.AIRBORNE));
                check("Fourth stage rejects a manual stop", !SpellCaster.cancel(player, SpellCaster.activeCast(player).orElseThrow().castId()));
                look(player, 42);
                stage = 3;
            }
            case 3 -> {
                if (firingPosition == null) return false;
                check("Final shot rises and follows the updated pitch", firingPosition.y > origin.y + 7 && firingVelocity.y < -0.5);
                check("Launching grants flight and applies 330 tick chain cooldown", player.hasEffect(ContentEffects.AIRBORNE)
                        && player.mayFly() && player.getAbilities().flying && player.getEffect(ContentEffects.AIRBORNE).getDuration() >= 157
                        && SpellCaster.chainCooldown(player, BlackDragonSpells.DRAGON_SCION_CHAIN) >= 327);
                flightTarget = cow(player, player.position().add(1, 0, 0));
                flightTarget.setNoAi(false);
                flightTarget.getAttribute(Attributes.MOVEMENT_SPEED).setBaseValue(0);
                flightStart = level.getGameTime();
                stage++;
            }
            case 4 -> {
                if (!hasHit(fireTarget, "fire", 13) || !hasHit(fireTarget, "magic", 12)) return false;
                if (level.getGameTime() - flightStart < 10) return false;
                check("Nearby enemy is repelled during automatic flight (caster=" + player.position() + ", flying=" + player.getAbilities().flying
                        + ", target=" + flightTarget.position() + ", velocity=" + flightTarget.getDeltaMovement() + ")", flightTarget.getX() > player.getX() + 1.1);
                flightTarget.discard();
                check("Dragon fireball delivers both damage branches to its splash victim", fireTarget.getHealth() < 200);
                PlayerForms.clear(player);
                target = new FakePlayer(level, new GameProfile(UUID.randomUUID(), "VortexTarget")) {
                    @Override public boolean canHarmPlayer(Player other) { return true; }
                    @Override public void teleportTo(double x, double y, double z) { moveTo(x, y, z); }
                };
                target.setGameMode(GameType.SURVIVAL);
                target.setNoGravity(true);
                centre = player.position().add(0, 0, 27);
                target.moveTo(centre);
                level.addNewPlayer(target);
                pulseTarget = cow(player, centre.add(4, 0, 5));
                pulseTarget.setNoAi(false);
                pulseTarget.getAttribute(Attributes.MOVEMENT_SPEED).setBaseValue(0);
                int duration = player.getEffect(ContentEffects.AIRBORNE).getDuration();
                check("Vortex starts and adds exactly 20 ticks of Airborne", vortex(player)
                        && player.getEffect(ContentEffects.AIRBORNE).getDuration() == duration + 20);
                centre = centre.add(0, 0, 5);
                target.moveTo(centre);
                check("Vortex starts with a 48 tick chant", near(SpellCaster.activeCast(player).orElseThrow().chantLength(), 48));
                stage++;
            }
            case 5 -> {
                if (SpellCaster.isCasting(player)) return false;
                check("Unmarked Vortex stays at the locked player's location", centreOfVortex(player).distanceTo(centre) < 0.02);
                check("Vortex has a 1200 tick cooldown outside Dragon Roar", SpellCaster.cooldown(player, BlackDragonSpells.FINAL_VORTEX) >= 1197);
                player.getAttribute(Attributes.ATTACK_DAMAGE).setBaseValue(15);
                stage++;
            }
            case 6 -> {
                if (!SpellDomains.views(level).isEmpty()) return false;
                var magic = hits.stream().filter(hit -> hit.target.equals(pulseTarget.getUUID()) && hit.branch.equals("magic")).toList();
                var physical = hits.stream().filter(hit -> hit.target.equals(pulseTarget.getUUID()) && hit.branch.equals("physical")).toList();
                check("Ten vortex pulses precede exactly one stronger explosion", magic.size() == 11 && physical.size() == 11
                        && magic.subList(0, 10).stream().allMatch(hit -> near(hit.amount, 4.8))
                        && physical.subList(0, 10).stream().allMatch(hit -> near(hit.amount, 6.4))
                        && near(physical.getLast().amount, 9.6) && near(magic.getLast().amount, 6.4));
                check("Vortex pulses every 10 ticks", magic.getLast().tick - magic.getFirst().tick == 90);
                check("Vortex pulls towards the centre", pulseTarget.getX() < centre.x + 3);
                SpellCaster.clearCooldowns(player);
                PlayerForms.set(player, BlackDragonBoss.ROAR);
                target.moveTo(player.position().add(0, 0, 8));
                look(player, 55);
                check("Dragon Momentum places a mark", SpellCaster.castChain(player, ContentSpells.DRAGON_MOMENTUM_CHAIN, CastSource.PLAYER).succeeded());
                mark = DragonMomentumSpell.marker(player).orElseThrow();
                check("Marked Vortex resolves immediately without a chant", vortex(player) && !SpellCaster.isCasting(player)
                        && SpellDomains.views(level).size() == 1);
                stage++;
            }
            case 7 -> {
                if (SpellCaster.isCasting(player)) return false;
                check("Marked Vortex moves the target and retains the original mark", target.position().distanceTo(mark) < 0.02
                        && centreOfVortex(player).distanceTo(mark) < 0.02 && DragonMomentumSpell.marker(player).orElseThrow().equals(mark));
                check("Vortex has a 900 tick cooldown in Dragon Roar", SpellCaster.cooldown(player, BlackDragonSpells.FINAL_VORTEX) >= 897);
                SpellDomains.cancel(level, SpellDomains.views(level).getFirst().id());
                SpellCaster.clearCooldowns(player);
                level.setBlockAndUpdate(BlockPos.containing(mark), Blocks.STONE.defaultBlockState());
                centre = player.position().add(0, 0, 8);
                target.moveTo(centre);
                check("Blocked mark still grants immediate release", vortex(player) && !SpellCaster.isCasting(player));
                stage++;
            }
            case 8 -> {
                if (SpellCaster.isCasting(player)) return false;
                check("Blocked mark safely falls back and stays intact", centreOfVortex(player).distanceTo(centre) < 0.02
                        && target.position().distanceTo(centre) < 0.02 && DragonMomentumSpell.marker(player).orElseThrow().equals(mark));
                level.removeBlock(BlockPos.containing(mark), false);
                SpellDomains.cancel(level, SpellDomains.views(level).getFirst().id());
                SpellCaster.clearCooldowns(player);
                check("A mark does not bypass ground validation", !SpellCaster.cast(player, BlackDragonSpells.FINAL_VORTEX,
                        CastSource.PLAYER, new SpellTarget.PositionTarget(player.position().add(0, 3, 0))).succeeded()
                        && SpellCaster.cooldown(player, BlackDragonSpells.FINAL_VORTEX) == 0);
                Vec3 ground = mark.add(2, 0, 0);
                check("Marked ground cast is immediate and preserves both target and mark", SpellCaster.cast(player,
                        BlackDragonSpells.FINAL_VORTEX, CastSource.PLAYER, new SpellTarget.PositionTarget(ground)).succeeded()
                        && !SpellCaster.isCasting(player) && centreOfVortex(player).distanceTo(ground) < 0.02
                        && target.position().distanceTo(centre) < 0.02 && DragonMomentumSpell.marker(player).orElseThrow().equals(mark));
                SpellDomains.cancel(level, SpellDomains.views(level).getFirst().id());
                SpellCaster.clearCooldowns(player);
                stage++;
            }
            case 9 -> {
                if (!expiredMarkCast) {
                    if (DragonMomentumSpell.marker(player).isPresent()) return false;
                    check("An expired mark restores the full 48 tick chant", vortex(player)
                            && near(SpellCaster.activeCast(player).orElseThrow().chantLength(), 48));
                    expiredMarkCast = true;
                    return false;
                }
                if (SpellCaster.isCasting(player)) return false;
                check("Unmarked release uses the target's location", DragonMomentumSpell.marker(player).isEmpty()
                        && centreOfVortex(player).distanceTo(centre) < 0.02);
                SpellDomains.cancel(level, SpellDomains.views(level).getFirst().id());
                SpellCaster.clearCooldowns(player);
                vortex(player);
                target.discard();
                stage++;
            }
            case 10 -> {
                if (SpellCaster.isCasting(player)) return false;
                check("Losing the locked target interrupts without a vortex or cooldown", SpellDomains.views(level).isEmpty()
                        && SpellCaster.cooldown(player, BlackDragonSpells.FINAL_VORTEX) == 0);
                check("Scion can open a new chain", scion(player));
                stage++;
            }
            case 11 -> {
                if (SpellCaster.chainStatus(player).isPresent()) return false;
                check("An expired Scion chain stops and starts the 330 tick cooldown",
                        SpellCaster.chainCooldown(player, BlackDragonSpells.DRAGON_SCION_CHAIN) >= 327 && !scion(player));
                SpellCaster.clearCooldowns(player);
                player.teleportTo(origin.x, origin.y, origin.z);
                look(player, 35);
                var spell = BlackDragonSpells.FINAL_VORTEX.get();
                var ground = spell.previewTarget(player, 1, 0);
                check("Ground preview selects a supported surface", ground instanceof SpellTarget.PositionTarget
                        && com.xxttcrystal.cube_tale_magic_lib.api.spell.TargetSelector.onGround(level, ground.position(level).orElseThrow()));
                centre = ground.position(level).orElseThrow();
                check("Ground Vortex starts through automatic acquisition", SpellCaster.cast(player,
                        BlackDragonSpells.FINAL_VORTEX, CastSource.PLAYER).succeeded());
                stage++;
            }
            case 12 -> {
                if (SpellCaster.isCasting(player)) return false;
                check("Ground Vortex resolves at its preview point", centreOfVortex(player).distanceTo(centre) < 0.02);
                SpellDomains.cancel(level, SpellDomains.views(level).getFirst().id());
                SpellCaster.clearCooldowns(player);
                look(player, -80);
                check("Air targeting is rejected without cooldown", !SpellCaster.cast(player,
                        BlackDragonSpells.FINAL_VORTEX, CastSource.PLAYER).succeeded()
                        && SpellCaster.cooldown(player, BlackDragonSpells.FINAL_VORTEX) == 0);
                slashTarget.discard();
                fireTarget.discard();
                pulseTarget.discard();
                for (var cow : level.getEntitiesOfClass(Cow.class, player.getBoundingBox().inflate(48))) cow.discard();
                hostile = EntityType.ZOMBIE.create(level);
                hostile.moveTo(origin.add(0, 0, 8));
                hostile.setNoAi(true);
                hostile.setNoGravity(true);
                hostile.setInvulnerable(false);
                hostile.setItemSlot(net.minecraft.world.entity.EquipmentSlot.HEAD, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.IRON_HELMET));
                hostile.getAttribute(Attributes.MAX_HEALTH).setBaseValue(200);
                hostile.setHealth(200);
                level.addFreshEntity(hostile);
                look(player, 0);
                var preview = BlackDragonSpells.FINAL_VORTEX.get().previewTarget(player, 1, 0);
                check("Hostile mob preview locks the living enemy", preview instanceof SpellTarget.EntityTarget lock
                        && lock.resolve(level) == hostile);
                check("Hostile mob starts a locked Vortex", SpellCaster.cast(player,
                        BlackDragonSpells.FINAL_VORTEX, CastSource.PLAYER).succeeded());
                centre = hostile.position();
                stage++;
            }
            case 13 -> {
                if (SpellCaster.isCasting(player)) return false;
                check("Hostile mob resolves a Vortex at its feet", centreOfVortex(player).distanceTo(centre) < 0.02);
                look(player, 12);
                stage++;
            }
            case 14 -> {
                check("Hostile mob takes Vortex damage", hostile.getHealth() < 200);
                stage++;
            }
            case 15, 16 -> stage++;
            case 17 -> {
                player.teleportTo(origin.x + 30, origin.y, origin.z);
                stage++;
            }
            case 18 -> {
                player.teleportTo(origin.x, origin.y, origin.z);
                stage++;
            }
            case 19 -> {
                for (var domain : SpellDomains.views(level)) SpellDomains.cancel(level, domain.id());
                stage++;
            }
            case 20 -> {
                return false; // client waits for removal and checks GPU cleanup
            }
            case 22 -> {
                origin = origin.add(18, 0, -10);
                player.connection.teleport(origin.x, origin.y, origin.z, 0, 0);
                player.setYHeadRot(0);
                player.removeEffect(ContentEffects.AIRBORNE);
                SpellCaster.clearCooldowns(player);
                PlayerForms.set(player, BlackDragonBoss.ROAR);
                player.setItemSlot(net.minecraft.world.entity.EquipmentSlot.MAINHAND, RescueItems.DRAGON_GOD_SWORD.toStack());
                player.setItemSlot(net.minecraft.world.entity.EquipmentSlot.HEAD, RescueItems.DRAGON_GOD_HELMET.toStack());
                player.setItemSlot(net.minecraft.world.entity.EquipmentSlot.CHEST, RescueItems.DRAGON_GOD_CHESTPLATE.toStack());
                player.setItemSlot(net.minecraft.world.entity.EquipmentSlot.LEGS, RescueItems.DRAGON_GOD_LEGGINGS.toStack());
                player.setItemSlot(net.minecraft.world.entity.EquipmentSlot.FEET, RescueItems.DRAGON_GOD_BOOTS.toStack());
                look(player, 55);
                check("Momentum opens a fresh marker", SpellCaster.castChain(player, ContentSpells.DRAGON_MOMENTUM_CHAIN, CastSource.PLAYER).succeeded());
                Vec3 destination = DragonMomentumSpell.marker(player).orElseThrow();
                hostile.moveTo(destination.add(3, 0, 0));
                check("Linked claws turn the caster toward the nearby hostile mob", SpellCaster.cast(player, ContentSpells.BLADE_ASSASSINATION, CastSource.PLAYER).succeeded()
                        && player.getViewVector(1).dot(hostile.getEyePosition().subtract(player.getEyePosition()).normalize()) > 0.98);
                var blade = ContentSpells.BLADE_ASSASSINATION.get();
                check("Claws level downward aim without flattening upward aim", blade.aimPitch(Vec3.directionFromRotation(80, 0)) == 0
                        && near(blade.aimPitch(Vec3.directionFromRotation(-65, 0)), -65));
                com.xxttcrystal.cube_tale_magic_lib.spell.SpellPipeline.cancelCharacterChain(player, ContentSpells.DRAGON_MOMENTUM_CHAIN,
                        com.xxttcrystal.cube_tale_magic_lib.api.spell.CastEndReason.REPLACED);
                SpellCaster.clearCooldowns(player);
                player.connection.teleport(origin.x, origin.y, origin.z, 0, 0);
                player.setYHeadRot(0);
                level.setDayTime(11800);
                cow(player, origin.add(0, 0, 5));
                stage++;
            }
            case 23 -> {
                check("Blade Assassination casts in the visual scene", SpellCaster.cast(player, ContentSpells.BLADE_ASSASSINATION, CastSource.PLAYER).succeeded());
                stage++;
            }
            case 24 -> {
                check("Ground Dragon Power begins charging", SpellCaster.cast(player, ContentSpells.DRAGON_POWER, CastSource.PLAYER).succeeded());
                stage++;
            }
            case 25 -> {
                check("Ground Dragon Power releases a sweep", SpellCaster.release(player));
                stage++;
            }
            case 26 -> stage++;
            case 27 -> {
                check("Scion casts in the visual scene", scion(player));
                stage++;
            }
            case 28 -> {
                player.connection.teleport(origin.x, origin.y + 2, origin.z, 0, 0);
                player.addEffect(new net.minecraft.world.effect.MobEffectInstance(ContentEffects.AIRBORNE, 120));
                SpellCaster.clearCooldowns(player);
                check("Airborne Dragon Power begins its aerial charge", SpellCaster.cast(player, ContentSpells.DRAGON_POWER, CastSource.PLAYER).succeeded());
                stage++;
            }
            case 29 -> {
                if (SpellCaster.isCasting(player)) return false;
                check("Aerial charge releases a forty tick damage field", SpellDomains.views(level).stream().anyMatch(domain ->
                        domain.visual().texture().equals(com.xxttcrystal.cube_magic_content.spell.DragonPowerSpell.FIELD_TEXTURE)
                                && domain.age() + domain.remaining() == 40));
                stage++;
            }
            default -> throw new IllegalStateException("Unexpected step " + stage);
        }
        return false;
    }

    private boolean visualStep() throws java.io.IOException {
        if (++visualWait < (stage == 14 ? 16 : 4)) return false;
        var screen = com.xxttcrystal.cube_tale_dimensional_rescue.client.FinalVortexScreenEffects.state();
        switch (stage) {
            case 14 -> {
                var world = com.xxttcrystal.cube_tale_dimensional_rescue.client.FinalVortexEffects.state();
                check("Two ground rune rings submit bounded glyph geometry", world.domains() == 1
                        && world.runeRings() == 2 && world.runeGlyphs() > 100 && world.runeGlyphs() <= world.maxRuneGlyphs());
                check("Nearby vortex refracts the current world frame with a faint purple edge", screen.renderedThisFrame()
                        && screen.hasSnapshot() && screen.strength() > 0 && screen.edgeOpacity() > 0
                        && screen.edgeOpacity() <= 0.26f && screen.maxUvOffsetPixels() > 0 && screen.maxUvOffsetPixels() <= 2.25f
                        && screen.meshQuads() == 576 && screen.captures() == screen.renders());
                fullScreenStrength = screen.strength();
                try (var image = net.minecraft.client.Screenshot.takeScreenshot(mc.getMainRenderTarget())) {
                    image.writeToFile(mc.gameDirectory.toPath().resolve("final-vortex-runes-refraction.png"));
                }
                mc.options.screenEffectScale().set(0.5);
            }
            case 15 -> {
                check("Screen effect slider halves the nearby distortion", screen.renderedThisFrame()
                        && Math.abs(screen.strength() - fullScreenStrength * 0.5f) < 0.03f);
                visualReleases = screen.releases();
                mc.options.screenEffectScale().set(0.0);
            }
            case 16 -> {
                check("Zero screen effect setting releases the texture", !screen.hasSnapshot() && screen.strength() == 0
                        && screen.releases() > visualReleases);
                check("Disabling screen effects keeps world runes visible",
                        com.xxttcrystal.cube_tale_dimensional_rescue.client.FinalVortexEffects.state().runeRings() == 2);
                mc.options.screenEffectScale().set(1.0);
            }
            case 17 -> check("Re-enabling creates only one framebuffer", screen.renderedThisFrame()
                    && screen.hasSnapshot() && screen.allocations() - screen.releases() == 1);
            case 18 -> check("Moving out of range removes distortion and its texture", !screen.hasSnapshot() && screen.strength() == 0);
            case 19 -> check("Returning near the field resumes distortion", screen.renderedThisFrame() && screen.hasSnapshot());
            default -> throw new IllegalStateException();
        }
        visualWait = 0;
        return true;
    }

    private static Vec3 centreOfVortex(ServerPlayer player) {
        return SpellDomains.views(player.serverLevel()).getFirst().anchor().add(0, 6, 0);
    }

    private static boolean scion(ServerPlayer player) {
        return SpellCaster.castChain(player, BlackDragonSpells.DRAGON_SCION_CHAIN, CastSource.PLAYER).succeeded();
    }

    private boolean vortex(ServerPlayer player) {
        var cast = SpellCaster.cast(player, BlackDragonSpells.FINAL_VORTEX, CastSource.PLAYER, SpellTarget.EntityTarget.of(target));
        if (!cast.succeeded()) throw new AssertionError("Vortex cast rejected: " + cast.failure());
        return true;
    }

    private static void look(ServerPlayer player, float pitch) {
        player.connection.teleport(player.getX(), player.getY(), player.getZ(), 0, pitch);
        player.setYHeadRot(0);
    }

    private static Cow cow(ServerPlayer player, Vec3 point) {
        var cow = EntityType.COW.create(player.serverLevel());
        cow.moveTo(point);
        cow.setNoAi(true);
        cow.setNoGravity(true);
        cow.getAttribute(Attributes.MAX_HEALTH).setBaseValue(200);
        cow.setHealth(200);
        player.serverLevel().addFreshEntity(cow);
        return cow;
    }

    private boolean hasHit(Cow cow, String branch, double amount) {
        return hits.stream().anyMatch(hit -> hit.target.equals(cow.getUUID()) && hit.branch.equals(branch) && near(hit.amount, amount));
    }

    private static boolean near(double actual, double expected) { return Math.abs(actual - expected) < 0.01; }

    private void check(String description, boolean success) {
        if (!success) throw new AssertionError(description);
        checks.add(description);
        LogUtils.getLogger().info("Dragon Skills smoke PASS: {}", description);
    }

    private void finish(Throwable failure) {
        if (failure != null) LogUtils.getLogger().error("Dragon Skills smoke failed at {}", stage, failure);
        stage = -1;
        try (var writer = Files.newBufferedWriter(mc.gameDirectory.toPath().resolve("dragon-skills-report.json"))) {
            new GsonBuilder().setPrettyPrinting().create().toJson(Map.of("status", failure == null ? "passed" : "failed",
                    "checks", checks, "failure", failure == null ? "" : failure.toString()), writer);
        } catch (Exception error) {
            LogUtils.getLogger().error("Cannot write Dragon Skills smoke report", error);
        }
        mc.options.screenEffectScale().set(previousScreenScale);
        if (previousCamera != null) {
            mc.setCameraEntity(mc.player);
            mc.options.setCameraType(previousCamera);
            mc.options.hideGui = previousHideGui;
        }
        if (mc.level != null) mc.level.disconnect();
        if (mc.getSingleplayerServer() != null) mc.disconnect(new TitleScreen());
        mc.stop();
    }
}
