package com.xxttcrystal.cube_tale_dimensional_rescue.client.menu;

import com.electronwill.nightconfig.toml.TomlParser;
import com.mojang.logging.LogUtils;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.StandardOpenOption;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.loading.FMLConfig;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;

import static net.neoforged.fml.loading.FMLConfig.ConfigValue.EARLY_WINDOW_PROVIDER;

/** Remains accessible even when the optional early-window JAR has already been removed. */
public final class StartupSettings extends Screen {
    private static final String SKY = "cubetale_end_margin";
    private static final String DEFAULT = "fmlearlywindow";
    private final Screen parent;
    private Component status;
    private String openedConfig;

    public static void register(ModContainer container) {
        IConfigScreenFactory factory = (mod, parent) -> new StartupSettings(parent);
        container.registerExtensionPoint(IConfigScreenFactory.class, factory);
    }

    private StartupSettings(Screen parent) {
        super(Component.translatable("rescue.startup.title"));
        this.parent = parent;
    }

    @Override protected void init() {
        boolean selected = SKY.equals(FMLConfig.getConfigValue(EARLY_WINDOW_PROVIDER));
        if (status == null) {
            status = Component.translatable(selected ? "rescue.startup.active" : "rescue.startup.other");
            if (selected) {
                try { openedConfig = Files.readString(FMLPaths.FMLCONFIG.get()); }
                catch (IOException e) { status = Component.translatable("rescue.startup.failed"); }
            }
        }
        addRenderableWidget(Button.builder(Component.translatable("rescue.startup.restore"), this::restore)
                .bounds(width / 2 - 110, height / 2, 220, 20).build()).active = selected && openedConfig != null;
        addRenderableWidget(Button.builder(CommonComponents.GUI_DONE, button -> onClose())
                .bounds(width / 2 - 110, height / 2 + 26, 220, 20).build());
    }

    private void restore(Button button) {
        try {
            var file = FMLPaths.FMLCONFIG.get();
            if (!Files.isRegularFile(file, LinkOption.NOFOLLOW_LINKS)
                    || !Files.readString(file).equals(openedConfig)
                    || !SKY.equals(FMLConfig.getConfigValue(EARLY_WINDOW_PROVIDER)))
                throw new IOException("Unexpected provider or config path");
            try (var in = Files.newInputStream(file)) {
                if (!SKY.equals(new TomlParser().parse(in).get("earlyWindowProvider")))
                    throw new IOException("Window provider changed outside the game");
            }
            // Never restore a whole historical config: other preferences may have changed since installation.
            var state = file.resolveSibling("cubetale-startup.toml");
            if (Files.notExists(state, LinkOption.NOFOLLOW_LINKS))
                Files.writeString(state, "initialized = true\nautoConfigured = false\n", StandardOpenOption.CREATE_NEW);
            var backup = file.resolveSibling("cubetale-backups");
            if (Files.isSymbolicLink(backup)) throw new IOException("Unexpected backup link");
            Files.createDirectories(backup);
            var snapshot = backup.resolve("fml.toml.before-restore.bak");
            if (Files.exists(snapshot, LinkOption.NOFOLLOW_LINKS))
                snapshot = backup.resolve("fml.toml.before-restore-" + System.currentTimeMillis() + ".bak");
            Files.copy(file, snapshot);
            if (!Files.readString(snapshot).equals(openedConfig)) throw new IOException("Backup verification failed");
            FMLConfig.updateConfig(EARLY_WINDOW_PROVIDER, DEFAULT);
            status = Component.translatable("rescue.startup.restored");
            button.active = false;
        } catch (IOException | RuntimeException failure) {
            LogUtils.getLogger().warn("Could not restore NeoForge early window", failure);
            status = Component.translatable("rescue.startup.failed");
        }
    }

    @Override public void render(GuiGraphics gui, int x, int y, float partial) {
        super.render(gui, x, y, partial);
        gui.drawCenteredString(font, title, width / 2, height / 2 - 45, 0xFFFFFF);
        gui.drawCenteredString(font, status, width / 2, height / 2 - 22, 0xC4D9FF);
    }

    @Override public void onClose() { minecraft.setScreen(parent); }
}
