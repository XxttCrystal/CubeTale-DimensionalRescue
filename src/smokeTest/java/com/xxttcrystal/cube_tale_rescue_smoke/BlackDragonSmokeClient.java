package com.xxttcrystal.cube_tale_rescue_smoke;

import com.google.gson.GsonBuilder;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.logging.LogUtils;
import com.xxttcrystal.cube_tale_magic_lib.effect.BleedingEffect;
import com.xxttcrystal.cube_magic_content.registry.ContentEffects;
import com.xxttcrystal.cube_magic_content.registry.ContentSpells;
import com.xxttcrystal.cube_tale_dimensional_rescue.api.Characters;
import com.xxttcrystal.cube_tale_dimensional_rescue.character.BlackDragonBoss;
import com.xxttcrystal.cube_tale_dimensional_rescue.item.RescueItems;
import com.xxttcrystal.cube_tale_magic_lib.api.combat.OffensiveSnapshot;
import com.xxttcrystal.cube_tale_magic_lib.api.damage.DamageClassification;
import com.xxttcrystal.cube_tale_magic_lib.api.damage.DamageHelper;
import com.xxttcrystal.cube_tale_magic_lib.api.form.PlayerForms;
import com.xxttcrystal.cube_tale_magic_lib.api.spell.CastSource;
import com.xxttcrystal.cube_tale_magic_lib.api.spell.SpellCaster;
import com.xxttcrystal.cube_tale_magic_lib.mana.Mana;
import com.xxttcrystal.cube_tale_magic_lib.registry.ModAttributes;
import com.xxttcrystal.cube_tale_magic_lib.registry.DamageBranches;
import com.xxttcrystal.cube_tale_magic_lib.registry.ModDamageTypes;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.network.protocol.game.ServerboundClientCommandPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.Cow;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.event.tick.EntityTickEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

@EventBusSubscriber(modid = CharacterSmokeFixtures.MOD_ID, value = Dist.CLIENT)
public final class BlackDragonSmokeClient {
    private static final String DRAGON = "character set " + BlackDragonBoss.ID;
    private static final String ROAR = "form set " + BlackDragonBoss.ROAR;
    private static final float DRAGON_MAX_HEALTH = 350;
    private static final float DRAGON_HALF_HEALTH = DRAGON_MAX_HEALTH / 2;
    private static final double DRAGON_ATTACK = 2;
    private static final double DRAGON_SCALE = 1.0;
    private static volatile BlackDragonSmokeClient suite;
    private final Minecraft mc = Minecraft.getInstance();
    private final String world = "empty-character-dragon-" + UUID.randomUUID();
    private final List<String> checks = new ArrayList<>();
    private final long deadline = System.nanoTime() + 240_000_000_000L;
    private Stage stage = Stage.START;
    private int frames;
    private volatile boolean lockEnded;
    private volatile Throwable serverFailure;
    private Cow bleedingTarget;
    private Cow armoredTarget;
    private UUID owner;
    private double bleedingTotal;
    private double armoredTotal;
    private float bleedingBefore, armoredBefore;
    private int recordedPulses;
    private boolean matchingAttribution = true;
    private volatile int triggerTick = -1;
    private volatile boolean armLock;
    private long bleedStart;
    private long firstPulse;
    private boolean refreshed;
    private boolean lowHealthAssignmentStarted;
    private int postRejoinLockTick, rageHitTick;

    private enum Stage { START, SELECTION, JOIN, EDIT_TARGET, TARGET_SAVED, PREVIEW_READY, PREVIEW_CAPTURE, REOPEN, REJOIN, COOLDOWN, BASE_SYNC, RAGE_DRAIN, RAGE_EMPTY, DIED, RESPAWNED, FORTY_TICKS, FINISHED }

