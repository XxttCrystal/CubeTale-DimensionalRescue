package com.xxttcrystal.cube_tale_dimensional_rescue.client;

import com.xxttcrystal.cube_tale_dimensional_rescue.DimensionalRescue;
import com.xxttcrystal.cube_tale_dimensional_rescue.character.CharacterPackets;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.network.Connection;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;

@EventBusSubscriber(modid = DimensionalRescue.MOD_ID, value = Dist.CLIENT)
public final class CharacterSelectionClient {
    private static CharacterPackets.Choices pending;
    private static Connection configuring;

    private CharacterSelectionClient() {}

    public static void show(CharacterPackets.Choices choices) {
        pending = choices;
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.screen instanceof CharacterSelectionScreen screen) screen.update(choices);
    }

    public static void showAdmission(CharacterPackets.Choices choices, IPayloadContext context) {
        Minecraft minecraft = Minecraft.getInstance();
        if (!context.connection().isConnected()) return;
        if (configuring == context.connection() && minecraft.screen instanceof CharacterSelectionScreen screen) {
            screen.update(choices);
            return;
        }
        configuring = context.connection();
        minecraft.setScreen(new CharacterSelectionScreen(choices,
                commit -> context.reply(new CharacterPackets.AdmissionCommit(commit)),
                () -> context.connection().disconnect(Component.translatable("disconnect.quitting"))));
    }

    public static void finish(CharacterPackets.Finished ignored) {
        pending = null;
        configuring = null;
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.screen instanceof CharacterSelectionScreen) minecraft.setScreen(null);
    }

    @SubscribeEvent
    public static void tick(ClientTickEvent.Post event) {
        Minecraft minecraft = Minecraft.getInstance();
        Connection connection = configuring;
        if (connection != null) {
            // Replacing ConnectScreen transfers responsibility for ticking the remote connection.
            if (!connection.isMemoryConnection() && minecraft.screen instanceof CharacterSelectionScreen
                    && minecraft.player == null) connection.tick();
            if (!connection.isConnected() && configuring == connection) configuring = null;
        }
        if (pending != null && minecraft.player != null && minecraft.level != null
                && !(minecraft.screen instanceof CharacterSelectionScreen)) {
            minecraft.setScreen(new CharacterSelectionScreen(pending, PacketDistributor::sendToServer, () -> {
                if (minecraft.level != null) minecraft.level.disconnect();
                minecraft.disconnect(new TitleScreen());
            }));
        }
    }

    @SubscribeEvent
    public static void disconnect(ClientPlayerNetworkEvent.LoggingOut event) {
        pending = null;
        configuring = null;
    }
}
