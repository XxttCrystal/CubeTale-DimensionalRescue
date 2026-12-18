package com.xxttcrystal.cube_tale_dimensional_rescue.client;

import com.xxttcrystal.cube_tale_dimensional_rescue.api.CharacterEligibility;
import com.xxttcrystal.cube_tale_dimensional_rescue.character.CharacterAdmission;
import com.xxttcrystal.cube_tale_dimensional_rescue.character.CharacterPackets;
import com.xxttcrystal.cube_tale_dimensional_rescue.character.CharacterSelection;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.LevelSettings;
import org.jetbrains.annotations.Nullable;

public final class LocalCharacterSelection {
    // Only the client thread handles the launch. The choice is handed to the exact server created by that launch.
    private static Launch pending;

    private LocalCharacterSelection() {}

    public static boolean fresh(String worldId, LevelSettings settings, Runnable enter, Runnable cancel) {
        if (isResuming(worldId)) return false;
        pending = null;
        var profile = Minecraft.getInstance().getGameProfile();
        var eligibility = new CharacterEligibility(profile, settings.levelName(), settings.difficulty(),
                settings.gameType(), settings.hardcore(), Optional.empty(), false, false);
        return show(worldId, eligibility, enter, cancel);
    }

    public static boolean existing(String worldId, Runnable enter, Runnable cancel) {
        if (isResuming(worldId)) return false;
        pending = null;
        Minecraft minecraft = Minecraft.getInstance();
        var profile = minecraft.getGameProfile();
        Path root = minecraft.getLevelSource().getBaseDir().toAbsolutePath().normalize();
        Path world = root.resolve(worldId).normalize();
        if (!root.equals(world.getParent()) || !Files.isDirectory(world)) return false;
        var validator = minecraft.getLevelSource().getWorldDirValidator();
        Path players = world.resolve("playerdata");
        Path save = world.resolve("level.dat");
        Path backup = world.resolve("level.dat_old");
        Path playerSave = players.resolve(profile.getId() + ".dat");
        Path playerBackup = players.resolve(profile.getId() + ".dat_old");
        try {
            for (Path file : new Path[]{world, save, backup, players, playerSave, playerBackup}) {
                if (Files.isSymbolicLink(file) && !validator.validateSymlink(file).isEmpty()) return false;
            }
        } catch (IOException exception) {
            return false; // Leave vanilla's storage and recovery screens in charge.
        }
        CompoundTag raw = CharacterAdmission.readTag(save);
        if (raw == null) raw = CharacterAdmission.readTag(backup);
        CompoundTag level = raw == null ? new CompoundTag() : raw.getCompound("Data");
        if (level.getString("LevelName").isEmpty()) level.putString("LevelName", worldId);
        CompoundTag player = level.contains("Player", Tag.TAG_COMPOUND) ? level.getCompound("Player") : null;
        if (player == null) player = CharacterAdmission.readTag(playerSave);
        if (player == null) player = CharacterAdmission.readTag(playerBackup);
        var eligibility = CharacterAdmission.fromSave(profile, level, player);
        return !eligibility.skipSelection() && show(worldId, eligibility, enter, cancel);
    }

    private static boolean isResuming(String worldId) {
        if (pending == null || !pending.resumeEntry || !pending.worldId.equals(worldId)) return false;
        pending.resumeEntry = false;
        return true;
    }

    private static boolean show(String worldId, CharacterEligibility eligibility, Runnable enter, Runnable cancel) {
        Minecraft minecraft = Minecraft.getInstance();
        var choices = new CharacterPackets.Choices(UUID.randomUUID(), CharacterSelection.candidates(eligibility), false);
        minecraft.setScreen(new CharacterSelectionScreen(choices, packet -> {
            if (!choices.session().equals(packet.session()) || !choices.candidates().contains(packet.character())) return;
            pending = new Launch(worldId, eligibility.playerId(), packet.character());
            try {
                enter.run();
            } catch (RuntimeException | Error exception) {
                pending = null;
                throw exception;
            }
        }, () -> {
            pending = null;
            cancel.run();
            if (minecraft.screen instanceof CharacterSelectionScreen) minecraft.setScreen(new TitleScreen());
        }));
        return true;
    }

    public static void resumeCreation(String worldId, Runnable create) {
        isResuming(worldId);
        create.run();
    }

    @Nullable
    public static Launch takeLaunch(String worldId) {
        Launch launch = pending;
        pending = null;
        return launch != null && launch.worldId.equals(worldId) ? launch : null;
    }

    public static final class Launch {
        private final String worldId;
        private final UUID player;
        private final ResourceLocation character;
        private boolean resumeEntry = true;

        private Launch(String worldId, UUID player, ResourceLocation character) {
            this.worldId = worldId;
            this.player = player;
            this.character = character;
        }

        public void bind(MinecraftServer server) { CharacterAdmission.bindLocalChoice(server, player, character); }
    }
}
