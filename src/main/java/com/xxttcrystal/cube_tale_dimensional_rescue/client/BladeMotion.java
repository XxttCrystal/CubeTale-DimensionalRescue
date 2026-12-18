package com.xxttcrystal.cube_tale_dimensional_rescue.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.xxttcrystal.cube_tale_dimensional_rescue.DimensionalRescue;
import com.xxttcrystal.cube_tale_dimensional_rescue.item.RescueItems;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix3f;
import org.joml.Quaternionf;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.ByteBuffer;

/** Stariver's baked poses, in model pixels. The two dance tracks share the same unwrapped clock. */
final class BladeMotion {
    private static final String[] NAMES = {"chant", "dance", "one", "two", "three", "four"};
    private static final BladeMotion[] CACHE = new BladeMotion[NAMES.length];
    private static final int STRIDE = 8 * 12; // six body parts, two swords
    static final int WARMUP = 13;
    static final double LENGTH = 20.9;
    static final double THRESHOLD = 28;

    record Stroke(double tick, int hand, boolean heavy, boolean last, boolean pierce) {}
    record Blade(Vec3 wrist, Vec3 direction) {
        Vec3 tip() { return wrist.add(direction.scale(LENGTH)); }
    }
    record Peak(double tick, double speed, Vec3 tangent) {}

    private final int stage, rate, frames, tracks;
    private final short[] data;
    final Stroke[] strokes;

    private BladeMotion(int stage) throws IOException {
        this.stage = stage;
        var resource = DimensionalRescue.id("motion/" + NAMES[stage+1] + ".bin");
        try (var stream = Minecraft.getInstance().getResourceManager().open(resource)) {
            var bytes = ByteBuffer.wrap(stream.readAllBytes());
            if (bytes.remaining() < 12 || bytes.getInt() != 0x53564432) throw new IOException("Unknown pose format " + resource);
            rate = bytes.getShort();
            frames = bytes.getShort();
            tracks = bytes.getShort();
            int count = bytes.getShort();
            int duration = switch (stage) { case -1 -> WARMUP; case 0 -> 200; case 4 -> 49; default -> 34; };
            if (rate != 8 || frames != duration * rate + 1 || tracks != (stage <= 0 ? 2 : 1)
                    || count < 0 || bytes.remaining() != count * 6 + frames * tracks * STRIDE * 2)
                throw new IOException("Invalid pose size " + resource);
            strokes = new Stroke[count];
            for (int i=0; i<count; i++) {
                float t = bytes.getFloat();
                int hand = bytes.get(), flags = bytes.get();
                if (!(t >= 0 && t < duration) || hand < 0 || hand > 1) throw new IOException("Invalid stroke " + resource);
                strokes[i] = new Stroke(t, hand, (flags & 1) != 0, (flags & 2) != 0, (flags & 4) != 0);
            }
            data = new short[bytes.remaining()/2];
            bytes.asShortBuffer().get(data);
        }
    }

    static BladeMotion get(int stage) {
        if (CACHE[stage+1] == null) {
            try { CACHE[stage+1] = new BladeMotion(stage); }
            catch (IOException failure) { throw new UncheckedIOException(failure); }
        }
        return CACHE[stage+1];
    }

    Frame at(double tick, double move, boolean left) {
        // The first upswing starts in the chant. Keep its full velocity window.
        if (stage == 0 && tick < 0) return get(-1).at(WARMUP + tick, move, left);
        double frame = Mth.clamp(tick * rate, 0, frames - 1);
        return new Frame((int) frame, frame - (int) frame, tracks == 1 ? 0 : move, left);
    }

    final class Frame {
        private final int a, b;
        private final double fraction, move;
        private final boolean left;

        Frame(int first, double fraction, double move, boolean left) {
            a = first * STRIDE * tracks;
            b = Math.min(first + 1, frames - 1) * STRIDE * tracks;
            this.fraction = fraction;
            this.move = move;
            this.left = left;
        }

        private double component(int i) {
            double v = Mth.lerp(fraction, data[a+i], data[b+i]);
            if (move == 0) return v;
            return Mth.lerp(move, v, Mth.lerp(fraction, data[a+i+STRIDE], data[b+i+STRIDE]));
        }

