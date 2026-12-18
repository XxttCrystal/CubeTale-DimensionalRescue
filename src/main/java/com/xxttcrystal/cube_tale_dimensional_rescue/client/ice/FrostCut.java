package com.xxttcrystal.cube_tale_dimensional_rescue.client.ice;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import static com.xxttcrystal.cube_tale_dimensional_rescue.client.ice.IceMesh.*;

/** The blade can linger after the player has recovered. All times are in client ticks. */
final class FrostCut {
    static final double INNER = .316;
    static final int POSE_TICKS = 9;
    private static final double ORIGINAL_DRAW = 3.60; // reach finishes after the angular sweep
    private static final double DRAW_TICKS = ORIGINAL_DRAW;
    private static final double HOLD_TICKS = 7.4;
    private static final double TRAVEL_TICKS = 9;
    private static final double FADE_TICKS = 4;
    private static final double GLINT_LAG = 5;
    static final double BLADE_END = DRAW_TICKS + HOLD_TICKS + TRAVEL_TICKS + FADE_TICKS;
    static final int SCENE_TICKS = Math.max(POSE_TICKS, (int)Math.ceil(BLADE_END + GLINT_LAG));

    private FrostCut() {}

    // Only the visual sweep uses this time scale. The hands still follow sweep(t) and grip(t).
    private static double drawTime(double t) { return t * (ORIGINAL_DRAW / DRAW_TICKS); }
    static double bladeSweep(double t) { return sweep(drawTime(t)); }
    static double arrival(double t) { return ease((drawTime(t)+.15)/1.35); }

    // u is the same angular coordinate that grows from 0 to 1 as the sword sweeps.
    // The handedness and yaw transform happens outside this function.
    static double fadeAge(double t, double u) {
        return t - (DRAW_TICKS + HOLD_TICKS + u*TRAVEL_TICKS);
    }

    static double remaining(double t, double u) {
        return 1 - ease(fadeAge(t,u)/FADE_TICKS);
    }

    // Sample the still-visible part of the fading band, in the same order as the mesh.
    static double sparkPosition(double t, double sample) {
        double elapsed = fadeAge(t,0);
        double first = Math.clamp((elapsed-FADE_TICKS*.85)/TRAVEL_TICKS,0,1);
        double last = Math.min(1,elapsed/TRAVEL_TICKS);
        return first + (last-first)*sample;
    }

    static double glint(double t, double u) {
        return arrival(t) * remaining(t-GLINT_LAG,u);
    }

    static double sweep(double t) { return ease((t-.45)/2.67); }
    static double reach(double t) { return .28 + .72*(1-Math.pow(1-Math.clamp((drawTime(t)-.12)/3.48,0,1),3)); }
    static double grip(double t) { return t < 0 ? 0 : ease((t+.52)/1.54) * (1-ease((t-4.55)/4.42)); }
    static double y(double f) { return 1.31 - .51*f + Math.sin(f*Math.PI)*.095; }

    static void pose(HumanoidModel<?> model, LivingEntity actor, double t) {
        boolean left = actor.getMainArm() == HumanoidArm.LEFT;
        float sign = left ? -1 : 1;
        float weight = (float)grip(t), cut = (float)sweep(t);
        float thrust = (float)Math.sin(cut*Math.PI);
        var main = left ? model.leftArm : model.rightArm;
        var free = left ? model.rightArm : model.leftArm;
        float turn = sign*(.54f - 1.18f*cut)*weight;
        model.body.yRot += turn;
        model.body.xRot += (.09f + .13f*thrust)*weight;
        // Rotate the shoulder sockets with the torso, keeping the head on the original target.
        model.rightArm.x = -5*Mth.cos(turn);
        model.leftArm.x = -model.rightArm.x;
        model.rightArm.z += 5*Mth.sin(turn);
        model.leftArm.z -= 5*Mth.sin(turn);
        main.xRot = Mth.lerp(weight, main.xRot, -1.71f + .47f*cut - .12f*thrust);
        main.yRot = Mth.lerp(weight, main.yRot, sign*(1.24f-2.56f*cut));
        main.zRot = Mth.lerp(weight, main.zRot, sign*(.24f-.31f*cut));
        free.xRot = Mth.lerp(weight, free.xRot, -.49f + 1.19f*cut);
        free.yRot += turn*.66f;
        free.zRot -= sign*(.41f+.32f*thrust)*weight;
        model.rightLeg.xRot += .13f*sign*weight;
        model.leftLeg.xRot -= .13f*sign*weight;
    }

    static void firstPerson(PoseStack pose, double t) {
        float weight = (float)grip(t), progress = (float)sweep(t);
        // Keep the grip at the bottom edge throughout the sweep, as in the vanilla held-item view.
        pose.translate(-.233f + (.035f-.17f*progress)*weight,
                -.04f + (.065f-.115f*progress)*weight, -.114f-.015f*weight);
        var idle = Axis.XP.rotationDegrees(-22).mul(Axis.ZP.rotationDegrees(157)).mul(Axis.YP.rotationDegrees(171));
        if (weight > 0) {
            float yaw = (progress-.5f)*2.44f;
            var axis = new Vector3f(-Mth.sin(yaw), .57f-.18f*progress, -Mth.cos(yaw)).normalize();
            var aim = new Quaternionf().rotationTo(idle.transform(new Vector3f(0,-1,0)), axis).mul(idle);
            idle.slerp(aim,weight);
        }
        pose.mulPose(idle);
    }

    /** The solid rim remains legible against white snow even if shader effects are unavailable. */
    static void edge(IceMesh mesh, Vec3 p, Vec3 forward, double radius, double t, boolean left) {
        if (FrostPrism.ready()) return; // A solid underlay would fill the torn edge of the shader.
        double phase = Math.atan2(forward.x, forward.z);
        double opacity = arrival(t), progress = bladeSweep(t);
        if (opacity < .01 || progress <= 0 || t >= BLADE_END) return;
        double r = radius*reach(t);
        int pieces = (int)Math.ceil(64*progress);
        Vec3 previous = null, inner = null, outer = null;
        int last = 0;
        for (int i=0; i<=pieces; i++) {
            double u = progress*i / pieces;
            Vec3 dir = radial(phase+(left ? -1 : 1)*Math.PI*(u-.5));
            double falloff = Math.pow(Math.sin(Math.PI*u), .69);
            double h = y(u);
            Vec3 tip = p.add(dir.scale(r)).add(0,h,0);
            double energy = remaining(t,u);
            double thickness = (.021 + falloff*.104)*energy;
            Vec3 low = tip.subtract(dir.scale(thickness)).add(0,-thickness*.43,0);
            Vec3 high = tip.add(0,thickness*.41,0);
            int color = fade(WHITE,opacity*energy*(.24+.76*ease(falloff*3)));
            if (previous != null) {
                mesh.ribbon(inner,previous,tip,low,last,color);
                mesh.ribbon(outer,previous,tip,high,last,color);
            }
            last=color;
            previous=tip;
            inner=low;
            outer=high;
        }
    }
}
