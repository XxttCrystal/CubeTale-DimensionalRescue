package com.xxttcrystal.cube_tale_rescue_smoke;

import static com.xxttcrystal.cube_tale_dimensional_rescue.ice.IceSkills.CHAIN;

import com.xxttcrystal.cube_tale_magic_lib.api.spell.*;
import com.xxttcrystal.cube_tale_magic_lib.client.spell.SpellPreviewClient;
import com.xxttcrystal.cube_tale_magic_lib.effect.ColdEffects;
import com.xxttcrystal.cube_tale_magic_lib.mana.Mana;
import java.util.List;
import java.util.function.BiConsumer;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

/** Real client previews and server casts on disposable flat-world ledges. Heights are relative to the lawn. */
final class ChainHeightSmoke {
    private static final int FLOOR = -60;
    private enum Obstacle { NONE, LOW_WALL, LATE_CEILING }
    private record Scene(String id, boolean hostile, int casterY, int targetY, int distance,
                         int ledgeStart, int ledgeEnd, int endY, Obstacle obstacle) {}
    private static final List<Scene> SCENES = List.of(
            new Scene("ally-above", false, 0, 3, 14, 12, 15, 0, Obstacle.NONE),
            new Scene("enemy-above", true, 0, 3, 14, 12, 15, 0, Obstacle.NONE),
            new Scene("ally-below", false, 3, 0, 14, 0, 2, 3, Obstacle.NONE),
            new Scene("enemy-below", true, 3, 0, 20, 0, 6, 3, Obstacle.NONE),
            new Scene("high-floor", true, 0, 2, 10, 6, 11, 2, Obstacle.NONE),
            new Scene("cliff", false, 5, 0, 14, 0, 0, 0, Obstacle.NONE),
            new Scene("wall", false, 0, 0, 14, 0, 0, 0, Obstacle.LOW_WALL),
            new Scene("ceiling", true, 3, 0, 20, 0, 6, 3, Obstacle.LATE_CEILING));
    private int index;
    private LivingEntity target;
    private Vec3 preview;
    private long started, castAt;

    List<String> client(Minecraft mc, BiConsumer<Boolean,String> check) {
        if (target == null) return List.of();
        Scene s = SCENES.get(index);
        mc.options.hideGui = false;
        mc.options.setCameraType(CameraType.FIRST_PERSON);
        mc.player.input.shiftKeyDown = s.hostile;
        if (preview != null || mc.level.getGameTime() - started < 12) return List.of();
        var aim = SpellPreviewClient.current().orElse(null);
        check.accept(aim != null && aim.spell() == CHAIN.get() && aim.target() instanceof SpellTarget.EntityTarget lock
                && lock.uuid().equals(target.getUUID()) && aim.areas().size() == 2, s.id + " client lock");
        var mark = aim.areas().getLast();
        var shape = s.obstacle == Obstacle.LOW_WALL ? SpellIndicator.Shape.RING : SpellIndicator.Shape.CIRCLE;
        check.accept(mark.indicator().shape() == shape, s.id + " landing indicator " + mark);
        preview = mark.feet();
        return List.of("chain-height-" + s.id);
    }

    boolean tick(ServerPlayer p, ServerPlayer ally, BiConsumer<Boolean,String> check) {
        Scene s = SCENES.get(index);
        long now = p.level().getGameTime();
        if (target == null) {
            started = now;
            preview = null;
            castAt = -1;
            for (int z = 0; z <= 15; z++) for (int y = 0; y < 5; y++) {
                boolean ledge = z >= s.ledgeStart && z <= s.ledgeEnd && y < Math.max(s.targetY, s.casterY);
                boolean wall = s.obstacle == Obstacle.LOW_WALL && z == 8 && y == 0;
                p.serverLevel().setBlockAndUpdate(new BlockPos(0, FLOOR + y, z),
                        (ledge || wall ? Blocks.STONE : Blocks.AIR).defaultBlockState());
            }
            if (s.hostile) {
                IceActiveSmoke.move(ally, -10, 1, 180, 0);
                target = IceActiveSmoke.dummy(p, 0, s.distance);
                target.teleportTo(.5, FLOOR + s.targetY, .5 + s.distance);
            } else {
                ally.setAbsorptionAmount(0);
                ally.connection.teleport(.5, FLOOR + s.targetY, .5 + s.distance, 180, 0);
                target = ally;
            }
            float pitch = (float) -Math.toDegrees(Math.atan2(target.getEyeY() - FLOOR - s.casterY - 1.5, s.distance));
            p.connection.teleport(.5, FLOOR + s.casterY, .5, 0, pitch);
            p.setDeltaMovement(Vec3.ZERO);
            p.fallDistance = 0;
            SpellCaster.refresh(p, CharacterSkills.available(p));
            Mana.set(p, Mana.max(p));
            return false;
        }
        if (preview == null) {
            checkTimeout(now - started, s.id);
            return false;
        }
        if (castAt < 0) {
            if (now - started < 18) return false;
            p.setShiftKeyDown(s.hostile);
            var result = SpellCaster.cast(p, CHAIN, CastSource.PLAYER);
            p.setShiftKeyDown(false);
            if (s.obstacle == Obstacle.LOW_WALL) {
                check.accept(!result.succeeded() && Mana.get(p) == 200 && SpellCaster.charges(p, CHAIN).current() == 2,
                        "wall blocks without spending charges or mana");
            } else {
                check.accept(result.succeeded(), s.id + " cast " + result.failure());
                if (s.obstacle == Obstacle.LATE_CEILING)
                    p.serverLevel().setBlockAndUpdate(new BlockPos(0, FLOOR + 4, s.distance), Blocks.STONE.defaultBlockState());
            }
            castAt = now;
            return false;
        }
        if (now - castAt < 12) return false;
        if (s.obstacle != Obstacle.NONE) {
            check.accept(Math.abs(target.getZ() - .5 - s.distance) < .01 && !target.hasEffect(ColdEffects.CHILL),
                    s.id + " obstruction prevents movement and hit");
        } else {
            check.accept(target.position().distanceToSqr(preview) < .001 && Math.abs(target.getY() - FLOOR - s.endY) < .01,
                    s.id + " landed at preview " + preview + " actual " + target.position());
            double gap = target.getBoundingBox().minZ - p.getBoundingBox().maxZ;
            check.accept(Math.abs(gap - (s.hostile ? 5 : .75)) < .01, s.id + " gap " + gap);
            check.accept(s.hostile ? target.hasEffect(ColdEffects.CHILL) : ally.getAbsorptionAmount() >= 7,
                    s.id + " hit or rescue resolved");
        }
        if (s.hostile) target.discard();
        target = null;
        return ++index == SCENES.size();
    }

    private static void checkTimeout(long age, String scene) {
        if (age > 80) throw new AssertionError("missing preview " + scene);
    }
}
