package com.xxttcrystal.cube_tale_rescue_smoke;

import com.mojang.logging.LogUtils;
import com.xxttcrystal.cube_tale_dimensional_rescue.api.Characters;
import com.xxttcrystal.cube_tale_dimensional_rescue.client.RollFeedback;
import com.xxttcrystal.cube_tale_magic_lib.combat.CombatRollProtection;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Collection;
import java.util.UUID;
import net.combat_roll.CombatRollMod;
import net.combat_roll.client.Keybindings;
import net.combat_roll.internals.RollingEntity;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.tutorial.TutorialSteps;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.level.*;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.sound.PlaySoundEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

@EventBusSubscriber(modid = CharacterSmokeFixtures.MOD_ID, value = Dist.CLIENT)
public final class RollSmokeClient {
    private static final ArrayList<String> checks = new ArrayList<>();
    private static volatile Throwable failure;
    private static volatile int trial, completed;
    private static int stage, ticks, sounds;
    private static long deadline;
    private static final float BASE = 3.95f;

    private static void check(boolean ok, String label) {
        if (!ok) throw new AssertionError(label);
        checks.add(label);
    }

    @SubscribeEvent public static void sound(PlaySoundEvent event) {
        if (trial > 0 && event.getSound() != null && event.getSound().getLocation().toString()
                .equals("cube_tale_dimensional_rescue:roll_dodge")) sounds++;
    }

    @SubscribeEvent public static void server(ServerTickEvent.Post event) {
        if (trial <= completed || failure != null) return;
        try {
            var player = event.getServer().getPlayerList().getPlayers().getFirst();
            if (CombatRollProtection.remaining(player) == 0) return;
            verify(player);
            completed = trial;
        } catch (Throwable t) { failure = t; }
    }

    private static void verify(ServerPlayer p) {
        var food = p.getFoodData();
        float cost = CombatRollMod.config.exhaust_on_roll;
        float start = trial == 4 ? 1 : BASE;
        check(Math.abs(food.getExhaustionLevel() - start - cost) < .001, "paid configured cost " + trial);
        if (trial == 2) return;
        if (trial == 3) {
            CombatRollProtection.interrupt(p);
            p.getAbilities().invulnerable = true;
            try { p.hurt(p.damageSources().generic(), 1); }
            finally { p.getAbilities().invulnerable = false; }
            check(food.getExhaustionLevel() > BASE, "unrelated immunity keeps cost");
            return;
        }
        p.hurt(p.damageSources().generic(), 0);
        check(food.getExhaustionLevel() > start, "zero damage keeps cost");
        check(food.getSaturationLevel() == 5, "no early hunger threshold loss");
        float hp = p.getHealth();
        check(!p.hurt(p.damageSources().generic(), 3) && p.getHealth() == hp, "blocked by roll " + trial);
        check(Math.abs(food.getExhaustionLevel() - start) < .001, "refunded " + trial);
        if (trial == 1) {
            p.causeFoodExhaustion(.25f);
            check(!p.hurt(p.damageSources().generic(), 4), "second block in same roll");
            check(Math.abs(food.getExhaustionLevel() - BASE - .25f) < .001, "unrelated cost retained");
        }
    }

    private static int echoes() throws Exception {
        var f = RollFeedback.class.getDeclaredField("ECHOES");
        f.setAccessible(true);
        return ((Collection<?>) f.get(null)).size();
    }

    private static void roll(Minecraft mc) throws Exception {
        var manager = ((RollingEntity) mc.player).getRollManager();
        var count = manager.getClass().getDeclaredField("availableRolls");
        count.setAccessible(true);
        count.setInt(manager, 1);
        var method = Minecraft.class.getDeclaredMethod("tryRolling");
        method.setAccessible(true);
        mc.player.input.leftImpulse = 1;
        Keybindings.roll.setDown(true);
        try { method.invoke(mc); }
        finally {
            Keybindings.roll.setDown(false);
            mc.player.input.leftImpulse = 0;
        }
        check(count.getInt(manager) == 0, "client paid one roll " + trial);
    }

