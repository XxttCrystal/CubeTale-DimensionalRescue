package com.xxttcrystal.cube_tale_dimensional_rescue.character;

import com.mojang.authlib.GameProfile;
import com.mojang.logging.LogUtils;
import com.xxttcrystal.cube_tale_dimensional_rescue.DimensionalRescue;
import com.xxttcrystal.cube_tale_dimensional_rescue.api.CharacterEligibility;
import com.xxttcrystal.cube_tale_dimensional_rescue.mixin.ConfigurationServerAccess;
import io.netty.util.AttributeKey;
import java.io.IOException;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;
import java.util.function.Consumer;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ConfigurationTask;
import net.minecraft.server.network.ServerConfigurationPacketListenerImpl;
import net.minecraft.world.level.storage.LevelResource;
import net.neoforged.neoforge.network.configuration.ICustomConfigurationTask;
import net.neoforged.neoforge.network.event.RegisterConfigurationTasksEvent;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import net.neoforged.neoforge.network.registration.NetworkRegistry;
import org.jetbrains.annotations.Nullable;

public final class CharacterAdmission {
    private static final ConfigurationTask.Type TASK = new ConfigurationTask.Type(DimensionalRescue.id("character_selection"));
    private static final AttributeKey<Offer> OFFER = AttributeKey.valueOf(CharacterAdmission.class, "character_offer");
    private static final AttributeKey<ResourceLocation> APPROVED = AttributeKey.valueOf(CharacterAdmission.class, "approved_character");
    private static final Map<MinecraftServer, LocalChoice> LOCAL_CHOICES = Collections.synchronizedMap(new WeakHashMap<>());

    private CharacterAdmission() {}

    public static void bindLocalChoice(MinecraftServer server, UUID player, ResourceLocation character) {
        LOCAL_CHOICES.put(server, new LocalChoice(player, character));
    }

    public static CharacterEligibility fromSave(GameProfile profile, CompoundTag level, @Nullable CompoundTag player) {
        var state = CharacterSelection.savedState(player);
        return new CharacterEligibility(profile, level.getString("LevelName"),
                net.minecraft.world.Difficulty.byId(level.getByte("Difficulty")),
                net.minecraft.world.level.GameType.byId(level.getInt("GameType")), level.getBoolean("hardcore"),
                state.id(), state.initialized(), state.dismissed());
    }

    @Nullable
    public static CompoundTag readTag(Path file) {
        try {
            return NbtIo.readCompressed(file, NbtAccounter.create(64L * 1024 * 1024));
        } catch (NoSuchFileException ignored) {
            return null;
        } catch (IOException | RuntimeException exception) {
            LogUtils.getLogger().warn("Could not read character selection data from {}", file, exception);
            return null;
        }
    }

    static void registerTask(RegisterConfigurationTasksEvent event) {
        if (event.getListener() instanceof ServerConfigurationPacketListenerImpl listener
                && NetworkRegistry.hasChannel(listener, CharacterPackets.AdmissionChoices.TYPE.id())
                && NetworkRegistry.hasChannel(listener, CharacterPackets.AdmissionCommit.TYPE.id())) {
            event.register(new SelectCharacter(listener));
        }
    }

    private static CharacterEligibility eligibility(MinecraftServer server, GameProfile profile) {
        CompoundTag player = server.isSingleplayerOwner(profile) ? server.getWorldData().getLoadedPlayerTag() : null;
        if (player == null) {
            Path directory = server.getWorldPath(LevelResource.PLAYER_DATA_DIR);
            player = readTag(directory.resolve(profile.getId() + ".dat"));
            if (player == null) player = readTag(directory.resolve(profile.getId() + ".dat_old"));
        }
        return CharacterSelection.eligibility(profile, server.getWorldData(), CharacterSelection.savedState(player));
    }

    static void commit(CharacterPackets.Commit packet, IPayloadContext context) {
        Connection connection = context.connection();
        var slot = connection.channel().attr(OFFER);
        Offer offer = slot.get();
        if (offer == null || !offer.session().equals(packet.session())) return;
        var current = CharacterSelection.candidates(eligibility(offer.server(), offer.profile()));
        if (!offer.candidates().contains(packet.character()) || !current.contains(packet.character())) {
            Offer retry = new Offer(UUID.randomUUID(), current, offer.server(), offer.profile());
            if (slot.compareAndSet(offer, retry)) context.reply(new CharacterPackets.AdmissionChoices(retry.choices(true)));
            return;
        }
        if (!slot.compareAndSet(offer, null)) return;
        connection.channel().attr(APPROVED).set(packet.character());
        context.finishCurrentTask(TASK);
    }

    @Nullable
    static ResourceLocation takeChoice(ServerPlayer player) {
        return player.connection.getConnection().channel().attr(APPROVED).getAndSet(null);
    }

    private record SelectCharacter(ServerConfigurationPacketListenerImpl listener) implements ICustomConfigurationTask {
        @Override public ConfigurationTask.Type type() { return TASK; }

        @Override
        public void run(Consumer<CustomPacketPayload> sender) {
            MinecraftServer server = ((ConfigurationServerAccess) listener).rescue$getServer();
            // The handshake can call this from the network thread. Read world settings on the server thread.
            server.execute(() -> {
                Connection connection = listener.getConnection();
                if (!connection.isConnected()) return;
                GameProfile profile = listener.getOwner();
                CharacterEligibility eligibility = CharacterAdmission.eligibility(server, profile);
                LocalChoice local = connection.isMemoryConnection() && server.isSingleplayerOwner(profile)
                        ? LOCAL_CHOICES.remove(server) : null;
                if (eligibility.skipSelection()) {
                    listener.finishCurrentTask(TASK);
                    return;
                }
                var choices = CharacterSelection.candidates(eligibility);
                if (local != null && local.player().equals(profile.getId()) && choices.contains(local.character())) {
                    connection.channel().attr(APPROVED).set(local.character());
                    listener.finishCurrentTask(TASK);
                    return;
                }
                Offer offer = new Offer(UUID.randomUUID(), choices, server, profile);
                connection.channel().attr(OFFER).set(offer);
                sender.accept(new CharacterPackets.AdmissionChoices(offer.choices(false)));
            });
        }
    }

    private record Offer(UUID session, List<ResourceLocation> candidates, MinecraftServer server, GameProfile profile) {
        CharacterPackets.Choices choices(boolean rejected) { return new CharacterPackets.Choices(session, candidates, rejected); }
    }

    private record LocalChoice(UUID player, ResourceLocation character) {}
}
