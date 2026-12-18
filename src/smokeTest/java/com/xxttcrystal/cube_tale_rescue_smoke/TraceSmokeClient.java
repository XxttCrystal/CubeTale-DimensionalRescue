package com.xxttcrystal.cube_tale_rescue_smoke;

import com.google.gson.GsonBuilder;
import com.mojang.logging.LogUtils;
import com.xxttcrystal.cube_tale_dimensional_rescue.api.Characters;
import com.xxttcrystal.cube_tale_dimensional_rescue.character.StariverPassives;
import com.xxttcrystal.cube_tale_dimensional_rescue.character.trace.TracePackets.Change;
import com.xxttcrystal.cube_tale_dimensional_rescue.character.trace.TraceService;
import com.xxttcrystal.cube_tale_dimensional_rescue.client.trace.TraceClient;
import com.xxttcrystal.cube_tale_dimensional_rescue.client.trace.TraceScreen;
import com.xxttcrystal.cube_tale_magic_lib.registry.ModAttributes;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;
import net.minecraft.Util;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.DeathScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.tutorial.TutorialSteps;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.ai.attributes.Attributes;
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
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import org.lwjgl.glfw.GLFW;

@EventBusSubscriber(modid = CharacterSmokeFixtures.MOD_ID, value = Dist.CLIENT)
public final class TraceSmokeClient {
    private static TraceSmokeClient suite;
    private static final boolean REVIEW = Boolean.getBoolean("cubetale.traceReview");
    private final List<CompletableFuture<Void>> writes = new ArrayList<>();
    private long frameStart;
    private int frame;
    private final Minecraft mc = Minecraft.getInstance();
    private final String world = "traces-" + UUID.randomUUID();
    private final List<String> checks = new ArrayList<>();
    private final long deadline = System.nanoTime() + 210_000_000_000L;
    private int stage, ticks, bought;
    private double attack;
    private Change first;
    private static final List<String> ORDER = List.of("lightning_1", "lightning_2", "lightning_3",
            "wind_1", "wind_2", "wind_3", "earth_1", "earth_2", "earth_3", "confluence",
            "distance_1", "attack_1", "distance_2", "attack_2", "recharge", "count");

    @SubscribeEvent public static void tick(ClientTickEvent.Post event) {
        if (!Boolean.getBoolean("cubetale.traceSmoke")) return;
        if (suite == null) suite = new TraceSmokeClient();
        suite.advance();
    }

    /** Optional review frames are read only from the game's own trace screen. */
    @SubscribeEvent public static void capture(RenderFrameEvent.Post event) throws Exception {
        if (!REVIEW || suite == null || suite.stage < 3 || suite.stage > 8
                || !(suite.mc.screen instanceof TraceScreen) || suite.mc.getOverlay() != null) return;
        long now = Util.getMillis();
        if (suite.frame == 0) {
            Files.createDirectories(suite.mc.gameDirectory.toPath().resolve("frames"));
            suite.frameStart = now;
        }
        if (now - suite.frameStart < suite.frame * 50L) return;
        if (suite.writes.size() == 6) suite.writes.removeFirst().join();
        var path = suite.mc.gameDirectory.toPath().resolve("frames/trace-%04d.png".formatted(suite.frame++));
        var img = Screenshot.takeScreenshot(suite.mc.getMainRenderTarget());
        suite.writes.add(CompletableFuture.runAsync(() -> {
            try (img) { img.writeToFile(path); }
            catch (IOException error) { throw new UncheckedIOException(error); }
        }, Util.ioPool()));
    }

