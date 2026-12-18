package com.xxttcrystal.cube_tale_rescue_smoke;

import com.mojang.blaze3d.platform.NativeImage;
import com.xxttcrystal.cube_tale_dimensional_rescue.client.menu.RescueTitleScreen;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.concurrent.CompletableFuture;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.options.OptionsScreen;
import net.minecraft.client.gui.screens.worldselection.CreateWorldScreen;
import net.minecraft.client.gui.screens.worldselection.SelectWorldScreen;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.Difficulty;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderFrameEvent;

@EventBusSubscriber(modid = CharacterSmokeFixtures.MOD_ID, value = Dist.CLIENT)
public final class EndMenuSmokeClient {
    private static int stage, frames;
    private static boolean loadingShot;
    private static long start;
    private static long readyAt;
    private static int sample, videoFrame;
    private static int[] initial;
    private static double effects;
    private static int guiScale;
    private static final ArrayDeque<CompletableFuture<Void>> writes = new ArrayDeque<>();
    private static final int[] PORTRAIT_TIMES = {650, 2600, 6350, 10400};
    private static final String[] PORTRAIT_SHOTS = {"appearing", "title", "sweep", "loop"};
    private static long firstMenuFrame;
    private static final int[] TIMES = {250, 600, 1050, 1550};
    private static final String[] SHOTS = {"moving", "settling", "options-fading", "options-ready"};
    private static final NativeImage[] snapshots = new NativeImage[TIMES.length];
    private static int shotIndex;

