package com.xxttcrystal.cube_tale_dimensional_rescue.client.ice;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.xxttcrystal.cube_tale_dimensional_rescue.DimensionalRescue;
import com.xxttcrystal.cube_tale_dimensional_rescue.ice.FrostGuard;
import com.xxttcrystal.cube_tale_magic_lib.client.effect.EntityAfterimageModel;
import static com.xxttcrystal.cube_tale_dimensional_rescue.client.ice.IceMesh.*;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/** Local +Z is forward. The hands and the blade use the same moving shaft coordinate frame. */
final class GuardRenderer extends EntityRenderer<FrostGuard> implements EntityAfterimageModel.QuadBody {
    private static final ResourceLocation PLATE = DimensionalRescue.id("textures/ice/guard.png");
    GuardRenderer(EntityRendererProvider.Context context) {
        super(context);
        shadowRadius = .38f;
    }

    @Override public ResourceLocation getTextureLocation(FrostGuard guard) {
        return PLATE;
    }

    @Override public void render(FrostGuard guard, float yaw, float partial, PoseStack poses,
                                 MultiBufferSource buffer, int light) {
        poses.pushPose();
        double frame = Math.max(0, guard.age() + partial);
        FrostGuard.Motion action = guard.motion();
        boolean rush = action == FrostGuard.Motion.CHARGE;
        double crouch = switch (action) {
            case CHARGE -> .19 * ease(frame / 4);
            case SLAM -> .26 * (1 - ease((frame - 11) / 7));
            case CHOP, LIFT -> .12 * Math.sin(Math.PI * Math.min(1, frame / 14));
            case THRUST -> .13 * wave(frame, 2, 6, 13);
            default -> 0;
        };
        double stride = rush ? Math.sin(frame * 1.03) * .36
                : .32 * guard.walkAnimation.speed(partial) * Math.sin(guard.walkAnimation.position(partial) * .78);
        float facing = action == FrostGuard.Motion.IDLE || action == FrostGuard.Motion.THRUST
                ? Mth.rotLerp(partial, guard.yBodyRotO, guard.yBodyRot) : yaw;
        poses.mulPose(Axis.YP.rotationDegrees(-facing));
        if (guard.hurtTime > 0 && guard.isAlive()) {
            double remaining = Math.max(0, guard.hurtTime - partial);
            double impact = Math.sin(remaining * 2.7) * Math.min(1, remaining / 8);
            poses.translate(0, .07, 0);
            poses.mulPose(Axis.ZP.rotationDegrees((float)(impact * 3.8)));
            poses.mulPose(Axis.XP.rotationDegrees((float)(-Math.abs(impact) * 3)));
            poses.translate(0, -.07, 0);
        }
        if (action == FrostGuard.Motion.RETIRE && guard.isAlive()) {
            double exit = ease(frame / 5);
            poses.translate(0, -.7 * exit, 0);
            poses.scale(1, (float) (1 - exit * .48), 1);
        }
        var m = new IceMesh(buffer.getBuffer(ARMOR), poses.last().pose());
        Vec3 hip = new Vec3(0, .83 - crouch, 0);
        Vec3 torso = hip.add(0, .49 + .016 * Math.sin((guard.tickCount + partial) * .14), crouch * 1.25);
        m.rod(hip, torso.add(0,.21,0), .405, INK);
        for (int side = -1; side <= 1; side += 2) {
            double x = side * .176;
            var knee = knee(hip, side, stride, crouch);
            m.rod(hip.add(x,0,0), knee, .23, INK);
            m.rod(knee, foot(side,stride), .214, STEEL);
            m.rod(hip.add(x, .034, .184), hip.add(x * 1.34, -.22, .225), .194, BLUE);
            m.rod(hip.add(x, .08, -.128), hip.add(x * 1.45, -.41, -.27 - .045 * Math.sin(frame * .26)), .237, DARK);
        }
        var held = armPose(m, action, frame, torso);

        var plate = new IceAtlas(poses, buffer.getBuffer(RenderType.entityCutoutNoCull(PLATE)),64,
                LightTexture.pack(Math.max(10,LightTexture.block(light)), LightTexture.sky(light)),
                LivingEntityRenderer.getOverlayCoords(guard,0));
        held.draw(poses, plate, guard.waterBlade());
        // -Z in the atlas is +Z in the local movement frame. Keep texture scale uniform across joints.
        joint(poses,hip);
        plate.block(-4.5f,0,-3.5f,9,3,7,0,24,9,24,16,24,25,24);
        poses.popPose();
        joint(poses,torso);
        plate.block(-5,-5,-3.5f,10,8,7,0,8,10,8,17,8,27,8);
        plate.block(-4,3,-4,8,8,8,0,0,8,0,16,0,24,0);
        plate.block(-1,11,-2,2,4,6,32,0,34,0,40,0);
        plate.block(-1,12,-4,2,2,2,42,0,44,0,46,0);
        for (int side = -1; side <= 1; side += 2) {
            poses.pushPose();
            poses.translate(side * 4,8,0);
            poses.mulPose(Axis.ZP.rotationDegrees(-side * 16f));
            plate.block(-.5f,0,-1,1,4,3,48,0,49,0,52,0);
            poses.popPose();
            plate.block(side * 6.15f - 2.5f,-.5f,-4,5,5,8,0,16,5,16,13,16,18,16);
        }
        poses.popPose();
        for (int side = -1; side <= 1; side += 2) {
            joint(poses,knee(hip,side,stride,crouch));
            plate.block(-2,-1.5f,-3,4,3,3,0,28,4,28,7,28);
            poses.popPose();
            joint(poses,foot(side,stride));
            plate.block(-2,-2,-4,4,4,6,0,32,4,32,10,32);
            poses.popPose();
        }
        poses.popPose();
        super.render(guard, yaw, partial, poses, buffer, light);
    }

