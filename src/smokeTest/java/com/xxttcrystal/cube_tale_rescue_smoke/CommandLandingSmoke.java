package com.xxttcrystal.cube_tale_rescue_smoke;

import static com.xxttcrystal.cube_tale_dimensional_rescue.ice.IceSkills.COMMAND;

import com.xxttcrystal.cube_tale_dimensional_rescue.ice.FrostGuard;
import com.xxttcrystal.cube_tale_magic_lib.api.spell.*;
import com.xxttcrystal.cube_tale_magic_lib.client.spell.SpellPreviewClient;
import com.xxttcrystal.cube_tale_magic_lib.mana.Mana;
import java.util.List;
import java.util.function.BiConsumer;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

/** Each scene uses a separate lane of the disposable flat world. */
final class CommandLandingSmoke {
    private enum Scene {
        HIGH(1, null), LOW(1, null), GAP(1, null), UNEVEN(1, null), UP(1, 1.0), DOWN(2, -1.0),
        WALL_SLAB(3, .5), VOID(5, 0.0), PLATFORM(5, 2.0);
        final int distance;
        final Double height;
        Scene(int distance, Double height) { this.distance = distance; this.height = height; }
    }
    private Scene scene = Scene.HIGH;
    private long started = -1;
    private Vec3 preview;
    private FrostGuard slam;

    private void prepare(ServerPlayer p) {
        int x = 3 * scene.ordinal() - 12;
        var at = new BlockPos(x, -60, scene.distance);
        var level = p.serverLevel();
        var stone = Blocks.STONE.defaultBlockState();
        var air = Blocks.AIR.defaultBlockState();
        var slab = Blocks.STONE_SLAB.defaultBlockState();
        switch (scene) {
            case HIGH -> {
                level.setBlockAndUpdate(at, stone);
                level.setBlockAndUpdate(at.above(), slab);
            }
            case LOW -> {
                level.setBlockAndUpdate(at.below(), air);
                level.setBlockAndUpdate(at.below(2), slab);
            }
            case UNEVEN, UP -> {
                level.setBlockAndUpdate(at, stone);
                if (scene == Scene.UNEVEN) level.setBlockAndUpdate(at.east().below(), air);
            }
            case DOWN -> level.setBlockAndUpdate(at.below(), air);
            case WALL_SLAB -> {
                level.setBlockAndUpdate(at.north(), stone);
                level.setBlockAndUpdate(at.north().above(), stone);
                level.setBlockAndUpdate(at, slab);
            }
            case GAP, VOID -> {
                for (int i = 1; i <= 4; i++) level.setBlockAndUpdate(at.below(i), air);
            }
            case PLATFORM -> {
                level.setBlockAndUpdate(at, stone);
                level.setBlockAndUpdate(at.above(), stone);
                level.setBlockAndUpdate(at.above(5), stone);
            }
        }
        IceActiveSmoke.move(p, x + (scene == Scene.UP || scene == Scene.UNEVEN ? .35 : 0), 0, 0, 45);
        SpellCaster.refresh(p, CharacterSkills.available(p));
        Mana.set(p, Mana.max(p));
        started = level.getGameTime();
    }

    List<String> client(Minecraft mc, BiConsumer<Boolean,String> check) {
        mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
        if (started < 0 || preview != null || mc.level.getGameTime() - started < 13) return List.of();
        var aim = SpellPreviewClient.current().orElse(null);
        check.accept(aim != null && aim.spell() == COMMAND.get(), scene + " selected");
        var mark = aim.areas().getFirst();
        preview = mark.feet();
        if (scene.height == null) {
            check.accept(aim.areas().size() == 1 && mark.indicator().argb() == 0xCBFF626B, scene + " blocked preview");
        } else {
            var expected = mc.player.position().add(0, scene.height, scene.distance);
            check.accept(aim.areas().size() == 2 && preview.distanceToSqr(expected) < .001, scene + " preview " + preview);
        }
        return List.of("command-" + scene.name());
    }

    boolean tick(ServerPlayer p, BiConsumer<Boolean,String> check) {
        if (started < 0) prepare(p);
        long age = p.level().getGameTime() - started;
        if (age > 80) throw new AssertionError("missing preview " + scene);
        if (preview == null || age < 18) return false;
        if (slam != null) {
            if (slam.age() < 14) return false;
            if (scene == Scene.PLATFORM) {
                check.accept(slam.position().distanceToSqr(preview) < .001, "slam landed under ceiling");
                return true;
            }
            slam.discard();
            slam = null;
        } else {
            var result = SpellCaster.cast(p, COMMAND, CastSource.PLAYER);
            if (scene.height == null) {
                check.accept(!result.succeeded() && Mana.get(p) == 200 && SpellCaster.cooldown(p, COMMAND) == 0,
                        scene + " rejected without cost");
            } else {
                check.accept(result.succeeded() && Mana.get(p) == 155, scene + " summon fee");
                boolean fourth = scene.distance == 5;
                var spawn = preview.add(0, fourth ? 3 : 0, 0);
                var guards = p.level().getEntitiesOfClass(FrostGuard.class, p.getBoundingBox().inflate(32), FrostGuard::isAlive);
                check.accept(guards.size() == (fourth ? 4 : scene.distance), scene + " count");
                var guard = guards.stream().filter(g -> g.position().distanceToSqr(spawn) < .001).findFirst().orElseThrow();
                if (fourth) {
                    check.accept(guard.motion() == FrostGuard.Motion.SLAM, scene + " slam at preview");
                    SpellCaster.refresh(p, CharacterSkills.available(p));
                    check.accept(!SpellCaster.cast(p, COMMAND, CastSource.PLAYER).succeeded(), "four guard cap");
                    slam = guard;
                    return false;
                }
            }
        }
        scene = Scene.values()[scene.ordinal() + 1];
        started = -1;
        preview = null;
        return false;
    }
}
