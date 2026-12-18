package com.xxttcrystal.cube_tale_dimensional_rescue.client;

import com.mojang.blaze3d.vertex.VertexConsumer;
import com.xxttcrystal.cube_tale_magic_lib.client.effect.BladeTrailRenderer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;

import static com.xxttcrystal.cube_tale_dimensional_rescue.client.BladeMotion.*;

/** Client-only lights for a single Stariver cast. Nothing in this class applies hits. */
final class BladeEffects {
    static final int JADE = 0x2BFFB8, BLUE = 0x3699FF, GOLD = 0xFFB04A, VIOLET = 0xBB75FF;
    private final int stage;
    private final BladeMotion motion;
    private final BladePath path;
    private final Map<Stroke, Peak> peaks = new HashMap<>();
    private final Map<Stroke, Wave> waves = new HashMap<>();

    BladeEffects(int stage, BladePath path) {
        this.stage = stage;
        this.path = path;
        motion = BladeMotion.get(stage);
    }

    private static double clamp(double t) { return Mth.clamp(t,0,1); }
    private static double smooth(double t) { t = clamp(t); return t*t*(3-2*t); }
    private int color(int hand, Stroke stroke) {
        if (stroke != null && stroke.last()) return hand == 0 ? JADE : GOLD;
        if (stage == 4) return hand == 0 ? BLUE : VIOLET;
        if (stage == 3) return hand == 0 ? 0xFFCA78 : 0x83BDFF;
        if (stroke != null && stroke.heavy()) return hand == 0 ? 0x75EB92 : 0x78A6D1;
        return hand == 0 ? JADE : BLUE;
    }

    private static Vec3 inHand(Vec3 p) { return p.multiply(1,-1,-1).add(0,24,0).scale(1./16); }

    void draw(Player player, double time, float partial, boolean left, Vec3 camera,
              Matrix4f matrix, MultiBufferSource buffers, boolean firstPerson) {
        if (time < 0 || !BladeTrailRenderer.ready()) return;
        var mc = Minecraft.getInstance();
        // PlayerRenderer scales the same model down by 15/16.
        double scale = .9375 * player.getScale() / 16;
        boolean localView = player == mc.getCameraEntity() && mc.options.getCameraType().isFirstPerson();
        var out = buffers.getBuffer(BladeTrailRenderer.renderType());
        if (firstPerson || !localView) {
            for (int hand=0; hand<2; hand++)
                contact(player,hand,time,partial,left,scale,camera,matrix,out,firstPerson);
        }
        // Detached light is always a world pass, even in the first person.
        if (firstPerson || stage < 0) return;
        for (var stroke : motion.strokes) {
            if (stroke.pierce() || time < stroke.tick()-1 || time > stroke.tick()+9) continue;
            var wave = waves.get(stroke);
            if (wave == null) {
                var peak = peaks.computeIfAbsent(stroke, s ->
                        motion.peak(s,path.sample(player,partial,Math.max(0,time-s.tick())).movement(),left));
                double age = time - peak.tick();
                if (age < 0 || peak.speed() < THRESHOLD) continue;
                // Capture the launch point once. Turning, stopping or walking
                // away must not rotate or translate a released crescent.
                var transform = path.sample(player,partial,age);
                var frame = motion.at(peak.tick(),transform.movement(),left);
                var blade = frame.blade(stroke.hand());
                Vec3 tangent = transform.rotate(peak.tangent());
                Vec3 direction = transform.rotate(blade.direction());
                Vec3 normal = direction.subtract(tangent.scale(direction.dot(tangent))).normalize();
                wave = new Wave(peak,transform.point(blade.tip(),scale),normal,tangent,transform.feet().y,scale,left);
                waves.put(stroke,wave);
            }
            wave.draw(stroke,time,camera,player.getEyePosition(partial),matrix,out);
        }
    }

    private void contact(Player player, int hand, double time, float partial, boolean left, double scale,
                         Vec3 camera, Matrix4f matrix, VertexConsumer out, boolean firstPerson) {
        double start = time - (stage <= 0 ? 2.22 : 1.72);
        if (stage != 0) start = Math.max(0,start);
        int blink = stage == 4 ? 5 : 4;
        if (stage > 0 && time >= blink) start = Math.max(blink,start);
        if (time <= start) return;
        Stroke active = null;
        for (var stroke : motion.strokes) {
            if (stroke.hand() == hand && time >= stroke.tick()-1.2 && time <= stroke.tick()+2.8) active = stroke;
        }
        int tint = color(hand,active);
        int count = (int)Math.ceil((time-start)*12);
        var sections = new ArrayList<BladeTrailRenderer.Section>(count+1);
        Vec3 last = null;
        double length = 0;
        for (int i=0; i<=count; i++) {
            float age = (float)i/count;
            double ago = (time-start)*age;
            var transform = path.sample(player,partial,ago);
            var frame = motion.at(time-ago,transform.movement(),left);
            var blade = frame.blade(hand);
            Vec3 tip = blade.tip(), inside = tip.subtract(blade.direction().scale(10.6));
            Vec3 relative = frame.relativeTip(hand);
            if (last != null) length += relative.distanceTo(last);
            last = relative;
            if (firstPerson) {
                tip = inHand(tip);
                inside = inHand(inside);
            } else {
                tip = transform.point(tip,scale).subtract(camera);
                inside = transform.point(inside,scale).subtract(camera);
            }
            sections.add(new BladeTrailRenderer.Section(inside,tip,age));
        }
        if (length < .12) return;
        float power = (float)(Math.pow(clamp(length/21),.52) * (firstPerson ? .68 : .95));
        BladeTrailRenderer.draw(out,matrix,sections,0x48000000|tint,0xFF000000|tint,power);
    }