        Vec3 vector(int part, int axis) {
            int i = part * 12 + axis * 3;
            double scale = axis == 0 ? 256 : 16384;
            return new Vec3((left ? -1 : 1) * component(i)/scale, component(i+1)/scale, component(i+2)/scale);
        }

        Blade blade(int hand) {
            return new Blade(vector(6+hand,0), vector(6+hand,1).normalize());
        }

        Vec3 relativeTip(int hand) {
            Vec3 waist = vector(0,0).subtract(vector(0,2).normalize().scale(6));
            return blade(hand).tip().subtract(waist);
        }

        void pose(HumanoidModel<?> model) {
            bone(model.body,0,0,6);
            bone(model.head,1,0,-4);
            arm(left ? model.leftArm : model.rightArm,0);
            arm(left ? model.rightArm : model.leftArm,1);
            bone(left ? model.leftLeg : model.rightLeg,3,0,6);
            bone(left ? model.rightLeg : model.leftLeg,5,0,6);
            model.hat.copyFrom(model.head);
        }

        void arm(ModelPart part, int hand) {
            bone(part,hand == 0 ? 2 : 4,(hand == 0) != left ? -1 : 1,4);
        }

        private void bone(ModelPart part, int index, int centreX, int centreY) {
            Vec3 rawY = model(vector(index,2)).scale(-1);
            Vec3 x, z;
            if (stage <= 0 && index <= 1) {
                // Preserve the authored forward axis through partial ticks and
                // gait blending. Crossing two interpolated axes introduces yaw.
                z = model(vector(index,3)).scale(-1).normalize();
                x = rawY.cross(z).normalize();
            } else {
                x = model(vector(index,1)).normalize().scale(left ? -1 : 1);
                z = x.cross(rawY).normalize();
            }
            Vec3 y = z.cross(x);
            Vec3 pivot = model(vector(index,0)).add(0,24,0).subtract(x.scale(centreX)).subtract(y.scale(centreY));
            // Preserve the interpolated foot contact through stance changes.
            if (index == 3 || index == 5) pivot = pivot.add(rawY.subtract(y).scale(6));
            part.setPos((float)pivot.x, (float)pivot.y, (float)pivot.z);
            part.setRotation((float)Math.atan2(y.z,z.z), (float)Math.asin(Mth.clamp(-x.z,-1,1)), (float)Math.atan2(x.y,x.x));
        }

        void sword(Player player, PoseStack pose, MultiBufferSource buffers, int light, int hand) {
            Blade sword = blade(hand);
            Vec3 p = model(sword.wrist()).add(0,24,0).scale(1./16);
            Vec3 blade = model(sword.direction()), wide = model(vector(6+hand,2));
            wide = wide.subtract(blade.scale(blade.dot(wide))).normalize();
            Vec3 x = blade.add(wide).normalize(), y = blade.subtract(wide).normalize(), z = x.cross(y);
            var base = new Matrix3f(x.toVector3f(),y.toVector3f(),z.toVector3f());
            pose.pushPose();
            pose.translate(p.x,p.y,p.z);
            pose.mulPose(new Quaternionf().setFromNormalized(base));
            pose.scale(1.28f,1.28f,1.28f);
            pose.translate(9.5/32,9.5/32,0);
            Minecraft.getInstance().getItemRenderer().renderStatic(player,RescueItems.GALE_SWORD.toStack(),
                    ItemDisplayContext.NONE,false,pose,buffers,player.level(),light,OverlayTexture.NO_OVERLAY,player.getId());
            pose.popPose();
        }
    }

    // Use the same nine centred samples as the approved animation. Freeze
    // locomotion weight for this measurement so a sprint/blink cannot fire a wave.
    Peak peak(Stroke stroke, double move, boolean left) {
        double best = -1, peak = stroke.tick();
        Vec3 tangent = Vec3.ZERO;
        for (int i=-4; i<=4; i++) {
            double t = stroke.tick() + i * .25;
            Vec3 before = at(t-.375,move,left).relativeTip(stroke.hand());
            Vec3 after = at(t+.375,move,left).relativeTip(stroke.hand());
            Vec3 delta = after.subtract(before);
            double speed = delta.length() / .75;
            if (speed > best) {
                best = speed;
                peak = t;
                tangent = delta.normalize();
            }
        }
        return new Peak(peak,best,tangent);
    }

    private static Vec3 model(Vec3 p) { return p.multiply(1,-1,-1); }
}
