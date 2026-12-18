package com.xxttcrystal.cube_tale_rescue_smoke;

import com.xxttcrystal.cube_tale_dimensional_rescue.client.DragonEntranceScene;
import com.xxttcrystal.cube_tale_magic_lib.client.effect.CameraShakeRenderer;
import java.io.IOException;
import java.nio.file.Files;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.boss.enderdragon.EndCrystal;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.event.RenderPlayerEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;

@EventBusSubscriber(modid = CharacterSmokeFixtures.MOD_ID, value = Dist.CLIENT)
public final class DragonEntrancePreview {
    private static final Vec3 CENTER = new Vec3(256.5, 141, 0.5);
    private static final int END = 88;
    private static boolean active;
    private static boolean rendered;
    private static int frame;
    private static boolean oldHud;
    private static CameraType oldCamera;

    static void stage(ServerPlayer player) {
        var level = player.server.getLevel(Level.END);
        BlockPos floor = BlockPos.containing(CENTER).below();
        for (int east = -6; east <= 6; east++) {
            for (int south = -6; south <= 6; south++) {
                int radius = east * east + south * south;
                if (radius > 38) continue;
                BlockPos block = floor.offset(east, 0, south);
                level.setBlockAndUpdate(block.below(), Blocks.END_STONE.defaultBlockState());
                var surface = radius == 0 || radius >= 24 ? Blocks.OBSIDIAN : radius <= 7 ? Blocks.END_PORTAL : radius <= 12 ? Blocks.BEDROCK : Blocks.END_STONE;
                level.setBlockAndUpdate(block, surface.defaultBlockState());
            }
        }
        for (int station = 0; station < 4; station++) {
            double angle = station * Math.PI / 2;
            Vec3 base = CENTER.add(5 * Math.cos(angle), 0, 5 * Math.sin(angle));
            level.setBlockAndUpdate(BlockPos.containing(base), Blocks.OBSIDIAN.defaultBlockState());
            var crystal = EntityType.END_CRYSTAL.create(level);
            crystal.moveTo(base.x, base.y + 1, base.z, 0, 0);
            level.addFreshEntity(crystal);
        }
        player.teleportTo(level, CENTER.x, CENTER.y, CENTER.z, -32, 0);
        player.setYHeadRot(-32);
    }

    static boolean ready(Minecraft game) {
        return game.level != null && game.level.dimension() == Level.END && game.player != null && game.screen == null
                && game.player.position().distanceToSqr(CENTER) < 1
                && game.level.getEntitiesOfClass(EndCrystal.class, new AABB(CENTER, CENTER).inflate(8)).size() == 4;
    }

    static void begin(Minecraft game) {
        oldHud = game.options.hideGui;
        oldCamera = game.options.getCameraType();
        var camera = EntityType.MARKER.create(game.level);
        camera.moveTo(CENTER.x + 6.5, CENTER.y + 5.8, CENTER.z + 10.5, 148.2f, 21.5f);
        camera.setOldPosAndRot();
        game.setCameraEntity(camera);
        game.options.setCameraType(CameraType.FIRST_PERSON);
        game.options.hideGui = true;
        active = true;
        frame = 0;
    }

    static boolean complete() { return frame == END; }

    @SubscribeEvent
    static void shake(ViewportEvent.ComputeCameraAngles event) {
        if (active) CameraShakeRenderer.apply(event, DragonEntranceScene.SUMMON_SHAKE, frame, 19427);
    }

    static void restore(Minecraft game) {
        game.setCameraEntity(game.player);
        game.options.setCameraType(oldCamera);
        game.options.hideGui = oldHud;
        active = false;
    }

    @SubscribeEvent
    static void silhouette(RenderPlayerEvent.Pre event) {
        if (active && frame < 51 && event.getEntity() == Minecraft.getInstance().player) event.setCanceled(true);
    }

    private static float ramp(double value, double start, double end) {
        float fraction = (float) Math.clamp((value - start) / (end - start), 0, 1);
        return fraction * fraction * (3 - 2 * fraction);
    }

    @SubscribeEvent
    static void render(RenderLevelStageEvent event) {
        if (!active || frame >= END || event.getStage() != RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS) return;
        var game = Minecraft.getInstance();
        var sources = game.level.getEntitiesOfClass(EndCrystal.class, new AABB(CENTER, CENTER).inflate(8)).stream().map(crystal ->
                crystal.position().add(0, 2 + net.minecraft.client.renderer.entity.EndCrystalRenderer.getY(crystal,
                        event.getPartialTick().getGameTimeDeltaPartialTick(false)), 0)).toList();
        DragonEntranceScene.draw(event, CENTER, 1, frame, sources, false);
        rendered = true;
    }

    @SubscribeEvent
    static void capture(RenderFrameEvent.Post event) throws IOException {
        if (!active || !rendered || frame >= END) return;
        var game = Minecraft.getInstance();
        var directory = game.gameDirectory.toPath().resolve("entrance-frames");
        Files.createDirectories(directory);
        try (var image = Screenshot.takeScreenshot(game.getMainRenderTarget())) {
            image.writeToFile(directory.resolve("frame-%03d.png".formatted(frame)));
        }
        rendered = false;
        frame++;
        float approach = ramp(frame, 53, 79);
        var camera = game.getCameraEntity();
        camera.moveTo(CENTER.x + 6.5 - 3.8 * approach, CENTER.y + 5.8 - 3.65 * approach,
                CENTER.z + 10.5 - 6.1 * approach, 148.2f, 21.5f - 10 * approach);
        camera.setOldPosAndRot();
    }

    private DragonEntrancePreview() {}
}
