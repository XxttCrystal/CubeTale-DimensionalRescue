package com.xxttcrystal.cube_tale_dimensional_rescue.client;

import com.xxttcrystal.cube_tale_dimensional_rescue.DimensionalRescue;
import com.xxttcrystal.cube_tale_dimensional_rescue.character.DragonEntrance;
import com.xxttcrystal.cube_tale_dimensional_rescue.character.DragonEntrancePayload;
import com.xxttcrystal.cube_tale_magic_lib.client.effect.CameraShakeRenderer;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.event.RenderPlayerEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;

@EventBusSubscriber(modid = DimensionalRescue.MOD_ID, value = Dist.CLIENT)
public final class DragonEntranceClient {
    private record Playback(ClientLevel level, DragonEntrancePayload packet, Vec3 center, List<Vec3> sources, float scale) {
        boolean restoring() { return packet.phase() == DragonEntrancePayload.RESTORE; }
        float age(double partial) { return (float)(level.getGameTime() - packet.start() + partial); }
        boolean nearby(Vec3 point) { return center.distanceToSqr(point) <= Math.pow(scale * 11, 2); }
    }
    private static Playback active;
    private DragonEntranceClient() {}

    public static void accept(DragonEntrancePayload packet) {
        var level = Minecraft.getInstance().level;
        if (level == null || level.dimension() != Level.END || packet.phase() == DragonEntrancePayload.STOP) { active = null; return; }
        if (packet.pillars().isEmpty()) return;
        var center = Vec3.atBottomCenterOf(packet.center());
        var sources = packet.pillars().stream().map(top -> Vec3.atBottomCenterOf(top).add(0, 2, 0)).toList();
        double radius = sources.stream().mapToDouble(tip -> Math.hypot(tip.x - center.x, tip.z - center.z)).max().orElseThrow();
        active = new Playback(level, packet, center, sources, (float)Math.clamp(radius * 1.65 / 4.09, 1, 32));
    }

    private static Playback current() {
        if (active != null && (active.level != Minecraft.getInstance().level || active.age(0) >=
                (active.restoring() ? (active.sources.size() + 2) * DragonEntrance.STEP : DragonEntrance.ENTRANCE_TICKS))) active = null;
        return active;
    }

    @SubscribeEvent static void render(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS) return;
        var scene = current();
        if (scene == null || !scene.nearby(event.getCamera().getPosition())) return;
        float age = Math.max(0, scene.age(event.getPartialTick().getGameTimeDeltaPartialTick(false)));
        DragonEntranceScene.draw(event, scene.center, scene.scale, age, scene.sources, scene.restoring());
    }

    @SubscribeEvent static void shake(ViewportEvent.ComputeCameraAngles event) {
        var scene = current();
        if (scene != null && !scene.restoring() && scene.nearby(event.getCamera().getPosition()))
            CameraShakeRenderer.apply(event, DragonEntranceScene.SUMMON_SHAKE, scene.age(event.getPartialTick()), scene.packet.target().hashCode());
    }

    @SubscribeEvent static void reveal(RenderPlayerEvent.Pre event) {
        var scene = current();
        if (scene != null && !scene.restoring() && scene.age(0) < 51 && scene.nearby(event.getEntity().position())
                && scene.packet.target().equals(event.getEntity().getUUID())) event.setCanceled(true);
    }

    @SubscribeEvent static void logout(ClientPlayerNetworkEvent.LoggingOut event) { active = null; }
}
