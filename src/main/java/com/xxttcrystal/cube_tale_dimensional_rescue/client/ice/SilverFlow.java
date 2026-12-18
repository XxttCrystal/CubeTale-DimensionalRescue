package com.xxttcrystal.cube_tale_dimensional_rescue.client.ice;

import java.util.WeakHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/** Per-view, per-arm inertial response. No animation state on ItemStacks, no client-to-server packets. */
final class SilverFlow {
    private static final WeakHashMap<LivingEntity, SilverFlow[]> HELD = new WeakHashMap<>();
    private static final SilverFlow DISPLAY = new SilverFlow();
    final SilverCinders cinders = new SilverCinders();
    private final Vector3f base = new Vector3f(), tip = new Vector3f(), up = new Vector3f();
    private Vec3 prevBase, prevTip;
    private Vec3 baseSpeed = Vec3.ZERO, tipSpeed = Vec3.ZERO;
    private double lastTime;
    private float roll, cosine = 1, sine, rain, water;
    float reverse, pendant, swivel, heat;

    static SilverFlow sample(LivingEntity owner, ItemDisplayContext view, Matrix4f pose, double time) {
        var mc = Minecraft.getInstance();
        if (owner == null || mc.level == null || mc.level != owner.level()) return DISPLAY;
        int index = switch (view) {
            case FIRST_PERSON_RIGHT_HAND -> 0;
            case FIRST_PERSON_LEFT_HAND -> 1;
            case THIRD_PERSON_RIGHT_HAND -> 2;
            case THIRD_PERSON_LEFT_HAND -> 3;
            default -> -1;
        };
        // A player portrait in a menu can render the same hand with a pixel-space transform.
        float scale = Mth.sqrt(pose.m10()*pose.m10() + pose.m11()*pose.m11() + pose.m12()*pose.m12());
        if (index < 0 || scale < .00015f || scale > .01f) return DISPLAY;
        SilverFlow[] states = HELD.computeIfAbsent(owner, ignored -> new SilverFlow[4]);
        if (states[index] == null) states[index] = new SilverFlow();
        var motion = states[index];
        if (!mc.isPaused()) motion.advance(owner, pose, scale, time);
        return motion;
    }

    private static Vec3 bounded(Vec3 value, double limit) {
        return value.lengthSqr() <= limit * limit ? value : value.scale(limit / value.length());
    }

    private static void local(Matrix4f m, float scale, Vec3 vector, Vector3f result) {
        result.set((float)(m.m00()*vector.x + m.m01()*vector.y + m.m02()*vector.z),
                (float)(m.m10()*vector.x + m.m11()*vector.y + m.m12()*vector.z),
                (float)(m.m20()*vector.x + m.m21()*vector.y + m.m22()*vector.z)).div(scale);
    }

    private void advance(LivingEntity owner, Matrix4f m, float scale, double time) {
        // Both vanilla hand renderers pass world-axis poses relative to the camera.
        // Add its translation back so rotating a spectator camera cannot pull another player's flames.
        Vec3 start = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition().add(m.m30(), m.m31(), m.m32());
        Vec3 end = start.add(-608 * m.m10(), -608 * m.m11(), -608 * m.m12());
        float dt = (float)(time - lastTime);
        if (prevBase != null && dt == 0) return;
        boolean reset = prevBase == null || dt < 0 || dt > 4 || prevBase.distanceToSqr(start) > 4;
        float response = reset ? 1 : 1 - (float)Math.exp(-dt * .77);
        if (reset) {
            baseSpeed = tipSpeed = Vec3.ZERO;
        } else {
            baseSpeed = baseSpeed.lerp(bounded(start.subtract(prevBase).scale(1 / dt), .55), response);
            tipSpeed = tipSpeed.lerp(bounded(end.subtract(prevTip).scale(1 / dt), 1.1), response);
        }
        prevBase = start;
        prevTip = end;
        lastTime = time;
        local(m,scale, IceMesh.UP, up);
        var at = BlockPos.containing(start.lerp(end,.55));
        var level = owner.level();
        boolean loaded = level.isLoaded(at);
        boolean immersed = owner.isUnderWater() || loaded && level.getFluidState(at).is(FluidTags.WATER);
        boolean exposed = loaded && level.isRainingAt(at);
        water = Mth.lerp(response, water, immersed ? 1 : 0);
        rain = Mth.lerp(response, rain, exposed ? 1 : 0);
        double phase = time % 24000 * .137 + start.x * .52 + start.z * .29;
        double wind = (1 + rain * 2) * (1 - .85 * water);
        Vec3 gust = new Vec3(wind * (5 * Math.sin(phase) + 2 * Math.sin(1.91 * phase)), 31 - 11 * rain,
                wind * (6 * Math.cos(phase * .65) + 3 * Math.sin(phase * 1.52)));
        local(m,scale, gust.add(baseSpeed.scale(-176)), base);
        local(m,scale, gust.add(tipSpeed.scale(-182)), tip);
        heat = (float)Math.min(1, tipSpeed.length() * 1.7);
        cinders.step(time, reset, start, end, baseSpeed, tipSpeed, gust, heat, rain, water);
        // Downward and raised poses use separate supplied tracks. A shallow transition avoids collapsing the folds.
        float target = (float)IceMesh.ease((up.y + .09f) / .24f);
        reverse = Mth.lerp(response, reverse, target);
        if (up.x*up.x + up.z*up.z > .018) {
            float turn = (float)Math.atan2(up.z, -up.x);
            float difference = (float)Math.atan2(Math.sin(turn - roll), Math.cos(turn - roll));
            roll += difference * (reset ? 1 : 1 - (float)Math.exp(-dt * .45));
        }
        cosine = Mth.cos(roll);
        sine = Mth.sin(roll);
        float lag = reset ? 1 : 1 - (float)Math.exp(-dt * .32);
        pendant = Mth.lerp(lag, pendant, Mth.clamp(-up.x * .26f + base.x * .004f, -.6f, .6f));
        swivel = Mth.lerp(lag, swivel, Mth.clamp(up.z * .36f - base.z * .0035f, -.5f, .5f));
    }

    float bend(float[] points, int i, int layer) {
        float x = points[i], y = points[i+1], z = points[i+2];
        float r = Mth.sqrt(x*x + z*z);
        // Roots and the metal stay pinned. The loose tip of each plume trails farther than its base.
        float lift = Math.clamp((r - 7) * .0083f, 0, 1.38f);
        float along = Math.clamp(-y / 608f, 0, 1);
        boolean mist = layer == SilverMesh.MIST;
        // Leave the first few pixels of the blade attached even during a sharp change in direction.
        float root = (float) IceMesh.ease((-y + 3) / 65f);
        float drag = root * lift * (.32f + lift*.68f) * (mist ? .48f : 1);
        float reach = 1 - (.25f*rain + .66f*water) * Math.min(1, lift);
        points[i]   = (x*cosine + z*sine) * reach + Mth.lerp(along, base.x, tip.x) * drag;
        points[i+1] = y + Mth.lerp(along, base.y, tip.y) * drag;
        points[i+2] = (z*cosine - x*sine) * reach + Mth.lerp(along, base.z, tip.z) * drag;
        return (1 - rain*.22f) * (1 - water*(layer == SilverMesh.PLUMES ? .93f : .54f));
    }
}
