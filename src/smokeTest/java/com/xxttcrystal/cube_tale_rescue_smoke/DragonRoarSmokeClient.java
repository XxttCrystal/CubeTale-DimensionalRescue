package com.xxttcrystal.cube_tale_rescue_smoke;

import com.google.gson.GsonBuilder;
import com.mojang.logging.LogUtils;
import com.xxttcrystal.cube_magic_content.registry.ContentEffects;
import com.xxttcrystal.cube_magic_content.registry.ContentSpells;
import com.xxttcrystal.cube_magic_content.spell.DragonRoarSpell;
import com.xxttcrystal.cube_tale_dimensional_rescue.api.Characters;
import com.xxttcrystal.cube_tale_dimensional_rescue.character.BlackDragonBoss;
import com.xxttcrystal.cube_tale_magic_lib.api.combat.ProjectileCombat;
import com.xxttcrystal.cube_tale_magic_lib.api.effect.ActionRestrictions;
import com.xxttcrystal.cube_tale_magic_lib.api.form.PlayerForms;
import com.xxttcrystal.cube_tale_magic_lib.api.spell.CastSource;
import com.xxttcrystal.cube_tale_magic_lib.api.spell.CharacterSkills;
import com.xxttcrystal.cube_tale_magic_lib.api.spell.SpellCaster;
import com.xxttcrystal.cube_tale_magic_lib.client.spell.SpellIcons;
import com.xxttcrystal.cube_tale_magic_lib.mana.Mana;
import com.xxttcrystal.cube_tale_magic_lib.registry.ModAttributes;
import com.xxttcrystal.cube_tale_magic_lib.registry.ModItems;
import com.xxttcrystal.cube_tale_magic_lib.registry.Spells;
import com.xxttcrystal.cube_tale_magic_lib.spell.ActiveSpellSlots;
import com.xxttcrystal.cube_tale_magic_lib.spell.SpellPipeline;
import com.xxttcrystal.cube_tale_magic_lib.spell.SpellSlots;
import com.xxttcrystal.cube_tale_magic_lib.spell.cast.CastInput;
import com.xxttcrystal.cube_tale_magic_lib.spell.knowledge.SpellKnowledge;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.Cow;
import net.minecraft.world.entity.projectile.Snowball;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

@EventBusSubscriber(modid = CharacterSmokeFixtures.MOD_ID, value = Dist.CLIENT)
public final class DragonRoarSmokeClient {
    private static final int SLOT = ActiveSpellSlots.CHARACTER_START;
    private static DragonRoarSmokeClient suite;
    private final Minecraft mc = Minecraft.getInstance();
    private final ArrayList<String> checks = new ArrayList<>();
    private final long deadline = System.nanoTime() + 180_000_000_000L;
    private int stage;
    private UUID oldRevision;
    private Cow forward;
    private Cow nearby;
    private Cow ally;
    private Cow outside;
    private double baseSpeed;
    private double baseAttack;
    private double baseMana;
    private Snowball existing;
    private double normalRoll;
    private int screenshotWait;

