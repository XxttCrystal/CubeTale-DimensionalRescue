package com.xxttcrystal.cube_tale_dimensional_rescue.client;

import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

import java.util.Arrays;

/** One short, tick-based transform history per caster. Camera and render FPS are irrelevant. */
final class BladePath {
    record Sample(Vec3 feet, float yaw, double movement) {
        Vec3 rotate(Vec3 local) { return local.yRot(-yaw * Mth.DEG_TO_RAD); }
        Vec3 point(Vec3 local, double scale) { return feet.add(rotate(local).scale(scale)); }
        Sample lerp(Sample end, double fraction) {
            return new Sample(feet.lerp(end.feet,fraction), Mth.rotLerp((float)fraction,yaw,end.yaw),
                    Mth.lerp(fraction,movement,end.movement));
        }
    }

    // The longest detached arc lasts 7.75 ticks.
    private final Sample[] history = new Sample[12];
    private long last = Long.MIN_VALUE;
    private final boolean dance;

    BladePath(boolean dance) { this.dance = dance; }

    void reset() {
        Arrays.fill(history,null);
        last = Long.MIN_VALUE;
    }

    void capture(Player player) {
        long now = player.level().getGameTime();
        if (now == last) return;
        Vec3 feet = player.position();
        Sample old = history[0];
        if (old != null && (last + 1 != now || old.feet.distanceToSqr(feet) > 4)) {
            reset();
            old = null;
        }
        if (old == null) {
            Vec3 from = player.getPosition(0);
            if (from.distanceToSqr(feet) > 4) from = feet;
            old = new Sample(from,dance ? player.yHeadRotO : player.yBodyRotO,0);
            history[0] = old;
        }
        double distance = feet.subtract(old.feet).horizontalDistance();
        // Walk, sprint and releasing movement keys all keep the same sword clock.
        double goal = dance ? Mth.clamp((distance - .012) / .128,0,1) : 0;
        double weight = old.movement + Mth.clamp(goal - old.movement,-.18,.2);
        System.arraycopy(history,0,history,1,history.length-1);
        // Match BladeFacingMixin even while strafing or steering mid-swing.
        history[0] = new Sample(feet,dance ? player.yHeadRot : player.yBodyRot,weight);
        last = now;
    }

    Sample sample(Player player, float partial, double ago) {
        capture(player);
        double index = Mth.clamp(1 - partial + ago,0,history.length-1);
        int i = (int)index;
        while (i > 0 && history[i] == null) i--;
        Sample recent = history[i];
        if (i+1 >= history.length || history[i+1] == null) return recent;
        return history[i+1].lerp(recent,1 - (index-i));
    }
}