    @SubscribeEvent
    public static void clientTick(ClientTickEvent.Post event) {
        if (!Boolean.getBoolean("cubetale.blackDragonSmoke")) return;
        if (suite == null) suite = new BlackDragonSmokeClient();
        suite.advance();
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void serverTick(PlayerTickEvent.Post event) {
        var run = suite;
        if (run == null || !(event.getEntity() instanceof ServerPlayer player)) return;
        try {
            if (!run.refreshed && run.bleedingTarget != null && player.level().getGameTime() - run.bleedStart >= 10) {
                run.refreshed = true;
                run.bleedingTarget.invulnerableTime = 0;
                run.bleedingTarget.hurt(player.damageSources().playerAttack(player), 1);
                run.check("repeated hits refresh Bleeding I to 999 seconds", bleedDuration(run.bleedingTarget) == 19_980);
            }
            if (run.armLock) {
                run.armLock = false;
                run.triggerTick = run.triggerTick < 0 ? player.server.getTickCount() : run.triggerTick;
                run.check("crossing half enters Dragon Roar", PlayerForms.currentId(player).filter(BlackDragonBoss.ROAR::equals).isPresent());
                run.check("crossing half locks at half health", player.getHealth() == DRAGON_HALF_HEALTH);
            } else if (run.triggerTick >= 0) {
                int elapsed = player.server.getTickCount() - run.triggerTick;
                if (elapsed < 40) {
                    player.heal(4);
                    if (player.getHealth() != DRAGON_HALF_HEALTH) throw new AssertionError("Lock ended early at tick " + elapsed);
                } else {
                    player.heal(4);
                    run.check("healing resumes after exactly 40 server ticks", elapsed == 40 && player.getHealth() == DRAGON_HALF_HEALTH + 4);
                    run.triggerTick = -1;
                    run.lockEnded = true;
                }
            }
        } catch (Throwable failure) {
            run.serverFailure = failure;
        }
    }

    @SubscribeEvent
    public static void beforePulse(EntityTickEvent.Pre event) {
        var run = suite;
        if (run == null) return;
        if (event.getEntity() == run.bleedingTarget) run.bleedingBefore = run.bleedingTarget.getHealth();
        if (event.getEntity() == run.armoredTarget) run.armoredBefore = run.armoredTarget.getHealth();
    }

    // The two initial hits and the refresh are outside the cows' own ticks.
    @SubscribeEvent
    public static void afterPulse(EntityTickEvent.Post event) {
        var run = suite;
        if (run == null) return;
        if (event.getEntity() == run.bleedingTarget) {
            float loss = run.bleedingBefore - run.bleedingTarget.getHealth();
            if (loss <= 0) return;
            var source = run.bleedingTarget.getLastDamageSource();
            if (run.recordedPulses == 0) run.firstPulse = run.bleedingTarget.level().getGameTime();
            run.recordedPulses++;
            run.bleedingTotal += loss;
            run.matchingAttribution &= source != null && source.is(ModDamageTypes.TRUE)
                    && DamageClassification.branch(source).equals(DamageBranches.TRUE.getKey())
                    && run.owner.equals(OffensiveSnapshot.fromSource(source).owner());
        } else if (event.getEntity() == run.armoredTarget) {
            run.armoredTotal += run.armoredBefore - run.armoredTarget.getHealth();
        }
    }

    private void advance() {
        if (stage == Stage.FINISHED) return;
        try {
            if (serverFailure != null) throw new AssertionError("Server check failed", serverFailure);
            if (System.nanoTime() >= deadline) throw new AssertionError("Timed out at " + stage);
            frames++;
            switch (stage) {
                case START -> {
                    if (mc.getOverlay() != null || mc.screen == null || !(mc.screen instanceof TitleScreen)
                            && !mc.screen.getClass().getSimpleName().equals("AccessibilityOnboardingScreen")) return;
                    mc.options.pauseOnLostFocus = false;
                    mc.options.onboardAccessibility = false;
                    mc.options.save();
                    GameRules rules = new GameRules();
                    rules.getRule(GameRules.RULE_NATURAL_REGENERATION).set(false, null);
                    rules.getRule(GameRules.RULE_DOMOBSPAWNING).set(false, null);
                    mc.createWorldOpenFlows().createFreshLevel(world,
                            new LevelSettings(world, GameType.SURVIVAL, false, Difficulty.NORMAL, true, rules, WorldDataConfiguration.DEFAULT),
                            new WorldOptions(17, false, false),
                            access -> access.registryOrThrow(Registries.WORLD_PRESET).getHolderOrThrow(WorldPresets.FLAT).value().createWorldDimensions(),
                            new TitleScreen());
                    next(Stage.SELECTION);
                }
                case SELECTION -> {
                    if (mc.screen == null || !mc.screen.getClass().getSimpleName().equals("CharacterSelectionScreen")) return;
                    var search = mc.screen.children().stream().filter(EditBox.class::isInstance).map(EditBox.class::cast).findFirst().orElseThrow();
                    var confirm = mc.screen.children().stream().filter(Button.class::isInstance).map(Button.class::cast)
                            .filter(button -> button.getMessage().getContents() instanceof TranslatableContents text
                                    && text.getKey().equals("character.cube_tale_dimensional_rescue.confirm")).findFirst().orElseThrow();
                    search.setValue("Black Dragon Boss");
                    check("Black Dragon Boss is hidden from initial selection", !confirm.active);
                    search.setValue("");
                    confirm.onPress();
                    next(Stage.JOIN);
                }
                case JOIN -> {
                    if (!inWorld() || Characters.selectedId(mc.player).isEmpty()) return;
                    onServer(player -> {
                        player.setItemInHand(net.minecraft.world.InteractionHand.OFF_HAND, RescueItems.BLACK_DRAGON_TRANSFORMER.toStack());
                        RescueItems.BLACK_DRAGON_TRANSFORMER.get().use(player.level(), player, net.minecraft.world.InteractionHand.OFF_HAND);
                    });
                    next(Stage.EDIT_TARGET);
                }
                case EDIT_TARGET -> {
                    if (!(mc.screen instanceof com.xxttcrystal.cube_tale_dimensional_rescue.client.TransformerScreen)) return;
                    var input = mc.screen.children().stream().filter(EditBox.class::isInstance).map(EditBox.class::cast).findFirst().orElseThrow();
                    input.setValue(mc.player.getGameProfile().getName());
                    if (frames < 3) return;
                    try (var image = Screenshot.takeScreenshot(mc.getMainRenderTarget())) {
                        image.writeToFile(mc.gameDirectory.toPath().resolve("transformer-target.png"));
                    }
                    mc.screen.onClose();
                    next(Stage.TARGET_SAVED);
                }
                case TARGET_SAVED -> {
                    if (!mc.player.getGameProfile().getName().equals(com.xxttcrystal.cube_tale_dimensional_rescue.item.BlackDragonTransformer.targetName(mc.player.getOffhandItem()))) return;
                    check("Closing the transformer editor saves the name to the offhand stack", true);
                    if (Boolean.getBoolean("cubetale.dragonEntrancePreview")) {
                        onServer(DragonEntrancePreview::stage);
                        next(Stage.PREVIEW_READY);
                        return;
                    }
                    onServer(this::initialCombat);
                    mc.level.disconnect();
                    mc.disconnect(new TitleScreen());
                    next(Stage.REOPEN);
                }
                case PREVIEW_READY -> {
                    if (!DragonEntrancePreview.ready(mc) || frames < 25) return;
                    onServer(player -> {
                        RescueItems.BLACK_DRAGON_TRANSFORMER.get().use(player.level(), player, net.minecraft.world.InteractionHand.OFF_HAND);
                        check("Preview starts after a bound transformer assigns the target", Characters.selectedId(player).filter(BlackDragonBoss.ID::equals).isPresent());
                        player.setItemInHand(net.minecraft.world.InteractionHand.OFF_HAND, net.minecraft.world.item.ItemStack.EMPTY);
                    });
                    DragonEntrancePreview.begin(mc);
                    next(Stage.PREVIEW_CAPTURE);
                }
                case PREVIEW_CAPTURE -> {
                    if (DragonEntrancePreview.complete()) {
                        DragonEntrancePreview.restore(mc);
                        finish(null);
                    }
                }
                case REOPEN -> {
                    mc.createWorldOpenFlows().openWorld(world, () -> { throw new AssertionError("Could not reopen dragon smoke world"); });
                    next(Stage.REJOIN);
                }
                case REJOIN -> {
                    if (!inWorld() || PlayerForms.currentId(mc.player).filter(BlackDragonBoss.ROAR::equals).isEmpty()) return;
                    onServer(player -> {
                        check("profession and Roar survive world save and rejoin", Characters.selectedId(player).filter(BlackDragonBoss.ID::equals).isPresent());
                        check("rejoin restores profession and Roar attributes without stacking", player.getMaxHealth() == DRAGON_MAX_HEALTH
                                && near(player.getAttributeValue(Attributes.ATTACK_DAMAGE), DRAGON_ATTACK * 1.25)
                                && near(player.getAttributeValue(Attributes.SCALE), DRAGON_SCALE));
                        player.heal(50);
                        check("remaining lock survives rejoin", player.getHealth() == DRAGON_HALF_HEALTH);
                        postRejoinLockTick = player.server.getTickCount() + 40;
                        owner = player.getUUID();
                        startBleeding(player);
                        Mana.set(player, Mana.max(player));
                        check("real Healing cast starts while in Roar", SpellCaster.cast(player, ContentSpells.HEALING, CastSource.API, 1).succeeded());
                    });
                    next(Stage.COOLDOWN);
                }
                case COOLDOWN -> {
                    if (!inWorld() || frames < 30) return;
                    if (frames == 56) {
                        try (var screenshot = Screenshot.takeScreenshot(mc.getMainRenderTarget())) {
                            screenshot.writeToFile(mc.gameDirectory.toPath().resolve("dragon-roar-hud.png"));
                        }
                    }
                    onServer(player -> {
                        if (frames < 60 || player.server.getTickCount() < postRejoinLockTick
                                || recordedPulses == 0 || armoredTotal == 0 || SpellCaster.cooldown(player, ContentSpells.HEALING) == 0) return;
                        int cooldown = SpellCaster.cooldown(player, ContentSpells.HEALING);
                        check("resolved spell cooldown is approximately 450 ticks", cooldown > 390 && cooldown <= 450);
                        check("true bleeding pulses are one point per level and retain the attacker", matchingAttribution && bleedingTotal == recordedPulses);
                        check("ordinary armor does not mitigate bleeding", armoredTotal == bleedingTotal);
                        check("bleed does not refresh its own duration or the hit debuffs", bleedDuration(bleedingTarget) < 19_980
                                && Objects.requireNonNull(bleedingTarget.getEffect(MobEffects.WEAKNESS)).getDuration() < 290);
                        check("refresh preserves the first periodic hit at 20 ticks", firstPulse - bleedStart >= 19 && firstPulse - bleedStart <= 20);
                        float healthBeforeHeal = player.getHealth();
                        player.heal(20);
                        check("post-lock healing does not end Roar", healthBeforeHeal >= DRAGON_HALF_HEALTH
                                && player.getHealth() == Math.min(player.getMaxHealth(), healthBeforeHeal + 20) && hasRoar(player));
                        command(player, "form remove");
                        check("removing Roar leaves the profession's base 350 health and 2 attack", player.getMaxHealth() == DRAGON_MAX_HEALTH
                                && near(player.getAttributeValue(Attributes.ATTACK_DAMAGE), DRAGON_ATTACK));
                        player.setHealth(9);
                        check("manual form removal suppresses another phase change on this life", !hasRoar(player) && player.getHealth() == 9);
                        command(player, ROAR);
                        command(player, "character remove");
                        check("independently set Roar survives removing the profession", hasRoar(player));
                        check("removing the profession revokes only its health and attack bonuses", player.getMaxHealth() == 20
                                && near(player.getAttributeValue(Attributes.ATTACK_DAMAGE), 1.25));
                        command(player, "form remove");
                        command(player, DRAGON + " force");
                        check("reassigning the profession does not refresh the once-per-life trigger", !hasRoar(player) && player.getHealth() == DRAGON_MAX_HEALTH);
                        player.setHealth(9);
                        command(player, "character set " + Characters.EMPTY);
                        check("switching to Empty revokes the dragon's health and attack bonuses", Characters.selectedId(player).filter(Characters.EMPTY::equals).isPresent()
                                && player.getMaxHealth() == 20 && near(player.getAttributeValue(Attributes.ATTACK_DAMAGE), 1) && player.getHealth() == 9);
                        command(player, DRAGON + " force");
                        check("switching back restores base attributes and fills health", player.getMaxHealth() == DRAGON_MAX_HEALTH
                                && near(player.getAttributeValue(Attributes.ATTACK_DAMAGE), DRAGON_ATTACK) && player.getHealth() == DRAGON_MAX_HEALTH && !hasRoar(player));
                        next(Stage.BASE_SYNC);
                    });
                }
                case BASE_SYNC -> {
                    if (!inWorld() || Characters.selectedId(mc.player).filter(BlackDragonBoss.ID::equals).isEmpty()
                            || PlayerForms.currentId(mc.player).isPresent() || mc.player.getMaxHealth() != DRAGON_MAX_HEALTH
                            || !near(mc.player.getAttributeValue(Attributes.SCALE), DRAGON_SCALE)
                            || !near(mc.player.getBbHeight(), 1.8 * DRAGON_SCALE)
                            || !near(mc.player.getBbWidth(), 0.6 * DRAGON_SCALE)) return;
                    check("client synchronizes max health and ordinary standing hitbox", mc.player.getInventory().isEmpty());
                    onServer(player -> {
                        player.invulnerableTime = 0;
                        player.hurt(player.damageSources().fellOutOfWorld(), 40);
                        check("40 settled damage grants 20% damage amplification", near(rageMultiplier(player), 1.2));
                        player.invulnerableTime = 0;
                        player.hurt(player.damageSources().fellOutOfWorld(), 70);
                        check("Rage caps at 100 and prevents control", near(rageMultiplier(player), 1.5)
                                && com.xxttcrystal.cube_tale_magic_lib.api.effect.ActionRestrictions.controlImmune(player)
                                && !player.addEffect(new MobEffectInstance(ContentEffects.STUN, 20)));
                        rageHitTick = player.server.getTickCount();
                        next(Stage.RAGE_DRAIN);
                    });
                }
                case RAGE_DRAIN -> onServer(player -> {
                    if (player.server.getTickCount() - rageHitTick < 50) return;
                    double before = rageMultiplier(player);
                    check("Idle rage drains at one point per tick and loses immunity", before < 1.5 && before > 1.4
                            && !com.xxttcrystal.cube_tale_magic_lib.api.effect.ActionRestrictions.controlImmune(player));
                    player.invulnerableTime = 0;
                    player.hurt(player.damageSources().fellOutOfWorld(), 10);
                    check("Damage cannot refill rage during decay", near(before, rageMultiplier(player)));
                    next(Stage.RAGE_EMPTY);
                });
                case RAGE_EMPTY -> {
                    onServer(player -> {
                        if (rageMultiplier(player) > 1) return;
                        player.invulnerableTime = 0;
                        player.hurt(player.damageSources().fellOutOfWorld(), 10);
                        check("Rage can accumulate again after empty", near(rageMultiplier(player), 1.05));
                        command(player, "kill @s");
                        check("ordinary death proceeds after the lock expires", !player.isAlive());
                        next(Stage.DIED);
                    });
                }
                case DIED -> {
                    if (mc.player == null || mc.player.isAlive()) return;
                    mc.player.connection.send(new ServerboundClientCommandPacket(ServerboundClientCommandPacket.Action.PERFORM_RESPAWN));
                    next(Stage.RESPAWNED);
                }
                case RESPAWNED -> {
                    if (!inWorld() || !mc.player.isAlive()) return;
                    onServer(player -> {
                        check("respawn keeps the profession and clears old Roar", Characters.selectedId(player).filter(BlackDragonBoss.ID::equals).isPresent() && !hasRoar(player));
                        check("respawn restores all three profession attributes without stacking", player.getMaxHealth() == DRAGON_MAX_HEALTH
                                && player.getHealth() == DRAGON_MAX_HEALTH && near(player.getAttributeValue(Attributes.ATTACK_DAMAGE), DRAGON_ATTACK)
                                && near(player.getAttributeValue(Attributes.SCALE), DRAGON_SCALE));
                        player.invulnerableTime = 0;
                        player.hurt(player.damageSources().fellOutOfWorld(), DRAGON_MAX_HEALTH * 2);
                        check("void damage triggers a new phase on the next life", hasRoar(player) && player.getHealth() == DRAGON_HALF_HEALTH);
                        command(player, "character remove");
                        check("leaving the profession clears the automatically applied Roar", !hasRoar(player));
                        check("leaving the profession restores ordinary health, attack and scale", player.getMaxHealth() == 20
                                && player.getHealth() == 20 && near(player.getAttributeValue(Attributes.ATTACK_DAMAGE), 1)
                                && near(player.getAttributeValue(Attributes.SCALE), 1));
                        player.invulnerableTime = 0;
                        command(player, "kill @s");
                        check("removing the profession ends the live health lock", !player.isAlive());
                        next(Stage.FORTY_TICKS);
                    });
                }
                case FORTY_TICKS -> {
                    if (lockEnded) finish(null);
                    else if (mc.player != null && !mc.player.isAlive() && frames % 10 == 0) {
                        mc.player.connection.send(new ServerboundClientCommandPacket(ServerboundClientCommandPacket.Action.PERFORM_RESPAWN));
                    } else if (inWorld() && mc.player.isAlive() && frames > 15 && !lowHealthAssignmentStarted) {
                        onServer(player -> {
                            lowHealthAssignmentStarted = true;
                            player.getInventory().clearContent();
                            player.setHealth(8);
                            command(player, DRAGON + " force");
                            check("low-health assignment fills actual health", player.getHealth() == DRAGON_MAX_HEALTH);
                            player.setHealth(8);
                            triggerTick = player.server.getTickCount();
                            player.getInventory().clearContent();
                            armLock = true;
                        });
                    }
                }
                default -> { }
            }
        } catch (Throwable failure) {
            finish(failure);
        }
    }

    private void initialCombat(ServerPlayer player) {
        player.setHealth(18);
        commandRejected(player, DRAGON);
        commandRejected(player, DRAGON + " soft");
        check("default and soft commands reject the hidden profession", Characters.selectedId(player).filter(Characters.EMPTY::equals).isPresent());
        var speed = player.getAttributeValue(Attributes.MOVEMENT_SPEED);
        var attackSpeed = player.getAttributeValue(Attributes.ATTACK_SPEED);
        double mana = Mana.get(player);
        RescueItems.BLACK_DRAGON_TRANSFORMER.get().use(player.level(), player, net.minecraft.world.InteractionHand.OFF_HAND);
        check("Second transformer use assigns the saved target the Black Dragon profession", Characters.selectedId(player).filter(BlackDragonBoss.ID::equals).isPresent());
        check("force auto-equips Dragon God Armor set and grants Dragon God Sword",
                player.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.HEAD).is(RescueItems.DRAGON_GOD_HELMET.get())
                        && player.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.CHEST).is(RescueItems.DRAGON_GOD_CHESTPLATE.get())
                        && player.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.LEGS).is(RescueItems.DRAGON_GOD_LEGGINGS.get())
                        && player.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.FEET).is(RescueItems.DRAGON_GOD_BOOTS.get())
                        && player.getMainHandItem().is(RescueItems.DRAGON_GOD_SWORD.get()));
        player.getInventory().clearContent();
        check("force grants base 350 health and unarmed 2 attack with full health and preserved mana", player.getHealth() == DRAGON_MAX_HEALTH
                && player.getMaxHealth() == DRAGON_MAX_HEALTH && near(player.getAttributeValue(Attributes.ATTACK_DAMAGE), DRAGON_ATTACK)
                && Mana.get(player) == mana && player.getInventory().isEmpty());
        var standing = player.getDimensions(net.minecraft.world.entity.Pose.STANDING);
        check("profession uses normal standing dimensions on the server", near(player.getAttributeValue(Attributes.SCALE), DRAGON_SCALE)
                && near(standing.height(), 1.8 * DRAGON_SCALE) && near(standing.width(), 0.6 * DRAGON_SCALE));
        player.setHealth(300);
        var damage = player.getAttributeValue(Attributes.ATTACK_DAMAGE);
        Cow enemy = cow(player, 0);
        enemy.hurt(player.damageSources().playerAttack(player), 1);
        check("normal hit applies Weakness I and Slowness I for 15 seconds", enemy.hasEffect(MobEffects.WEAKNESS)
                && enemy.hasEffect(MobEffects.MOVEMENT_SLOWDOWN) && enemy.getEffect(MobEffects.WEAKNESS).getAmplifier() == 0
                && enemy.getEffect(MobEffects.WEAKNESS).getDuration() == 300 && enemy.getEffect(MobEffects.MOVEMENT_SLOWDOWN).getDuration() == 300);
        check("ordinary phase does not bleed", bleedDuration(enemy) == 0);
        Cow ally = cow(player, 0);
        var scoreboard = player.getScoreboard();
        var team = scoreboard.addPlayerTeam("smoke_dragons");
        scoreboard.addPlayerToTeam(player.getScoreboardName(), team);
        scoreboard.addPlayerToTeam(ally.getScoreboardName(), team);
        ally.hurt(player.damageSources().playerAttack(player), 1);
        check("allies do not receive hit debuffs", ally.getHealth() < ally.getMaxHealth() && !ally.hasEffect(MobEffects.WEAKNESS));
        SpellCaster.setCooldown(player, ContentSpells.RIPPLE, 100);
        player.invulnerableTime = 0;
        command(player, "kill @s");
        check("first lethally crossing hit is capped at exactly half health", player.isAlive() && player.getHealth() == DRAGON_HALF_HEALTH && hasRoar(player));
        check("Roar scales attack, movement and attack speed by 25%", near(player.getAttributeValue(Attributes.ATTACK_DAMAGE), damage * 1.25)
                && near(player.getAttributeValue(Attributes.MOVEMENT_SPEED), speed * 1.25)
                && near(player.getAttributeValue(Attributes.ATTACK_SPEED), attackSpeed * 1.25));
        check("Roar scales new cooldowns by 0.75 without changing an existing cooldown", ModAttributes.value(player, "cooldown_multiplier") == 0.75
                && SpellCaster.cooldown(player, ContentSpells.RIPPLE) == 100);
        player.heal(100);
        player.setHealth(5);
        player.setHealth(DRAGON_MAX_HEALTH);
        check("locked health resists healing and direct writes", player.getHealth() == DRAGON_HALF_HEALTH);
        player.addEffect(new MobEffectInstance(ContentEffects.BLEEDING, 40));
        for (int tick = 0; tick < 20; tick++) ContentEffects.BLEEDING.get().applyEffectTick(player, 0);
        player.removeEffect(ContentEffects.BLEEDING);
        check("locked health resists direct bleeding", player.getHealth() == DRAGON_HALF_HEALTH);
        player.invulnerableTime = 0;
        player.hurt(DamageHelper.source(player.level(), ModDamageTypes.TRUE), DRAGON_MAX_HEALTH);
        player.invulnerableTime = 0;
        command(player, "kill @s");
        check("locked health resists true damage and a repeat kill command", player.getHealth() == DRAGON_HALF_HEALTH && player.isAlive());
        var overworld = player.serverLevel();
        var position = player.position();
        var nether = Objects.requireNonNull(player.server.getLevel(Level.NETHER));
        player.teleportTo(nether, 0, 90, 0, 0, 0);
        player.heal(10);
        check("changing dimensions preserves Roar and remaining lock", player.level() == nether && hasRoar(player) && player.getHealth() == DRAGON_HALF_HEALTH);
        player.teleportTo(overworld, position.x, position.y, position.z, 0, 0);
    }

    private void startBleeding(ServerPlayer player) {
        for (Vec3 motion : List.of(Vec3.ZERO, new Vec3(0.24, -0.12, 0.08))) {
            Cow probe = cow(player, 0);
            probe.setOnGround(true);
            probe.setDeltaMovement(motion);
            probe.hurtMarked = false;
            float before = probe.getHealth();
            BleedingEffect.apply(probe, player, OffensiveSnapshot.capture(player), 40);
            for (int tick = 0; tick < 20; tick++) ContentEffects.BLEEDING.get().applyEffectTick(probe, 0);
            check("Bleeding deals damage and preserves velocity " + motion,
                    probe.getHealth() == before - 1 && probe.getDeltaMovement().equals(motion) && !probe.hurtMarked);
            probe.discard();
        }
        bleedingTarget = cow(player, 0);
        var arrow = Objects.requireNonNull(EntityType.ARROW.create(player.level()));
        arrow.setOwner(player);
        bleedingTarget.setAbsorptionAmount(4);
        bleedStart = player.level().getGameTime();
        bleedingTarget.hurt(player.damageSources().arrow(arrow, player), 1);
        check("a projectile that only consumes absorption applies Bleeding I for 999 seconds",
                bleedingTarget.getHealth() == bleedingTarget.getMaxHealth() && bleedingTarget.getAbsorptionAmount() < 4 && bleedDuration(bleedingTarget) == 19_980);
        bleedingTarget.setAbsorptionAmount(0);
        armoredTarget = cow(player, 20);
        var attributed = DamageHelper.source(player.level(), ModDamageTypes.PHYSICAL, null, null, null, null, OffensiveSnapshot.capture(player));
        armoredTarget.hurt(attributed, 2);
        check("a delayed hit can resolve the attacker from the saved snapshot", bleedDuration(armoredTarget) == 19_980);
        Cow stronger = cow(player, 0);
        stronger.addEffect(new MobEffectInstance(ContentEffects.BLEEDING, 60, 1));
        stronger.hurt(player.damageSources().playerAttack(player), 1);
        check("a stronger bleed is not overwritten", stronger.getEffect(ContentEffects.BLEEDING).getAmplifier() == 1 && bleedDuration(stronger) == 60);
    }

    private static double rageMultiplier(ServerPlayer player) {
        return player.getAttributeValue(com.xxttcrystal.cube_tale_magic_lib.registry.ModAttributes.get("final_damage_multiplier"));
    }

    private static Cow cow(ServerPlayer player, double armor) {
        var cow = Objects.requireNonNull(EntityType.COW.create(player.level()));
        cow.setNoAi(true);
        cow.moveTo(player.getX() + 3, player.getY(), player.getZ() + 2, 0, 0);
        Objects.requireNonNull(cow.getAttribute(Attributes.ARMOR)).setBaseValue(armor);
        Objects.requireNonNull(cow.getAttribute(Attributes.MAX_ABSORPTION)).setBaseValue(4);
        player.serverLevel().addFreshEntity(cow);
        return cow;
    }

    private static int bleedDuration(Cow cow) {
        var effect = cow.getEffect(ContentEffects.BLEEDING);
        return effect == null ? 0 : effect.getDuration();
    }

    private static boolean hasRoar(ServerPlayer player) { return PlayerForms.currentId(player).filter(BlackDragonBoss.ROAR::equals).isPresent(); }
    private static boolean near(double actual, double expected) { return Math.abs(actual - expected) < 0.0001; }
    private boolean inWorld() { return mc.player != null && mc.getSingleplayerServer() != null && mc.screen == null; }

    private void command(ServerPlayer player, String input) {
        try {
            if (execute(player, input) == 0) throw new AssertionError("Command returned zero: " + input);
        } catch (CommandSyntaxException failure) {
            throw new AssertionError(input, failure);
        }
    }

    private void commandRejected(ServerPlayer player, String input) {
        try {
            execute(player, input);
        } catch (CommandSyntaxException expected) {
            return;
        }
        throw new AssertionError("Unexpected command success: " + input);
    }

    private static int execute(ServerPlayer player, String input) throws CommandSyntaxException {
        return player.server.getCommands().getDispatcher().execute(input, player.createCommandSourceStack().withPermission(2));
    }

    private void onServer(Consumer<ServerPlayer> action) {
        var server = Objects.requireNonNull(mc.getSingleplayerServer());
        UUID playerId = mc.player.getUUID();
        server.submit(() -> action.accept(Objects.requireNonNull(server.getPlayerList().getPlayer(playerId)))).join();
    }

    private void next(Stage next) { stage = next; frames = 0; }

    private void check(String name, boolean passed) {
        if (!passed) throw new AssertionError(name);
        if (!checks.contains(name)) {
            checks.add(name);
            LogUtils.getLogger().info("Black Dragon smoke PASS: {}", name);
        }
    }

    private void finish(Throwable failure) {
        if (failure != null) LogUtils.getLogger().error("Black Dragon smoke failed at {}", stage, failure);
        var report = Map.of("status", failure == null ? "passed" : "failed", "stage", stage.name(), "checks", checks,
                "failure", failure == null ? "" : failure.toString());
        stage = Stage.FINISHED;
        try (var writer = Files.newBufferedWriter(mc.gameDirectory.toPath().resolve("black-dragon-report.json"))) {
            new GsonBuilder().setPrettyPrinting().create().toJson(report, writer);
        } catch (Exception error) {
            LogUtils.getLogger().error("Cannot write Black Dragon smoke report", error);
        }
        if (mc.level != null) mc.level.disconnect();
        if (mc.getSingleplayerServer() != null) mc.disconnect(new TitleScreen());
        mc.stop();
    }
}
