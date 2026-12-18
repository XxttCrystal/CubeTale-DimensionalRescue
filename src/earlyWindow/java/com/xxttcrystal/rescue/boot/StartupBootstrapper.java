package com.xxttcrystal.rescue.boot;

import com.electronwill.nightconfig.toml.TomlFormat;
import com.electronwill.nightconfig.toml.TomlWriter;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import net.neoforged.fml.loading.FMLConfig;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforgespi.earlywindow.GraphicsBootstrapper;

import static net.neoforged.fml.loading.FMLConfig.ConfigValue.EARLY_WINDOW_CONTROL;
import static net.neoforged.fml.loading.FMLConfig.ConfigValue.EARLY_WINDOW_PROVIDER;

/** FML has loaded fml.toml, but has not selected its ImmediateWindowProvider yet. */
public final class StartupBootstrapper implements GraphicsBootstrapper {
    static final String PROVIDER = "cubetale_end_margin";
    private static final String DEFAULT = "fmlearlywindow";
    private static final System.Logger LOG = System.getLogger("CubeTale/Startup");

    @Override public String name() { return "cubetale_startup"; }

    @Override public void bootstrap(String[] arguments) {
        // The SPI also runs before the server check. Never log the launch arguments.
        if (!client(arguments)) return;
        try {
            Path fml = FMLPaths.FMLCONFIG.get();
            Path state = fml.resolveSibling("cubetale-startup.toml");
            if (!Files.notExists(state, LinkOption.NOFOLLOW_LINKS)) return;
            String previous = FMLConfig.getConfigValue(EARLY_WINDOW_PROVIDER);
            boolean enabled = FMLConfig.getBoolConfigValue(EARLY_WINDOW_CONTROL);
            boolean install = enabled && DEFAULT.equals(previous);
            if (install) {
                Path dir = fml.resolveSibling("cubetale-backups");
                if (!Files.isRegularFile(fml, LinkOption.NOFOLLOW_LINKS) || Files.isSymbolicLink(dir))
                    throw new IOException("Unsafe backup path");
                Files.createDirectories(dir);
                Path backup = dir.resolve("fml.toml.original.bak");
                Files.copy(fml, backup); // Never replace an earlier backup, even if the marker was lost.
                if (Files.mismatch(fml, backup) != -1) throw new IOException("Backup verification failed");
            }
            // Even a disabled or custom window counts as a choice. The file's presence is the latch.
            var record = TomlFormat.newConfig();
            record.set("initialized", true);
            record.set("previousProvider", previous);
            record.set("previousControl", enabled);
            record.set("autoConfigured", install);
            Files.writeString(state, new TomlWriter().writeToString(record), StandardOpenOption.CREATE_NEW);
            if (install) {
                try {
                    FMLConfig.updateConfig(EARLY_WINDOW_PROVIDER, PROVIDER);
                } catch (RuntimeException failure) {
                    // updateConfig changes memory before saving. Revert the in-memory value as well.
                    try { FMLConfig.updateConfig(EARLY_WINDOW_PROVIDER, previous); }
                    catch (RuntimeException rollback) { failure.addSuppressed(rollback); }
                    throw failure;
                }
                LOG.log(System.Logger.Level.INFO, "First launch: enabled CubeTale early window");
            }
        } catch (IOException | RuntimeException failure) {
            LOG.log(System.Logger.Level.WARNING, "Cannot configure early window. Keeping the existing choice.", failure);
        }
    }

    static boolean client(String[] args) {
        for (int i = 0; i < args.length; i++) {
            String arg = args[i];
            String target;
            if (arg.equals("--launchTarget") && i + 1 < args.length) target = args[i + 1];
            else if (arg.startsWith("--launchTarget=")) target = arg.substring("--launchTarget=".length());
            else continue;
            return switch (target) {
                case "forgeclient", "forgeclientdev", "forgeclientuserdev" -> true;
                default -> false;
            };
        }
        return false;
    }
}