    @SubscribeEvent
    public static void frame(RenderFrameEvent.Post event) throws Exception {
        if (!Boolean.getBoolean("cubetale.endMenuSmoke") || stage < 0) return;
        var client = Minecraft.getInstance();
        if (start == 0) start = System.currentTimeMillis();
        if (System.currentTimeMillis() - start > 180000) throw new AssertionError("Menu timeout at " + stage);
        if (client.getOverlay() != null) {
            if (!loadingShot && com.xxttcrystal.cube_tale_dimensional_rescue.client.menu.EndMargin.ready()) {
                try (var image = Screenshot.takeScreenshot(client.getMainRenderTarget())) {
                    for (int row : new int[]{0, image.getHeight() - 1}) {
                        if ((image.getPixelRGBA(image.getWidth() / 2, row) & 0xffffff) == 0x3d32ef) throw new AssertionError("Red loading letterbox at row " + row);
                    }
                    image.writeToFile(client.gameDirectory.toPath().resolve("startup.png"));
                }
                loadingShot = true;
            }
            return;
        }
        if (client.screen != null && client.screen.getClass().getSimpleName().equals("AccessibilityOnboardingScreen")) {
            client.options.onboardAccessibility = false; client.setScreen(new TitleScreen()); return;
        }
        if (Boolean.getBoolean("cubetale.startupRestoreOnly")) {
            checkRestore(client);
            return;
        }
        if (Boolean.getBoolean("cubetale.startupTransitionOnly") && client.screen instanceof RescueTitleScreen) {
            if (firstMenuFrame == 0) firstMenuFrame = Util.getMillis();
            if (Util.getMillis() - firstMenuFrame < TIMES[shotIndex]) return;
            snapshots[shotIndex++] = Screenshot.takeScreenshot(client.getMainRenderTarget());
            if (shotIndex < TIMES.length) return;
            var directory = client.gameDirectory.toPath();
            for (int index = 0; index < snapshots.length; index++) {
                try (var image = snapshots[index]) { image.writeToFile(directory.resolve(SHOTS[index] + ".png")); }
            }
            if (!loadingShot || Files.getLastModifiedTime(directory.resolve("first-window.png")).toInstant().isBefore(ProcessHandle.current().info().startInstant().orElseThrow())) throw new AssertionError("Missing fresh startup captures");
            Files.writeString(directory.resolve("end-menu-report.txt"), "captured: presented native window, resource loading, title motion, loading fade, menu fade and ready menu\n");
            stage = -1; client.stop(); return;
        }
        if (++frames < 12) return;
        if (stage == 0 && client.screen instanceof RescueTitleScreen menu) {
            if (menu.menuOpacity() < 1) return;
            long now = Util.getMillis();
            if (readyAt == 0) {
                readyAt = now;
                effects = client.options.screenEffectScale().get();
                checkTheme(client, true);
            }
            long elapsed = now - readyAt;
            if (Boolean.getBoolean("cubetale.recordPortrait") && elapsed >= videoFrame * 1000L / 15) {
                var dir = Files.createDirectories(client.gameDirectory.toPath().resolve("portrait-frames"));
                writeFrame(Screenshot.takeScreenshot(client.getMainRenderTarget()), dir.resolve("%05d.png".formatted(videoFrame++)), true);
            }
            if (elapsed < PORTRAIT_TIMES[sample]) return;
            if (!Component.translatable("rescue.menu.title").getString().equals("超维救援")
                    || !Component.translatable("rescue.menu.loading", 50).getString().equals("正在装载 · 50%"))
                throw new AssertionError("Chinese title or progress text");
            var primary = button(client, "menu.singleplayer");
            if (primary.getRight() >= menu.width / 2 + 12 || button(client, "menu.options").getX() != primary.getX())
                throw new AssertionError("Left column alignment");
            var image = Screenshot.takeScreenshot(client.getMainRenderTarget());
            try {
                int[] counts = highlights(image);
                if (sample == 0) initial = counts;
                if (sample > 0 && (counts[0] < 100 || counts[1] < initial[1] + 100))
                    throw new AssertionError("Missing portrait or reveal: " + java.util.Arrays.toString(counts));
            } finally {
                writeFrame(image, client.gameDirectory.toPath().resolve(PORTRAIT_SHOTS[sample] + ".png"), false);
            }
            if (++sample < PORTRAIT_TIMES.length) return;
            while (!writes.isEmpty()) writes.removeFirst().join();
            guiScale = client.options.guiScale().get();
            client.options.guiScale().set(2);
            client.resizeDisplay();
            client.options.screenEffectScale().set(0.0);
            stage = 1;
        } else if (stage == 1 && client.screen instanceof RescueTitleScreen) {
            save(client, "static");
            try (var image = Screenshot.takeScreenshot(client.getMainRenderTarget())) {
                if (highlights(image)[1] < 100) throw new AssertionError("Missing reduced motion portrait");
            }
            client.options.screenEffectScale().set(effects);
            client.options.guiScale().set(guiScale);
            client.resizeDisplay();
            button(client, "menu.singleplayer").onPress(); stage = 2;
        } else if (stage == 2 && (client.screen instanceof SelectWorldScreen || client.screen instanceof CreateWorldScreen)) {
            save(client, "singleplayer"); client.screen.onClose(); stage = 3;
        } else if (stage == 3 && client.screen instanceof RescueTitleScreen) {
            button(client, "menu.options").onPress(); stage = 4;
        } else if (stage == 4 && client.screen instanceof OptionsScreen) {
            checkTheme(client, true);
            save(client, "options"); client.screen.onClose(); stage = 5;
        } else if (stage == 5 && client.screen instanceof RescueTitleScreen) {
            save(client, "return");
            String id = "menu-smoke-" + System.currentTimeMillis();
            var rules = new GameRules();
            rules.getRule(GameRules.RULE_DOMOBSPAWNING).set(false, null);
            stage = 6;
            client.createWorldOpenFlows().createFreshLevel(id,
                    new LevelSettings(id, GameType.CREATIVE, false, Difficulty.PEACEFUL, true, rules, WorldDataConfiguration.DEFAULT),
                    new WorldOptions(13, false, false),
                    a -> a.registryOrThrow(Registries.WORLD_PRESET).getHolderOrThrow(WorldPresets.FLAT).value().createWorldDimensions(),
                    new TitleScreen());
        } else if (stage == 6 && client.screen != null && client.screen.getClass().getSimpleName().equals("CharacterSelectionScreen")) {
            client.screen.children().stream().filter(EditBox.class::isInstance).map(EditBox.class::cast)
                    .findFirst().orElseThrow().setValue("Stariver");
            client.screen.children().stream().filter(Button.class::isInstance).map(Button.class::cast)
                    .filter(b -> b.getMessage().getContents() instanceof TranslatableContents key && key.getKey().endsWith(".confirm"))
                    .findFirst().orElseThrow().onPress();
            stage = 7;
        } else if (stage == 7 && client.player != null && client.level != null && client.screen == null) {
            client.setScreen(new PauseScreen(true)); stage = 8;
        } else if (stage == 8 && client.screen instanceof PauseScreen) {
            checkTheme(client, false);
            save(client, "pause"); button(client, "menu.options").onPress(); stage = 9;
        } else if (stage == 9 && client.screen instanceof OptionsScreen) {
            checkTheme(client, false);
            save(client, "world-options");
            client.screen.onClose();
            stage = 10;
        } else if (stage == 10 && client.screen instanceof PauseScreen) {
            stage = 11;
            button(client, "menu.returnToMenu").onPress();
        } else if (stage == 11 && client.screen instanceof RescueTitleScreen && client.level == null) {
            checkTheme(client, true);
            save(client, "disconnected");
            if (!loadingShot) throw new AssertionError("No startup frame");
            var firstWindow = client.gameDirectory.toPath().resolve("first-window.png");
            if (Files.getLastModifiedTime(firstWindow).toInstant().isBefore(ProcessHandle.current().info().startInstant().orElseThrow()))
                throw new AssertionError("Stale native startup frame");
            Files.writeString(client.gameDirectory.toPath().resolve("end-menu-report.txt"),
                    "passed: startup, Chinese title, left layout, portrait reveal, loop, static portrait, singleplayer, "
                    + "menu options, in-world pause and options, theme restored after disconnect\n");
            stage = -1; client.stop();
        }
        frames = 0;
    }