    private void next() { stage++; ticks = 0; }
    private void check(boolean condition, String label) {
        if (!condition) throw new AssertionError(label);
        checks.add(label);
    }
    private void close(double value, double expected, String label) {
        check(Math.abs(value - expected) < .0001, label + " = " + value + " expected " + expected);
    }
    private void server(Consumer<ServerPlayer> action) {
        var srv = mc.getSingleplayerServer();
        UUID id = mc.player.getUUID();
        srv.submit(() -> action.accept(srv.getPlayerList().getPlayer(id))).join();
    }
    private void command(ServerPlayer player, String line) {
        try {
            var dispatcher = player.server.getCommands().getDispatcher();
            check(dispatcher.execute("character " + line, player.createCommandSourceStack().withPermission(2)) == 1, line);
        } catch (Exception error) { throw new AssertionError(error); }
    }
    private void shot(String name) throws Exception {
        try (var img = Screenshot.takeScreenshot(mc.getMainRenderTarget())) {
            img.writeToFile(mc.gameDirectory.toPath().resolve(name + ".png"));
        }
    }
    private static Holder<Attribute> roll(String name) {
        return BuiltInRegistries.ATTRIBUTE.getHolder(ResourceLocation.fromNamespaceAndPath("combat_roll", name)).orElseThrow();
    }

    private void open() { KeyMapping.click(TraceClient.OPEN.getKey()); }

    private void clickAction(TraceScreen page, String label) {
        var action = page.children().stream().filter(Button.class::isInstance).map(Button.class::cast).findFirst().orElseThrow();
        check(action.active, label);
        action.onPress();
    }

