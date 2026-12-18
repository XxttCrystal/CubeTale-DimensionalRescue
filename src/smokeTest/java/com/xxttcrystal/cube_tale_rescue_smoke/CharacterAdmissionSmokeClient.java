package com.xxttcrystal.cube_tale_rescue_smoke;

import com.mojang.logging.LogUtils;
import com.xxttcrystal.cube_tale_dimensional_rescue.api.Characters;
import com.xxttcrystal.cube_tale_dimensional_rescue.character.CharacterPackets;
import com.xxttcrystal.cube_tale_dimensional_rescue.client.CharacterSelectionClient;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.DisconnectedScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.minecraft.network.Connection;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.network.protocol.common.ServerboundCustomPayloadPacket;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

@EventBusSubscriber(modid = "cube_tale_rescue_smoke", value = Dist.CLIENT)
public final class CharacterAdmissionSmokeClient {
    private static CharacterAdmissionSmokeClient suite;
    private final Minecraft mc = Minecraft.getInstance();
    private final Path server = mc.gameDirectory.toPath().toAbsolutePath().normalize().resolveSibling("rescue-admission-server");
    private final List<String> checks = new ArrayList<>();
    private final long deadline = System.nanoTime() + 130_000_000_000L;
    private int phase;
    private int ticks;
    private UUID rejectedSession;

    @SubscribeEvent public static void tick(ClientTickEvent.Post event) {
        if (!Boolean.getBoolean("cubetale.admissionSmokeClient")) return;
        if (suite == null) suite = new CharacterAdmissionSmokeClient();
        suite.advance();
    }

    private void advance() {
        if (phase < 0) return;
        try {
            if (System.nanoTime() > deadline) throw new AssertionError("Timed out at phase " + phase + ", screen " + mc.screen);
            ticks++;
            switch (phase) {
                case 0 -> {
                    if (mc.getOverlay() != null || !Files.exists(server.resolve("admission-state.txt"))) return;
                    if (!(mc.screen instanceof TitleScreen) && (mc.screen == null
                            || !mc.screen.getClass().getSimpleName().equals("AccessibilityOnboardingScreen"))) return;
                    mc.options.pauseOnLostFocus = false;
                    mc.options.onboardAccessibility = false;
                    mc.options.save();
                    connect();
                }
                case 1 -> {
                    if (!selectionOpen() || ticks < 30) return;
                    checkPreEntry("waiting for a first selection");
                    mc.screen.onClose();
                    next();
                }
                case 2 -> {
                    if (!(mc.screen instanceof DisconnectedScreen)) return;
                    checkPreEntry("after cancellation");
                    connect();
                }
                case 3 -> {
                    if (!selectionOpen()) return;
                    var offer = offer();
                    check("Empty is first and selected without automatically joining", offer.candidates().getFirst().equals(Characters.EMPTY));
                    check("Stariver is offered on multiplayer login", offer.candidates().contains(Characters.STARIVER));
                    send(new CharacterPackets.Commit(UUID.randomUUID(), Characters.EMPTY));
                    send(new CharacterPackets.Commit(offer.session(), CharacterSmokeFixtures.UNAVAILABLE));
                    rejectedSession = offer.session();
                    next();
                }
                case 4 -> {
                    if (!selectionOpen() || !offer().rejected() || ticks < 20) return;
                    check("forged session and unavailable profession cannot finish configuration", !offer().session().equals(rejectedSession));
                    checkPreEntry("after invalid packets");
                    var accepted = new CharacterPackets.Commit(offer().session(), Characters.EMPTY);
                    confirm().onPress();
                    send(accepted);
                    next();
                }
                case 5 -> {
                    if (mc.player == null || mc.screen != null || !Characters.selectedId(mc.player).filter(Characters.EMPTY::equals).isPresent()) return;
                    if (ticks < 30) return;
                    check("confirmed Empty enters the dedicated world exactly once", Files.readString(server.resolve("admission-state.txt")).startsWith("1 1 "));
                    mc.level.disconnect();
                    mc.disconnect(new TitleScreen());
                    next();
                }
                case 6 -> {
                    if (ticks < 20) return;
                    connect();
                }
                case 7 -> {
                    checkNoSelection();
                    if (mc.player == null || mc.screen != null || ticks < 30) return;
                    check("reconnecting restores Empty and skips selection", Characters.selectedId(mc.player).filter(Characters.EMPTY::equals).isPresent());
                    finish(null);
                }
                default -> throw new AssertionError(phase);
            }
        } catch (Throwable failure) {
            finish(failure);
        }
    }

    private void connect() {
        String address = "127.0.0.1:25579";
        ConnectScreen.startConnecting(new TitleScreen(), mc, ServerAddress.parseString(address),
                new ServerData("Admission smoke", address, ServerData.Type.OTHER), false, null);
        next();
    }

    private void next() { phase++; ticks = 0; }

    private boolean selectionOpen() { return mc.screen != null && mc.screen.getClass().getSimpleName().equals("CharacterSelectionScreen"); }

    private void checkNoSelection() {
        if (selectionOpen()) throw new AssertionError("Saved profession opened admission GUI");
    }

    private void checkPreEntry(String when) throws Exception {
        check("no client player or level " + when, mc.player == null && mc.level == null && mc.getSingleplayerServer() == null);
        check("no server player, logins, chunk watches or chunk sends " + when, Files.readString(server.resolve("admission-state.txt")).equals("0 0 0 0"));
    }

    private Button confirm() {
        return mc.screen.children().stream().filter(Button.class::isInstance).map(Button.class::cast)
                .filter(button -> button.getMessage().getContents() instanceof TranslatableContents text && text.getKey().endsWith(".confirm"))
                .findFirst().orElseThrow();
    }

    private CharacterPackets.Choices offer() throws ReflectiveOperationException {
        var field = mc.screen.getClass().getDeclaredField("choices");
        field.setAccessible(true);
        return (CharacterPackets.Choices) field.get(mc.screen);
    }

    private void send(CharacterPackets.Commit commit) throws ReflectiveOperationException {
        var field = CharacterSelectionClient.class.getDeclaredField("configuring");
        field.setAccessible(true);
        ((Connection) field.get(null)).send(new ServerboundCustomPayloadPacket(new CharacterPackets.AdmissionCommit(commit)));
    }

    private void check(String name, boolean condition) {
        if (!condition) throw new AssertionError(name);
        checks.add(name);
    }

    private void finish(Throwable failure) {
        phase = -1;
        if (failure != null) LogUtils.getLogger().error("Admission smoke failed", failure);
        try {
            Files.writeString(mc.gameDirectory.toPath().resolve("admission-client-report.txt"),
                    (failure == null ? "passed" : failure.toString()) + "\n" + String.join("\n", checks) + "\n");
            Files.writeString(server.resolve("admission-done.txt"), "done");
        } catch (Exception exception) {
            LogUtils.getLogger().error("Could not write admission smoke reports", exception);
        }
        mc.stop();
    }
}