    private static void writeFrame(NativeImage image, Path path, boolean shrink) {
        if (writes.size() >= 8) writes.removeFirst().join();
        writes.add(CompletableFuture.runAsync(() -> {
            try (image) {
                if (!shrink || image.getWidth() <= 1280) image.writeToFile(path);
                else try (var small = new NativeImage(1280, 1280 * image.getHeight() / image.getWidth(), false)) {
                    image.resizeSubRectTo(0, 0, image.getWidth(), image.getHeight(), small);
                    small.writeToFile(path);
                }
            } catch (IOException error) {
                throw new UncheckedIOException(error);
            }
        }, Util.ioPool()));
    }

    private static int[] highlights(NativeImage image) {
        int[] counts = new int[2];
        var sky = new java.util.HashSet<Integer>();
        for (int y = 0; y < image.getHeight(); y++) {
            for (int x = image.getWidth() * 55 / 100; x < image.getWidth() * 95 / 100; x++) {
                int color = image.getPixelRGBA(x, y);
                if ((x | y) % 8 == 0) sky.add(color);
                if ((color >> 16 & 255) > 205 && (color >> 8 & 255) > 90) counts[y * 2 / image.getHeight()]++;
            }
        }
        if (sky.size() < 16) throw new AssertionError("Missing star field");
        return counts;
    }

    private static void checkTheme(Minecraft client, boolean themed) {
        if ((client.level == null) != themed) throw new AssertionError("Unexpected world state");
        for (String path : new String[]{"widget/button", "widget/button_highlighted", "widget/button_disabled",
                "widget/tab", "widget/slider", "widget/checkbox", "recipe_book/button", "container/beacon/button"}) {
            var id = ResourceLocation.withDefaultNamespace(path);
            var actual = client.getGuiSprites().getSprite(id).contents().name();
            var expected = themed ? ResourceLocation.fromNamespaceAndPath("cube_tale_dimensional_rescue", "menu/" + path) : id;
            if (!actual.equals(expected)) throw new AssertionError("Expected " + expected + ", got " + actual);
        }
    }

    private static void checkRestore(Minecraft client) throws Exception {
        if (++frames < 15) return;
        var dir = client.gameDirectory.toPath();
        var config = dir.resolve("config/fml.toml");
        var backup = dir.resolve("config/cubetale-backups/fml.toml.original.bak");
        if (stage == 0 && client.screen instanceof RescueTitleScreen menu && menu.menuOpacity() >= 1) {
            if (!loadingShot || !Files.isRegularFile(dir.resolve("first-window.png"))
                    || !Files.readString(config).contains("cubetale_end_margin")
                    || !Files.readString(backup).contains("fmlearlywindow"))
                throw new AssertionError("Missing first-run window or backup");
            var mod = net.neoforged.fml.ModList.get().getModContainerById("cube_tale_dimensional_rescue").orElseThrow();
            var factory = mod.getCustomExtension(net.neoforged.neoforge.client.gui.IConfigScreenFactory.class).orElseThrow();
            client.setScreen(factory.createScreen(mod, menu));
            stage = 1;
            frames = 0;
        } else if (stage == 1) {
            save(client, "restore");
            var restore = button(client, "rescue.startup.restore");
            if (!restore.active) throw new AssertionError("Cannot restore");
            Files.copy(config, dir.resolve("before-click.toml"), java.nio.file.StandardCopyOption.REPLACE_EXISTING);
            restore.onPress();
            stage = 2;
            frames = 0;
        } else if (stage == 2) {
            // FML saves the actual game window dimensions between bootstrap and title screen.
            String current = Files.readString(dir.resolve("before-click.toml"));
            if (button(client, "rescue.startup.restore").active
                    || !Files.readString(backup.resolveSibling("fml.toml.before-restore.bak")).equals(current)
                    || !Files.readString(config).equals(current.replace("cubetale_end_margin", "fmlearlywindow")))
                throw new AssertionError("Restore changed other FML settings");
            save(client, "restored");
            Files.writeString(dir.resolve("end-menu-report.txt"), "First launch, backup and restore through mod settings passed.");
            stage = -1;
            client.stop();
        }
    }

    private static Button button(Minecraft client, String key) {
        return client.screen.children().stream().filter(Button.class::isInstance).map(Button.class::cast)
                .filter(button -> button.getMessage().getContents() instanceof TranslatableContents text && text.getKey().equals(key)).findFirst().orElseThrow();
    }

    private static void save(Minecraft client, String name) throws Exception {
        try (var image = Screenshot.takeScreenshot(client.getMainRenderTarget())) { image.writeToFile(client.gameDirectory.toPath().resolve(name + ".png")); }
    }
}
