package com.xxttcrystal.cube_tale_dimensional_rescue.client;

import com.mojang.math.Axis;
import com.xxttcrystal.cube_tale_dimensional_rescue.DimensionalRescue;
import com.xxttcrystal.cube_tale_dimensional_rescue.roll.RollDodge;
import com.xxttcrystal.cube_tale_magic_lib.client.effect.EntityAfterimageModel;
import java.util.ArrayDeque;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderGuiEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.event.level.LevelEvent;

@EventBusSubscriber(modid = DimensionalRescue.MOD_ID, value = Dist.CLIENT)
public final class RollFeedback {
    private record Echo(int actor, Vec3 at, long tick, EntityAfterimageModel.Snapshot body) {}
    private static final ArrayDeque<Echo> ECHOES = new ArrayDeque<>();
    private static final int LIFETIME = 9, FLASH = 6;
    private static long flashUntil;
    private RollFeedback() {}

    public static void show(RollDodge cue) {
        var mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null || !(mc.level.getEntity(cue.actor()) instanceof Player actor)) return;
        long now = mc.level.getGameTime();
        if (actor == mc.player) {
            flashUntil = now + FLASH;
            mc.level.playLocalSound(actor.getX(), actor.getY(), actor.getZ(), RollDodge.SOUND.get(),
                    SoundSource.PLAYERS, .75f, 1, false);
        }
        if (mc.player.distanceToSqr(cue.at()) > 48 * 48 || actor.isInvisibleTo(mc.player)) return;
        EntityAfterimageModel.capture(actor, 1).ifPresent(model -> {
            if (ECHOES.size() >= 32) ECHOES.removeFirst();
            ECHOES.addLast(new Echo(cue.actor(), cue.at(), now, model));
        });
    }

    @SubscribeEvent public static void unload(LevelEvent.Unload event) {
        if (event.getLevel() instanceof ClientLevel) {
            ECHOES.clear();
            flashUntil = 0;
        }
    }

    @SubscribeEvent public static void render(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS || ECHOES.isEmpty()) return;
        var mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) return;
        long now = mc.level.getGameTime();
        float partial = event.getPartialTick().getGameTimeDeltaPartialTick(false);
        var camera = event.getCamera().getPosition();
        var buffers = mc.renderBuffers().bufferSource();
        ECHOES.removeIf(e -> now - e.tick >= LIFETIME || !(mc.level.getEntity(e.actor) instanceof Player p)
                || p.isInvisibleTo(mc.player));
        for (var echo : ECHOES) {
            Vec3 offset = echo.at.subtract(camera);
            if (offset.lengthSqr() > 48 * 48) continue;
            // Avoid looking through our own face at the start of a first person roll.
            if (echo.actor == mc.player.getId() && mc.options.getCameraType().isFirstPerson()
                    && offset.horizontalDistanceSqr() < .36) continue;
            float fade = 1 - (now - echo.tick + partial) / LIFETIME;
            var type = echo.body.renderType();
            echo.body.draw(buffers.getBuffer(type), event.getPoseStack().last().pose(), offset, 0xFFF5DE, .72f * fade);
            buffers.endBatch(type);
        }
    }

    @SubscribeEvent public static void hud(RenderGuiEvent.Pre event) {
        var mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null || mc.options.hideGui || mc.getCameraEntity() != mc.player) return;
        float left = flashUntil - mc.level.getGameTime() - event.getPartialTick().getGameTimeDeltaPartialTick(false);
        if (left <= 0 || left > FLASH) return;
        var gui = event.getGuiGraphics();
        int w = gui.guiWidth(), h = gui.guiHeight(), depth = Math.max(1, Math.min(w, h) / 6);
        int white = (int) (185 * left / FLASH) << 24 | 0xFFFFFF;
        int clear = 0x00FFFFFF;
        gui.fillGradient(0, 0, w, depth, white, clear);
        gui.fillGradient(0, h - depth, w, h, clear, white);
        gui.pose().pushPose();
        gui.pose().translate(w, 0, 0);
        gui.pose().mulPose(Axis.ZP.rotationDegrees(90));
        gui.fillGradient(0, 0, h, depth, white, clear);
        gui.fillGradient(0, w - depth, h, w, clear, white);
        gui.pose().popPose();
    }
}