    private static void joint(PoseStack poses, Vec3 at) {
        poses.pushPose();
        poses.translate(at.x,at.y,at.z);
        poses.mulPose(Axis.YP.rotationDegrees(180));
        poses.scale(1/16f,1/16f,1/16f);
    }

    private static Vec3 knee(Vec3 hip, int side, double stride, double crouch) {
        return hip.add(side * .176, -.315 + Math.abs(stride) * .4, .105 + side * stride * .55 + crouch);
    }

    private static Vec3 foot(int side, double stride) {
        return new Vec3(side * .176, .125 + .36 * Math.max(0, side * stride), side * (stride + .116));
    }

    private static double wave(double t, double start, double peak, double end) {
        return ease((t - start) / (peak - start)) * (1 - ease((t - peak) / (end - peak)));
    }

    private static Grip armPose(IceMesh m, FrostGuard.Motion action, double t, Vec3 torso) {
        double pitch = .83, yaw = -.68, reach = 0, rise = 0, turn = 0;
        switch (action) {
            case CHOP -> {
                pitch += 1.1 * wave(t,0,4,8) - 1.29 * wave(t,4,8,14);
                rise = .58 * wave(t,0,4,8);
                reach = .29 * wave(t,4,8,14);
                yaw *= ease((t - 8) / 6);
            }
            case LIFT -> {
                pitch += -1.37 * wave(t,0,4,8) + .51 * wave(t,4,8,16);
                yaw += 1.33 * wave(t,3,9,16);
                rise = -.27 * wave(t,0,4,8) + .26 * wave(t,4,8,16);
            }
            case SWEEP -> {
                yaw = -1.9 + 3.8 * ease((t - 1) / 5) - 3.8 * ease((t - 6) / 5) + 1.22 * ease((t - 11) / 6);
                turn = .48 * yaw;
                pitch = .08 + .75 * ease((t - 11) / 6);
            }
            case SLAM -> {
                pitch += .57 - 2.3 * ease((t - 4) / 7) + 1.73 * ease((t - 11) / 8);
                rise = .41 - .55 * ease((t - 4) / 7) + .14 * ease((t - 11) / 8);
            }
            case THRUST -> {
                double q = wave(t, 1, 6, 13);
                reach = q * .56;
                yaw *= 1 - q;
                pitch *= 1 - q;
            }
            case CHARGE, RETIRE -> {
                double q = action == FrostGuard.Motion.RETIRE ? 1 : ease(t / 7);
                pitch = pitch * (1 - q) - .04 * q;
                yaw = yaw * (1 - q);
                reach = .37 * q;
            }
            default -> {}
        }
        Vec3 dir = radial(yaw).scale(Math.cos(pitch)).add(0, Math.sin(pitch), 0);
        Vec3 grip = torso.add(.12 + turn * .35, -.105 + rise, .49 + reach * .5);
        for (int side : new int[]{-1,1}) {
            Vec3 palm = grip.add(dir.scale(.29 * side));
            Vec3 shoulder = torso.add(-.385 * side, .05, 0);
            Vec3 elbow = shoulder.lerp(palm, .49).add(-.17 * side, -.23, -.075);
            m.rod(shoulder, elbow, .181, INK);
            m.rod(elbow, palm, .198, STEEL);
            m.rod(elbow.lerp(palm, .6), palm, .221, PALE);
            m.box(palm, .192, .2, .21, DARK);
        }
        return new Grip(grip, (float) yaw, (float) pitch);
    }

    private record Grip(Vec3 origin, float yaw, float pitch) {
        void draw(PoseStack poses, IceAtlas plate, boolean water) {
            poses.pushPose();
            poses.translate(origin.x,origin.y,origin.z);
            poses.mulPose(Axis.YP.rotation(yaw));
            poses.mulPose(Axis.XP.rotation(Mth.HALF_PI - pitch));
            poses.mulPose(Axis.YP.rotation(.95f));
            poses.scale(1/16f,1/16f,1/16f);
            plate.block(-.5f,-17,-.5f,1,39,1,61,0,62,0,63,0);
            plate.block(-1,-19,-1,2,3,2,51,8,51,8,53,8);
            for (int y : new int[]{-8,7}) plate.block(-1,y,-1,2,1,2,47,8,47,8,49,8);
            plate.block(-1.5f,18,-1.5f,3,4,3,38,8,41,8,44,8);
            // A transparent, two-sided vane and a solid spine keep a silhouette even edge-on.
            plate.face(-5.5f,19,0,11,13,water ? 49 : 38,14,-1,0xffffffff);
            int u = water ? 40 : 38;
            plate.block(-.5f,22,-.5f,1,9,1,u,28,u+1,28,u,28);
            poses.popPose();
        }
    }
}
