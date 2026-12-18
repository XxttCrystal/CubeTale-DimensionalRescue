package com.xxttcrystal.cube_tale_dimensional_rescue.client.trace;

import com.mojang.blaze3d.platform.InputConstants;
import com.xxttcrystal.cube_tale_dimensional_rescue.DimensionalRescue;
import com.xxttcrystal.cube_tale_dimensional_rescue.character.trace.TracePackets.Snapshot;
import com.xxttcrystal.cube_tale_dimensional_rescue.character.trace.TraceService;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.settings.KeyConflictContext;
import org.lwjgl.glfw.GLFW;

@EventBusSubscriber(modid = DimensionalRescue.MOD_ID, value = Dist.CLIENT)
public final class TraceClient {
    public static final KeyMapping OPEN = new KeyMapping("key.cube_tale_dimensional_rescue.traces",
            KeyConflictContext.IN_GAME, InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_SEMICOLON,
            "key.categories.cube_tale_dimensional_rescue");
    private static Snapshot current;
    private static boolean held;

    private TraceClient() {}

    @SubscribeEvent public static void register(RegisterKeyMappingsEvent e) { e.register(OPEN); }

    public static void accept(Snapshot snapshot) {
        current = snapshot;
        if (Minecraft.getInstance().screen instanceof TraceScreen screen) screen.update(snapshot);
    }

    @SubscribeEvent
    public static void tick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (!OPEN.isDown()) held = false;
        while (OPEN.consumeClick()) {
            if (held || mc.player == null || mc.screen != null || !mc.player.isAlive()) continue;
            held = OPEN.isDown();
            if (current == null) mc.player.displayClientMessage(TraceService.text("unavailable"), true);
            else mc.setScreen(new TraceScreen(current));
        }
    }

    @SubscribeEvent
    public static void disconnect(ClientPlayerNetworkEvent.LoggingOut event) {
        current = null;
        held = false;
        TraceScreen.clearHistory();
    }
}