    private final class Wave {
        final Peak peak;
        final Vec3 origin, outward, tangent, axis;
        final double ground, scale;
        Wave(Peak peak, Vec3 origin, Vec3 outward, Vec3 tangent, double ground, double scale, boolean left) {
            this.peak = peak;
            this.origin = origin;
            this.outward = outward;
            this.tangent = tangent;
            this.ground = ground;
            this.scale = scale;
            this.axis = tangent.cross(outward).normalize().scale(left ? -1 : 1);
        }

        void draw(Stroke stroke, double time, Vec3 camera, Vec3 face, Matrix4f matrix, VertexConsumer out) {
            double age = time - peak.tick();
            boolean last = stroke.last(), dance = stage == 0;
            double life = last ? 7.75 : dance ? (stroke.heavy()?5.55:4.95) : (stroke.heavy()?5.25:4.4);
            if (age <= 0 || age >= life) return;
            int tint = color(stroke.hand(),stroke);
            double u = age/life, phase = u*(2-u), force = clamp((peak.speed()-THRESHOLD)/16);
            double radius = last ? 49 : dance ? 40+5*force : 32;
            double advance = (last ? 23 : dance ? 16+5*force : 15)*phase;
            double extent = (last ? 1.28 : dance ? 1.13 : 1.02)*(.12+.88*smooth(age/1.75));
            double width = (last ? 19 : dance ? 13+4*force : 10.5)*(1-.35*u);
            double intensity = smooth(age/.49)*(1-smooth((u-.24)/.76));
            Vec3 previous = null, depth = null;
            double oldAlpha = 0;
            Vec3 eye = camera.subtract(face).normalize();
            for (int j=0; j<=54; j++) {
                double f = j/54., angle = (2*f-1)*extent+.19*phase;
                double co = Math.cos(angle), si = Math.sin(angle), shape = Math.sin(f*Math.PI);
                Vec3 p = origin.add(outward.scale(((radius+advance)*co-radius)*scale))
                        .add(tangent.scale((radius+.35*advance)*si*scale));
                Vec3 across = axis.scale(stroke.hand()==0 ? -.32 : .32).subtract(outward.scale(co)).subtract(tangent.scale(si));
                double height = (p.y-ground)/scale;
                Vec3 toFace = p.add(across.scale(width*.19*shape*scale)).subtract(face);
                double cover = smooth(toFace.dot(eye)/(5*scale))*(1-smooth((toFace.cross(eye).length()/scale-4)/9));
                double alpha = intensity*Math.pow(shape,.54)*smooth((height+4)/7)*(1-.72*cover);
                if (height < 2) p = p.add(0,(2*Math.exp((height-2)*.5)-height)*scale,0);
                Vec3 v = across.scale(width*Math.pow(shape,.88)*scale);
                if (p.y+v.y < ground+.18*scale) v = new Vec3(v.x,ground+.18*scale-p.y,v.z);
                p = p.subtract(camera);
                if (previous != null) {
                    // The shared blade shader supplies the white hot rim. Two
                    // fine wake lines flank the coloured, cupped inner face.
                    band(out,matrix,previous,p,depth,v,1,0,tint,oldAlpha,alpha);
                    band(out,matrix,previous,p,depth,v,.799,.77,tint,oldAlpha*.63,alpha*.63);
                    if (j < 37) band(out,matrix,previous,p,depth,v,-.188,-.21,tint,oldAlpha*.46,alpha*.46);
                }
                if (j==32 || j%9==4) {
                    double r = (j==32 ? (stroke.heavy()?4.5:3.15) : 1.15)*scale;
                    Vec3 along = tangent.scale(co).subtract(outward.scale(si));
                    sparkle(out,matrix,p,along,across.normalize(),r,tint,alpha);
                }
                previous = p;
                depth = v;
                oldAlpha = alpha;
            }
        }
    }

    private static void band(VertexConsumer out, Matrix4f matrix, Vec3 a, Vec3 b, Vec3 va, Vec3 vb,
                             double root, double tip, int color, double alpha, double beta) {
        vertex(out,matrix,a.add(va.scale(root)),color,alpha*.26,0);
        vertex(out,matrix,a.add(va.scale(tip)),color,alpha,1);
        vertex(out,matrix,b.add(vb.scale(tip)),color,beta,1);
        vertex(out,matrix,b.add(vb.scale(root)),color,beta*.26,0);
    }

    private static void sparkle(VertexConsumer out, Matrix4f matrix, Vec3 p, Vec3 along, Vec3 across,
                                double radius, int tint, double alpha) {
        for (int i=0; i<2; i++) {
            Vec3 a = (i==0 ? along : across).scale(radius);
            Vec3 b = (i==0 ? across : along).scale(radius*.13);
            vertex(out,matrix,p.add(a),tint,0,.75f);
            vertex(out,matrix,p.add(b),0xFFFFFF,alpha,.94f);
            vertex(out,matrix,p.subtract(a),tint,0,.75f);
            vertex(out,matrix,p.subtract(b),0xFFFFFF,alpha,.94f);
        }
    }

    private static void vertex(VertexConsumer out, Matrix4f matrix, Vec3 p, int color, double alpha, float u) {
        int argb = color | (int)Math.round(clamp(alpha)*255)<<24;
        out.addVertex(matrix,(float)p.x,(float)p.y,(float)p.z).setColor(argb).setUv(u,0);
    }
}