    @SubscribeEvent
    public static void tick(ClientTickEvent.Post event) {
        if (!Boolean.getBoolean("cubetale.dragonRoarSmoke")) return;
        if (suite == null) suite = new DragonRoarSmokeClient();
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
                    String world = "dragon-roar-" + UUID.randomUUID();
                    GameRules rules = new GameRules();
                    rules.getRule(GameRules.RULE_DOMOBSPAWNING).set(false, null);
                    mc.createWorldOpenFlows().createFreshLevel(world,
                            new LevelSettings(world, GameType.SURVIVAL, false, Difficulty.NORMAL, true, rules, WorldDataConfiguration.DEFAULT),
                            new WorldOptions(17, false, false),
                            access -> access.registryOrThrow(Registries.WORLD_PRESET).getHolderOrThrow(WorldPresets.FLAT).value().createWorldDimensions(),
                            new TitleScreen());
                    stage++;
                }
                case 1 -> {
                    if (mc.screen == null || !mc.screen.getClass().getSimpleName().equals("CharacterSelectionScreen")) return;
                    mc.screen.children().stream().filter(Button.class::isInstance).map(Button.class::cast)
                            .filter(button -> button.getMessage().getContents() instanceof TranslatableContents text
                                    && text.getKey().equals("character.cube_tale_dimensional_rescue.confirm"))
                            .findFirst().orElseThrow().onPress();
                    stage++;
                }
                case 2 -> {
                    if (mc.screen != null || mc.player == null || Characters.selectedId(mc.player).isEmpty()) return;
                    onServer(this::prepare);
                    stage++;
                }
                case 3 -> {
                    if (!Characters.selectedId(mc.player).filter(BlackDragonBoss.ID::equals).isPresent()) return;
                    check("fixed level-one skill and original spell icon are synchronized", ActiveSpellSlots.entry(mc.player, SLOT)
                            .filter(slot -> slot.characterSkill() && slot.level(mc.player, ContentSpells.DRAGON_ROAR.get()) == 1).isPresent()
                            && SpellIcons.texture(ContentSpells.DRAGON_ROAR.get()).getPath().endsWith("/dragon_roar.png"));
                    SpellSlots.requestSelect(mc.player, SLOT);
                    stage++;
                }
                case 4 -> {
                    if (ActiveSpellSlots.selected(mc.player) != SLOT) return;
                    var rollKey = rollKey();
                    check("Combat Roll defaults to Left Alt and the spell wheel keeps R", rollKey.getDefaultKey().getValue() == 342
                            && com.xxttcrystal.cube_tale_magic_lib.client.spell.SpellKeys.WHEEL.getDefaultKey().getValue() == 82);
                    normalRoll = rollImpulse(rollKey);
                    check("Combat Roll applies real movement in a clear area", normalRoll > 0);
                    CastInput.sendPress(mc.player, CastInput.Trigger.KEY);
                    stage++;
                }
                case 5 -> onServer(player -> {
                    if (SpellPipeline.cooldown(player, ContentSpells.DRAGON_ROAR) == 0) return;
                    verifyCast(player);
                    stage++;
                });
                case 6 -> {
                    if (!ActionRestrictions.stunned(mc.player)) return;
                    check("stun and fear reached the client", near(ActionRestrictions.rollMultiplier(mc.player), 0.5));
                    check("stun cancels the live roll and prevents a new impulse", !rolling() && near(rollImpulse(rollKey()), 0));

                    stage++;
                }
                case 7 -> {
                    if (ActionRestrictions.stunned(mc.player)) return;
                    check("Combat Roll applies exactly half the actual impulse under Dragon Fear", near(rollImpulse(rollKey()), normalRoll * 0.5));
                    PacketDistributor.sendToServer(new CastInput.CastPayload(true, CastInput.Trigger.KEY, 0, oldRevision));
                    stage++;
                }
                case 8 -> {
                    onServer(player -> {
                        check("stun expires without removing fear", !ActionRestrictions.stunned(player) && player.hasEffect(ContentEffects.DRAGON_FEAR));
                        check("an old assignment request did not cast", SpellPipeline.cooldown(player, ContentSpells.DRAGON_ROAR) == 0);
                        player.removeEffect(ContentEffects.DRAGON_FEAR);
                        PlayerForms.set(player, BlackDragonBoss.ROAR);
                        check("Dragon Roar form applies the 180 tick cooldown", CastInput.cast(player, CastInput.Trigger.KEY).succeeded()
                                && SpellPipeline.cooldown(player, ContentSpells.DRAGON_ROAR) == 180);
                    });
                    stage++;
                }
                case 9 -> {
                    if (PlayerForms.currentId(mc.player).filter(BlackDragonBoss.ROAR::equals).isEmpty()) return;
                    var wheel = new com.xxttcrystal.cube_tale_magic_lib.client.spell.SpellWheelScreen(null, java.util.List.of(SLOT), SLOT);
                    wheel.forceHover(0);
                    mc.setScreen(wheel);
                    stage++;
                }
                case 10 -> {
                    if (screenshotWait++ < 4) return;
                    check("right click on the fixed wheel slot opens Dragon Roar details", mc.screen.mouseClicked(0, 0, 1)
                            && mc.screen instanceof com.xxttcrystal.cube_tale_magic_lib.client.codex.SpellCodexScreen details
                            && details.spell().value() == ContentSpells.DRAGON_ROAR.get());
                    screenshotWait = 0;
                    stage++;
                }
                case 11 -> {
                    if (screenshotWait++ < 4) return;
                    try (var screenshot = net.minecraft.client.Screenshot.takeScreenshot(mc.getMainRenderTarget())) {
                        screenshot.writeToFile(mc.gameDirectory.toPath().resolve("dragon-roar-details.png"));
                    }
                    finish(null);
                }
                default -> throw new AssertionError("Unknown stage " + stage);
            }
        } catch (Throwable failure) {
            finish(failure);
        }
    }

    private void prepare(ServerPlayer player) {
        var spell = ContentSpells.DRAGON_ROAR;
        command(player, "gamemode creative");
        check("the public catalog, ordinary slots and creative knowledge hide Dragon Roar", !Spells.isPublic(spell.getId())
                && !SpellKnowledge.knows(player, spell.get()) && !SpellKnowledge.known(player).contains(spell.getId()));
        check("a crafted skill codex exposes no spell", ModItems.spellOf(ModItems.withSpell(ModItems.SPELL_CODEX.get(), spell, 1)).isEmpty());
        for (CastSource source : CastSource.values()) {
            check("non-owner rejected from " + source, !SpellCaster.cast(player, spell, source, 1).succeeded());
        }
        check("non-owner has no fixed slot", ActiveSpellSlots.entry(player, SLOT).isEmpty());
        command(player, "gamemode survival");
        command(player, "character set " + BlackDragonBoss.ID + " force");
        player.getInventory().clearContent();
        player.setHealth(player.getMaxHealth());
        player.setYRot(0);
        player.connection.teleport(player.getX(), player.getY(), player.getZ(), 0, 0);
        forward = cow(player, 0, 5);
        nearby = cow(player, 0, -2.5);
        ally = cow(player, 0, 2);
        outside = cow(player, 4, 1);
        var scoreboard = player.level().getScoreboard();
        var team = scoreboard.addPlayerTeam("roar_smoke");
        scoreboard.addPlayerToTeam(player.getScoreboardName(), team);
        scoreboard.addPlayerToTeam(ally.getScoreboardName(), team);
        player.serverLevel().setBlockAndUpdate(player.blockPosition().offset(0, 0, 3), Blocks.STONE.defaultBlockState());
        player.serverLevel().setBlockAndUpdate(player.blockPosition().offset(0, 1, 3), Blocks.STONE.defaultBlockState());
        baseSpeed = forward.getAttributeValue(Attributes.MOVEMENT_SPEED);
        baseAttack = player.getAttributeValue(Attributes.ATTACK_DAMAGE);
        Mana.set(player, Mana.max(player));
        baseMana = Mana.get(player);
        forward.getAttribute(ModAttributes.get("crit_chance")).setBaseValue(0.4);
        existing = projectile(forward);
        check("inclusive circle and vertical boundaries", DragonRoarSpell.hits(Vec3.ZERO, new Vec3(0, 0, 1), new AABB(-3, 2.5, 0, -3, 3, 0)));
        double edge = 5 * Math.tan(Math.toRadians(21));
        check("sector tests hitbox edge at 21 degrees, including exact boundary", DragonRoarSpell.hits(Vec3.ZERO, new Vec3(0, 0, 1), new AABB(edge, 0, 5, edge + 1, 1, 5)));
        check("sector rejects hitboxes outside angle, radius and height", !DragonRoarSpell.hits(Vec3.ZERO, new Vec3(0, 0, 1), new AABB(edge + 0.01, 0, 5, edge + 1, 1, 5))
                && !DragonRoarSpell.hits(Vec3.ZERO, new Vec3(0, 0, 1), new AABB(0, 0, 6.01, 1, 1, 7))
                && !DragonRoarSpell.hits(Vec3.ZERO, new Vec3(0, 0, 1), new AABB(0, 2.51, 0, 1, 3, 1)));
    }

    private void verifyCast(ServerPlayer player) {
        var spell = ContentSpells.DRAGON_ROAR;
        int cooldown = SpellPipeline.cooldown(player, spell);
        check("unarmed cast uses no mana and starts a 240 tick cooldown", cooldown <= 240 && cooldown > 200 && near(Mana.get(player), baseMana));
        check("a solid wall does not protect the enemy in front", forward.hasEffect(ContentEffects.STUN) && forward.hasEffect(ContentEffects.DRAGON_FEAR));
        check("the circle hits behind while allies, the caster and outside targets are excluded", nearby.hasEffect(ContentEffects.STUN)
                && !ally.hasEffect(ContentEffects.STUN) && !player.hasEffect(ContentEffects.STUN) && !outside.hasEffect(ContentEffects.STUN));
        check("fear uses final movement and critical multipliers", near(forward.getAttributeValue(Attributes.MOVEMENT_SPEED), baseSpeed * 0.65)
                && near(ModAttributes.value(forward, "crit_chance"), 0.2));
        check("fear halves new projectile and roll speed and preserves previously launched velocity", near(projectile(forward).getDeltaMovement().length(), 1)
                && near(existing.getDeltaMovement().length(), 2) && near(ActionRestrictions.rollMultiplier(forward), 0.5));
        oldRevision = CharacterSkills.inputRevision(player);
        command(player, "character remove");
        check("losing the character immediately removes the skill and its cast access", !ActiveSpellSlots.visible(player).contains(SLOT)
                && !SpellCaster.cast(player, spell, CastSource.PLAYER, 1).succeeded());
        command(player, "character set " + BlackDragonBoss.ID + " force");
        check("reassignment preserves cooldown and invalidates previously queued input", SpellPipeline.cooldown(player, spell) == cooldown
                && !CharacterSkills.inputRevision(player).equals(oldRevision));
        SpellPipeline.setCooldown(player, spell, 0);
        check("ongoing item use and casting are interrupted by stun", beginAndStun(player));
        player.addEffect(new MobEffectInstance(ContentEffects.DRAGON_FEAR, 120));
        check("fear scales attack damage by 0.8", near(player.getAttributeValue(Attributes.ATTACK_DAMAGE), baseAttack * 0.8));
        float health = outside.getHealth();
        player.attack(outside);
        check("the server rejects direct melee attacks from stunned players", outside.getHealth() == health);
        Vec3 start = player.position();
        player.connection.handleMovePlayer(new ServerboundMovePlayerPacket.PosRot(start.x + 2, start.y + 1, start.z, 45, 10, false));
        check("server rejects movement and jump while still accepting look", player.position().equals(start)
                && player.getYRot() == 45 && player.getXRot() == 10);
    }

    private static boolean beginAndStun(ServerPlayer player) {
        player.getInventory().setItem(player.getInventory().selected, Items.BOW.getDefaultInstance());
        player.startUsingItem(net.minecraft.world.InteractionHand.MAIN_HAND);
        if (!player.isUsingItem() || !SpellCaster.cast(player, ContentSpells.HEALING, CastSource.COMMAND, 1).succeeded()) return false;
        player.addEffect(new MobEffectInstance(ContentEffects.STUN, 20));
        player.getInventory().setItem(player.getInventory().selected, net.minecraft.world.item.ItemStack.EMPTY);
        return !player.isUsingItem() && SpellCaster.activeCast(player).isEmpty()
                && !SpellCaster.cast(player, ContentSpells.DRAGON_ROAR, CastSource.PLAYER, 1).succeeded();
    }

    private static net.minecraft.client.KeyMapping rollKey() throws ReflectiveOperationException {
        return (net.minecraft.client.KeyMapping) Class.forName("net.combat_roll.client.Keybindings").getField("roll").get(null);
    }

    private Object rollManager() throws ReflectiveOperationException {
        return Class.forName("net.combat_roll.internals.RollingEntity").getMethod("getRollManager").invoke(mc.player);
    }

    private boolean rolling() throws ReflectiveOperationException {
        Object manager = rollManager();
        return (boolean) manager.getClass().getMethod("isRolling").invoke(manager);
    }

    private double rollImpulse(net.minecraft.client.KeyMapping key) throws ReflectiveOperationException {
        Object manager = rollManager();
        var count = manager.getClass().getDeclaredField("availableRolls");
        count.setAccessible(true);
        count.setInt(manager, 1);
        var method = Minecraft.class.getDeclaredMethod("tryRolling");
        method.setAccessible(true);
        var player = mc.player;
        Vec3 velocity = player.getDeltaMovement();
        boolean grounded = player.onGround();
        player.setOnGround(true);
        key.setDown(true);
        try {
            method.invoke(mc);
            return player.getDeltaMovement().subtract(velocity).horizontalDistance();
        } finally {
            key.setDown(false);
            player.setOnGround(grounded);
            player.setDeltaMovement(velocity);
        }
    }

    private static Snowball projectile(Cow target) {
        Snowball snowball = new Snowball(target.level(), target);
        snowball.setDeltaMovement(0, 0, 2);
        ProjectileCombat.launch(snowball);
        return snowball;
    }

    private static Cow cow(ServerPlayer player, double dx, double dz) {
        Cow cow = EntityType.COW.create(player.serverLevel());
        cow.moveTo(player.getX() + dx, player.getY(), player.getZ() + dz, 0, 0);
        cow.setNoAi(true);
        player.serverLevel().addFreshEntity(cow);
        return cow;
    }

    private void onServer(Consumer<ServerPlayer> run) {
        var server = mc.getSingleplayerServer();
        UUID id = mc.player.getUUID();
        server.submit(() -> run.accept(server.getPlayerList().getPlayer(id))).join();
    }

    private static void command(ServerPlayer player, String input) {
        try {
            player.server.getCommands().getDispatcher().execute(input, player.createCommandSourceStack().withPermission(2));
        } catch (Exception failure) {
            throw new AssertionError(input, failure);
        }
    }

    private static boolean near(double actual, double expected) { return Math.abs(actual - expected) < 0.0001; }

    private void check(String name, boolean passed) {
        if (!passed) throw new AssertionError(name);
        checks.add(name);
        LogUtils.getLogger().info("Dragon Roar smoke PASS: {}", name);
    }

    private void finish(Throwable failure) {
        if (failure != null) LogUtils.getLogger().error("Dragon Roar smoke failed at {}", stage, failure);
        var report = Map.of("status", failure == null ? "passed" : "failed", "stage", stage, "checks", checks,
                "failure", failure == null ? "" : failure.toString());
        stage = -1;
        try (var writer = Files.newBufferedWriter(mc.gameDirectory.toPath().resolve("dragon-roar-report.json"))) {
            new GsonBuilder().setPrettyPrinting().create().toJson(report, writer);
        } catch (Exception error) {
            LogUtils.getLogger().error("Cannot write Dragon Roar smoke report", error);
        }
        if (mc.level != null) mc.level.disconnect();
        if (mc.getSingleplayerServer() != null) mc.disconnect(new TitleScreen());
        mc.stop();
    }
}
