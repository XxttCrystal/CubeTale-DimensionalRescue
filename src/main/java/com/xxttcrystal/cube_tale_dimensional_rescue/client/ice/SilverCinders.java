package com.xxttcrystal.cube_tale_dimensional_rescue.client.ice;

import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.ParticleStatus;
import net.minecraft.world.phys.Vec3;

/** Short-lived loose sparks. Their origin and momentum stay in world space after leaving the plume. */
final class SilverCinders {
    private record Spark(double born, Vec3 at, Vec3 velocity, float size, int rgb) {}
    private final Spark[] sparks = new Spark[32];
    private int cursor;
    private long released = Long.MIN_VALUE;

    // Keep a short history in world space for observers. A stationary blade, a moving camera
    // and purely linear travel cannot produce a fan; only a change of blade direction can.
    private record Edge(double time, Vec3 root, Vec3 tip, float strength) {}
    private final Edge[] trail = new Edge[6];
    private int head;

    private void recordEdge(double time, boolean reset, Vec3 root, Vec3 tip, float strength) {
        Edge last = trail[head];
        if (reset || last != null && (time-last.time > 2 || last.root.distanceToSqr(root) > 2.25)) {
            java.util.Arrays.fill(trail, null);
            last = null;
        }
        if (last == null || time-last.time >= .48) head = (head+1)%trail.length;
        trail[head] = new Edge(time,root,tip,strength);
    }

    private void drawTrail(Camera camera, double time, VertexConsumer out) {
        Edge a = trail[head];
        if (a == null) return;
        var eye = camera.getPosition();
        for (int i=1; i<trail.length; i++) {
            Edge b = trail[(head + trail.length-i)%trail.length];
            if (b == null || time-b.time > 3.2) break;
            var delta = a.tip.subtract(a.root).subtract(b.tip.subtract(b.root));
            double turn = IceMesh.ease((delta.length()-.09)/.8);
            double power = a.strength * turn * IceMesh.ease((3.2-(time-a.time))/3.2);
            if (power > .012) {
                band(out, eye, a, b, .17,.94,0xff8752ff,power*.27);
                band(out, eye, a, b, .69,.99,0xff6ee1ff,power*.35);
                band(out, eye, a, b, .956,.986,0xffc3ffff,power*.66);
            }
            a = b;
        }
    }

    private static void band(VertexConsumer out, Vec3 eye, Edge a, Edge b, double inner, double outer,
                             int color, double power) {
        var ai = a.root.lerp(a.tip,inner).subtract(eye);
        var ao = a.root.lerp(a.tip,outer).subtract(eye);
        var bi = b.root.lerp(b.tip,inner).subtract(eye);
        var bo = b.root.lerp(b.tip,outer).subtract(eye);
        int rim = IceMesh.fade(color,power), tail = IceMesh.fade(color,power*.68);
        int dim = IceMesh.fade(color,0);
        vertex(out,ai,dim);
        vertex(out,ao,rim);
        vertex(out,bo,tail);
        vertex(out,ai,dim);
        vertex(out,bo,tail);
        vertex(out,bi,dim);
    }

    void step(double time, boolean reset, Vec3 base, Vec3 tip, Vec3 baseVelocity, Vec3 tipVelocity,
              Vec3 wind, float energy, float rain, float water) {
        recordEdge(time, reset, base, tip, energy*(1-.82f*water)*(1-.29f*rain));
        if (reset) java.util.Arrays.fill(sparks, null);
        long tick = (long)time;
        if (tick == released) return;
        released = tick;
        var quality = Minecraft.getInstance().options.particles().get();
        if (quality == ParticleStatus.MINIMAL || energy < .11 && (tick&1) == 0) return;
        int count = quality == ParticleStatus.ALL ? 1 + (int)(energy*3) : 1;
        for (int i = 0; i < count; i++) {
            int seed = (int)net.minecraft.util.Mth.getSeed((int)tick, i, 53);
            double f = .2 + (seed & 255) * .003;
            double drift = ((seed>>>8 & 31) - 15.5) * .0013;
            double lift = .025 + (seed>>>13 & 31) * .0018;
            Vec3 at = base.lerp(tip,f).add(drift, .024, -drift);
            Vec3 velocity = baseVelocity.lerp(tipVelocity,f).scale(.27)
                    .add(drift + wind.x*.001, lift - rain*.019, wind.z*.001-drift*.83);
            float size = (float)(base.distanceTo(tip) * (.004 + (seed>>>18 & 15)*.00068));
            int color = water > .5 ? 0xff8adfff : i%3==1 ? 0xffc382ff : 0xff87eaff;
            sparks[cursor] = new Spark(time, at, velocity, size, color);
            cursor = (cursor+1) % sparks.length;
        }
    }

    void draw(Camera camera, double time, VertexConsumer out, boolean external) {
        if (external) drawTrail(camera, time, out);
        Vec3 right = new Vec3(camera.getLeftVector()), up = new Vec3(camera.getUpVector());
        for (var spark : sparks) {
            if (spark == null) continue;
            double age = time - spark.born;
            if (age < 0 || age > 10) continue;
            double drag = 1 - Math.exp(-age*.258);
            var p = spark.at.add(spark.velocity.scale(3.88*drag)).add(0,.0036*age*age,0).subtract(camera.getPosition());
            if (p.lengthSqr() < .25) continue;
            double fade = IceMesh.ease((10-age)/7) * IceMesh.ease((p.length()-.49)*3.2);
            Vec3 lateral = right.scale(spark.size*fade);
            Vec3 vertical = up.scale(spark.size*2.5*fade).add(spark.velocity.scale(.14*(1-drag)));
            vertex(out,p.add(vertical),IceMesh.fade(spark.rgb,fade*.26));
            vertex(out,p.add(lateral),IceMesh.fade(spark.rgb,fade*.91));
            vertex(out,p.subtract(lateral),IceMesh.fade(0xfff0ffff,fade));
        }
    }

    private static void vertex(VertexConsumer out, Vec3 p, int color) {
        out.addVertex((float)p.x,(float)p.y,(float)p.z).setColor(color);
    }
}
