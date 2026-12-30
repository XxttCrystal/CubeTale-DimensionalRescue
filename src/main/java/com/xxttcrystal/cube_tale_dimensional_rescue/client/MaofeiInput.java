package com.xxttcrystal.cube_tale_dimensional_rescue.client;

import com.xxttcrystal.cube_tale_dimensional_rescue.DimensionalRescue;
import com.xxttcrystal.cube_tale_dimensional_rescue.character.Maofei;
import com.xxttcrystal.cube_tale_dimensional_rescue.item.RescueItems;
import net.minecraft.client.Minecraft;
import net.minecraft.world.InteractionHand;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.InputEvent;

/** A free shift must not bounce back on vanilla's held-use retry. */
@EventBusSubscriber(modid = DimensionalRescue.MOD_ID, value = Dist.CLIENT)
public final class MaofeiInput {
    private static final net.minecraft.client.KeyMapping SWITCH = new net.minecraft.client.KeyMapping(
            "key.cube_tale_dimensional_rescue.maofei_switch", net.neoforged.neoforge.client.settings.KeyConflictContext.IN_GAME,
            com.mojang.blaze3d.platform.InputConstants.Type.KEYSYM, org.lwjgl.glfw.GLFW.GLFW_KEY_UNKNOWN, "key.categories.gameplay");
    private static boolean held;

    @SubscribeEvent public static void register(net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent event) {
        event.register(SWITCH);
    }

    @SubscribeEvent(priority = EventPriority.LOW)
    public static void use(InputEvent.InteractionKeyMappingTriggered event) {
        var player = Minecraft.getInstance().player;
        if (!event.isUseItem() || event.getHand() != InteractionHand.MAIN_HAND || player == null
                || !player.getMainHandItem().is(RescueItems.MAOFEI_BLADE.get()) || !Maofei.owner(player)) return;
        if (held) {
            event.setCanceled(true);
            event.setSwingHand(false);
        }
        held = true;
    }

    @SubscribeEvent public static void release(ClientTickEvent.Post event) {
        var mc = Minecraft.getInstance();
        if (mc.player == null || !mc.options.keyUse.isDown()) held = false;
        if (SWITCH.consumeClick()) {
            while (SWITCH.consumeClick()) { /* collapse repeats */ }
            if (mc.player != null && mc.gameMode != null && mc.screen == null && !held
                    && Maofei.owner(mc.player) && mc.player.getMainHandItem().is(RescueItems.MAOFEI_BLADE.get()))
                mc.gameMode.useItem(mc.player, InteractionHand.MAIN_HAND);
        }
    }
}