    private void advance() {
        if (stage < 0) return;
        try {
            if (System.nanoTime() > deadline) throw new AssertionError("Timed out in stage " + stage + ", node " + bought);
            if (++ticks < 6) return;
            if (REVIEW && stage == 7 && ticks < 13 && bought != 10) return;
            var page = mc.screen instanceof TraceScreen s ? s : null;
            var data = page == null ? null : page.snapshot();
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
                    rules.getRule(GameRules.RULE_KEEPINVENTORY).set(true, null);
                    rules.getRule(GameRules.RULE_DOMOBSPAWNING).set(false, null);
                    mc.createWorldOpenFlows().createFreshLevel(world,
                            new LevelSettings(world, GameType.SURVIVAL, false, Difficulty.NORMAL, true, rules, WorldDataConfiguration.DEFAULT),
                            new WorldOptions(13, false, false),
                            a -> a.registryOrThrow(Registries.WORLD_PRESET).getHolderOrThrow(WorldPresets.FLAT).value().createWorldDimensions(),
                            new TitleScreen());
                    next();
                }
                case 1 -> {
                    if (mc.screen == null || !mc.screen.getClass().getSimpleName().equals("CharacterSelectionScreen")) return;
                    mc.screen.children().stream().filter(EditBox.class::isInstance).map(EditBox.class::cast)
                            .findFirst().orElseThrow().setValue("Stariver");
                    mc.screen.children().stream().filter(Button.class::isInstance).map(Button.class::cast)
                            .filter(b -> b.getMessage().getContents() instanceof TranslatableContents t && t.getKey().endsWith(".confirm"))
                            .findFirst().orElseThrow().onPress();
                    next();
                }
                case 2 -> {
                    if (mc.player == null || mc.screen != null || !Characters.selectedId(mc.player).filter(Characters.STARIVER::equals).isPresent()) return;
                    check(TraceClient.OPEN.matches(GLFW.GLFW_KEY_SEMICOLON, 0), "default semicolon");
                    open();
                    next();
                }
                case 3 -> {
                    if (page == null) return;
                    check(data.tree().nodes().size() == 16 && data.paid().isEmpty() && data.balance() == 0, "new Stariver tree");
                    check(data.tree().nodes().stream().filter(n -> n.major()).count() == 1, "one major");
                    shot("start");
                    PacketDistributor.sendToServer(new Change(data.role(), data.revision(), "lightning_1", false));
                    next();
                }
                case 4 -> {
                    check(data.paid().isEmpty(), "reject unaffordable purchase");
                    server(p -> {
                        attack = p.getAttributeValue(Attributes.ATTACK_DAMAGE);
                        command(p, "foot set @s 1");
                        command(p, "foot give @a 15");
                        check(TraceService.balance(p) == 16 && !TraceService.give(p, Integer.MAX_VALUE), "shared balance and overflow");
                    });
                    next();
                }
                case 5 -> {
                    if (data.balance() != 16) return;
                    PacketDistributor.sendToServer(new Change(data.role(), data.revision(), "confluence", false));
                    next();
                }
                case 6 -> {
                    check(data.paid().isEmpty(), "blocked star centre");
                    first = new Change(data.role(), data.revision(), "lightning_1", false);
                    // Pick the top point of the fitted star and click the actual purchase button.
                    int panel = Math.min(page.width - 16, Math.max(280, (int)(page.height * 1.22)));
                    int top = (page.height < 260 ? 15 : 21) + 40, bottom = page.height - (page.height < 260 ? 29 : 35) - 40;
                    double scale = Math.min(1.6, Math.min((panel - 24) / 324.0, (bottom - top - 4) / 267.2));
                    page.mouseClicked(page.width / 2.0, (top + bottom) / 2.0 - 34 * 3.4 * scale, 0);
                    clickAction(page, "top point actionable");
                    PacketDistributor.sendToServer(first);
                    bought = 1;
                    next();
                }
                case 7 -> {
                    if (data.paid().size() != bought) return;
                    if (bought == 10 && ticks < 26) {
                        if (ticks == 6) shot("centre");
                        return;
                    }
                    check(data.balance() == 16 - bought && data.paid().containsKey(ORDER.get(bought - 1)), "payment " + bought);
                    if (bought == 10) shot("centre-lit");
                    if (bought == 9) {
                        page.mouseClicked(page.width / 2, page.height / 2 + 5, 0);
                        clickAction(page, "unlock centre from canvas");
                        bought++;
                        ticks = 0;
                        return;
                    }
                    if (bought < 16) {
                        PacketDistributor.sendToServer(new Change(data.role(), data.revision(), ORDER.get(bought++), false));
                        ticks = 0;
                        return;
                    }
                    shot("full");
                    server(p -> {
                        for (var key : List.of("lightning_power", "wind_power", "earth_power"))
                            close(ModAttributes.value(p, key), 1.24, key);
                        close(ModAttributes.value(p, "spell_power"), 1.25, "spell power");
                        close(p.getAttributeValue(Attributes.ATTACK_DAMAGE), attack * 1.2, "attack");
                        close(p.getAttributeValue(roll("count")), 3, "roll count");
                        close(p.getAttributeValue(roll("distance")), 3.6, "distance");
                        close(p.getAttributeValue(roll("recharge")), 22, "recharge");
                        StariverPassives.activateCurrent(p);
                        close(ModAttributes.value(p, "lightning_power"), 1.24 * 1.2, "spear multiplies trace bonus");
                    });
                    PacketDistributor.sendToServer(new Change(data.role(), data.revision(), "wind_3", true));
                    next();
                }
                case 8 -> {
                    if (ticks == 6) {
                        check(data.balance() == 0 && data.paid().size() == 16, "cannot refund prerequisite");
                        close(mc.player.getAttributeValue(roll("count")), 3, "client roll count");
                    }
                    if (ticks == 18) clickAction(page, "refund from full tree");
                    if (ticks == 40) {
                        check(data.balance() == 1 && !data.paid().containsKey("confluence"), "refund only the centre");
                        clickAction(page, "repurchase centre");
                    }
                    if (ticks < 62) return;
                    check(data.balance() == 0 && data.paid().size() == 16, "repurchase deducts once");
                    shot("complete");
                    page.mouseScrolled(page.width / 2, page.height / 2, 0, 2);
                    int x = page.children().stream().filter(Button.class::isInstance).map(Button.class::cast)
                            .mapToInt(Button::getX).min().orElseThrow() + 19;
                    int y = page.height / 2;
                    check(page.mouseClicked(x, y, 0), "press left margin of canvas");
                    check(page.mouseDragged(x + 10, y + 8, 0, 10, 8), "drag on canvas");
                    page.mouseReleased(x + 10, y + 8, 0);
                    next();
                }
                case 9 -> {
                    writes.forEach(CompletableFuture::join);
                    shot("zoom");
                    check(data.balance() == 0 && data.paid().size() == 16, "drag has no cost");
                    mc.options.guiScale().set(3);
                    mc.resizeDisplay();
                    next();
                }
                case 10 -> {
                    shot("compact");
                    clickAction(page, "refund centre after resize");
                    next();
                }
                case 11 -> {
                    if (data.balance() != 1) return;
                    shot("refund");
                    server(p -> {
                        close(ModAttributes.value(p, "spell_power"), 1, "refund removes effect");
                        command(p, "foot set @s 7");
                        command(p, "set " + Characters.EMPTY);
                        check(TraceService.balance(p) == 7, "empty shares balance");
                        close(ModAttributes.value(p, "wind_power"), 1, "old role cleared");
                        close(p.getAttributeValue(roll("count")), 1, "remove roll charges");
                    });
                    next();
                }
                case 12 -> {
                    if (page != null) return;
                    open(); next();
                }
                case 13 -> {
                    check(data.tree().nodes().isEmpty() && data.paid().isEmpty() && data.balance() == 7, "empty screen");
                    server(p -> command(p, "set " + Characters.STARIVER));
                    next();
                }
                case 14 -> {
                    if (mc.screen != null) return;
                    open(); next();
                }
                case 15 -> {
                    check(data.paid().size() == 15 && data.balance() == 7, "return to Stariver");
                    PacketDistributor.sendToServer(new Change(first.role(), first.revision(), "confluence", false));
                    next();
                }
                case 16 -> {
                    check(data.paid().size() == 15 && data.balance() == 7, "stale request rejected");
                    page.keyPressed(GLFW.GLFW_KEY_SEMICOLON, 0, 0);
                    check(mc.screen == null, "close by key");
                    mc.level.disconnect();
                    mc.disconnect(new TitleScreen());
                    next();
                }
                case 17 -> {
                    mc.createWorldOpenFlows().openWorld(world, () -> { throw new AssertionError("Cannot reopen world"); });
                    next();
                }
                case 18 -> {
                    if (mc.player == null || mc.screen != null || ticks < 25) return;
                    server(p -> {
                        check(TraceService.balance(p) == 7, "stored balance");
                        close(ModAttributes.value(p, "wind_power"), 1.24, "reopen restores exactly once");
                        p.kill();
                    });
                    next();
                }
                case 19 -> {
                    if (!(mc.screen instanceof DeathScreen)) return;
                    mc.player.respawn(); next();
                }
                case 20 -> {
                    if (mc.player == null || mc.screen != null || !mc.player.isAlive()) return;
                    open(); next();
                }
                case 21 -> {
                    check(data.balance() == 7 && data.paid().size() == 15, "respawn keeps progress");
                    server(p -> close(ModAttributes.value(p, "earth_power"), 1.24, "respawn restores effects"));
                    bought = 15;
                    next();
                }
                case 22 -> {
                    if (data.paid().size() != bought) return;
                    check(data.balance() == 22 - bought, "refund balance with " + bought + " nodes");
                    if (bought > 0) {
                        String leaf = ORDER.reversed().stream().filter(data.paid()::containsKey).findFirst().orElseThrow();
                        PacketDistributor.sendToServer(new Change(data.role(), data.revision(), leaf, true));
                        bought--;
                        ticks = 0;
                        return;
                    }
                    server(p -> {
                        for (var key : List.of("lightning_power", "wind_power", "earth_power", "spell_power"))
                            close(ModAttributes.value(p, key), 1, "refund " + key);
                        close(p.getAttributeValue(Attributes.ATTACK_DAMAGE), attack, "refund attack");
                        close(p.getAttributeValue(roll("count")), 2, "refund roll count");
                        close(p.getAttributeValue(roll("distance")), 3, "refund distance");
                        close(p.getAttributeValue(roll("recharge")), 20, "refund recharge");
                    });
                    finish(null);
                }
            }
        } catch (Throwable failure) { finish(failure); }
    }

    private void finish(Throwable failure) {
        if (failure != null) LogUtils.getLogger().error("Trace smoke failed at {}", stage, failure);
        var report = Map.of("status", failure == null ? "passed" : "failed", "stage", stage, "checks", checks,
                "failure", failure == null ? "" : failure.toString());
        stage = -1;
        try (var writer = Files.newBufferedWriter(mc.gameDirectory.toPath().resolve("report.json"))) {
            new GsonBuilder().setPrettyPrinting().create().toJson(report, writer);
        } catch (Exception e) { throw new IllegalStateException(e); }
        if (mc.level != null) mc.level.disconnect();
        if (mc.getSingleplayerServer() != null) mc.disconnect(new TitleScreen());
        mc.stop();
    }
}
