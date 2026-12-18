package com.xxttcrystal.rescue.boot;

import java.nio.file.Files;
import java.nio.file.Path;
import net.neoforged.fml.loading.FMLConfig;
import net.neoforged.fml.loading.FMLPaths;

import static net.neoforged.fml.loading.FMLConfig.ConfigValue.*;

/** Runs in its own JVM against real FML config files, without creating a GL context. */
public final class StartupCheck {
    private static final String SKY = StartupBootstrapper.PROVIDER;
    private static final String DEFAULT = "fmlearlywindow";
    private static final StartupBootstrapper SPI = new StartupBootstrapper();

    public static void main(String[] args) throws Exception {
        check("fresh", DEFAULT, true, "forgeclient", true);
        check("custom", "another_window", true, "forgeclient", false);
        check("disabled", DEFAULT, false, "forgeclient", false);
        check("selected", SKY, true, "forgeclient", false);
        check("server", DEFAULT, true, "forgeserver", false);
        check("backup-exists", DEFAULT, true, "forgeclient", false);
        check("opt-out", DEFAULT, true, "forgeclient", false);
        System.out.println("Startup window checks passed");
    }

    private static void check(String name, String provider, boolean control, String target, boolean install) throws Exception {
        Path dir = Files.createTempDirectory(Path.of("."), name);
        FMLPaths.loadAbsolutePaths(dir);
        FMLConfig.load();
        FMLConfig.updateConfig(EARLY_WINDOW_PROVIDER, provider);
        FMLConfig.updateConfig(EARLY_WINDOW_CONTROL, control);
        FMLConfig.updateConfig(EARLY_WINDOW_WIDTH, 1432);
        FMLConfig.updateConfig(VERSION_CHECK, false);
        Path file = FMLPaths.FMLCONFIG.get();
        Path backup = file.resolveSibling("cubetale-backups/fml.toml.original.bak");
        Path state = file.resolveSibling("cubetale-startup.toml");
        if (name.equals("backup-exists")) {
            Files.createDirectories(backup.getParent());
            Files.writeString(backup, "keep");
        }
        if (name.equals("opt-out")) Files.writeString(state, "initialized = true");
        String before = Files.readString(file);
        SPI.bootstrap(new String[]{"--launchTarget", target});
        String after = install ? before.replace(DEFAULT, SKY) : before;
        if (!Files.readString(file).equals(after)
                || !(install ? SKY : provider).equals(FMLConfig.getConfigValue(EARLY_WINDOW_PROVIDER)))
            throw new AssertionError(name);
        if (name.equals("backup-exists")) {
            if (!Files.readString(backup).equals("keep") || Files.exists(state)) throw new AssertionError(name);
            return;
        }
        if (Files.exists(backup) != install || (install && !Files.readString(backup).equals(before))
                || Files.exists(state) == name.equals("server")) throw new AssertionError(name);
        if (name.equals("server")) return;
        String marker = Files.readString(state);
        FMLConfig.updateConfig(EARLY_WINDOW_PROVIDER, DEFAULT);
        FMLConfig.updateConfig(EARLY_WINDOW_CONTROL, true);
        FMLConfig.load();
        SPI.bootstrap(new String[]{"--launchTarget=forgeclient"});
        if (!DEFAULT.equals(FMLConfig.getConfigValue(EARLY_WINDOW_PROVIDER)) || !Files.readString(state).equals(marker))
            throw new AssertionError("Manual choice overwritten: " + name);
    }
}