    @SubscribeEvent public static void tick(ClientTickEvent.Post event) {
        if (!Boolean.getBoolean("cubetale.rollSmoke") || stage < 0) return;
        var mc = Minecraft.getInstance();
        if (deadline == 0) deadline = System.nanoTime() + 180_000_000_000L;
        try {
            if (failure != null) throw failure;
            if (System.nanoTime() > deadline || stage == 4 && ticks > 80) throw new AssertionError("timeout " + stage + "/" + trial);
            ticks++;
            switch (stage) {
                case 0 -> {
                    if (mc.getOverlay() != null || mc.screen == null || !(mc.screen instanceof TitleScreen)
                            && !mc.screen.getClass().getSimpleName().equals("AccessibilityOnboardingScreen")) return;
                    mc.options.pauseOnLostFocus = false;
                    mc.options.onboardAccessibility = false;
                    mc.options.guiScale().set(2);
                    mc.resizeDisplay();
                    mc.getTutorial().setStep(TutorialSteps.NONE);
                    var rules = new GameRules();
                    rules.getRule(GameRules.RULE_DOMOBSPAWNING).set(false, null);
                    rules.getRule(GameRules.RULE_NATURAL_REGENERATION).set(false, null);
                    mc.createWorldOpenFlows().createFreshLevel("roll-" + UUID.randomUUID(),
                            new LevelSettings("roll", GameType.SURVIVAL, false, Difficulty.NORMAL, true, rules,
                                    WorldDataConfiguration.DEFAULT), new WorldOptions(17, false, false),
                            a -> a.registryOrThrow(Registries.WORLD_PRESET).getHolderOrThrow(WorldPresets.FLAT)
                                    .value().createWorldDimensions(), new TitleScreen());
                    stage++;
                }
                case 1 -> {
                    if (mc.screen == null || !mc.screen.getClass().getSimpleName().equals("CharacterSelectionScreen")) return;
                    mc.screen.children().stream().filter(Button.class::isInstance).map(Button.class::cast)
                            .filter(b -> b.getMessage().getContents() instanceof TranslatableContents c && c.getKey().endsWith(".confirm"))
                            .findFirst().orElseThrow().onPress();
                    stage++;
                }
                case 2 -> {
                    if (mc.screen != null || mc.player == null || Characters.selectedId(mc.player).isEmpty()) return;
                    mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
                    ticks = 0;
                    stage++;
                }
                case 3 -> {
                    if (ticks < (trial == 0 ? 85 : 24) || !mc.player.onGround()) return;
                    var server = mc.getSingleplayerServer();
                    server.submit(() -> {
                        var p = server.getPlayerList().getPlayers().getFirst();
                        var food = p.getFoodData();
                        if (trial == 2) check(food.getSaturationLevel() == 4 && food.getExhaustionLevel() < .2,
                                "miss settles threshold after window");
                        food.setExhaustion(trial == 3 ? 1 : BASE);
                        food.setSaturation(5);
                    }).join();
                    check(echoes() == 0, "expired echoes before roll " + (trial + 1));
                    trial++;
                    roll(mc);
                    ticks = 0;
                    stage++;
                }
                case 4 -> {
                    if (completed != trial) return;
                    int expected = trial == 4 ? 3 : 2;
                    if (sounds < expected || ticks < 3) return;
                    check(sounds == expected, "one sound per block " + trial);
                    check(echoes() == (trial == 1 ? 2 : trial == 4 ? 1 : 0), "one snapshot per block " + trial);
                    if (trial == 1 || trial == 4) {
                        try (var image = Screenshot.takeScreenshot(mc.getMainRenderTarget())) {
                            image.writeToFile(mc.gameDirectory.toPath().resolve("roll-" + trial + ".png"));
                        }
                    }
                    if (trial == 4) { finish(mc, null); return; }
                    if (trial == 3) {
                        mc.options.guiScale().set(3);
                        mc.resizeDisplay();
                        mc.options.setCameraType(CameraType.FIRST_PERSON);
                    }
                    stage = 3;
                    ticks = 0;
                }
            }
        } catch (Throwable t) { finish(mc, t); }
    }

    private static void finish(Minecraft mc, Throwable t) {
        stage = -1;
        if (t != null) LogUtils.getLogger().error("Roll smoke failed", t);
        checks.add(t == null ? "passed" : t.toString());
        try { Files.write(mc.gameDirectory.toPath().resolve("roll-report.txt"), checks); }
        catch (Exception error) { LogUtils.getLogger().error("Roll report", error); }
        if (mc.level != null) mc.level.disconnect();
        if (mc.getSingleplayerServer() != null) mc.disconnect(new TitleScreen());
        mc.stop();
    }
}
