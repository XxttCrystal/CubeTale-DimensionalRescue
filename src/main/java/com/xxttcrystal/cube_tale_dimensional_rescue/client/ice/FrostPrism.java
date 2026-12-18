package com.xxttcrystal.cube_tale_dimensional_rescue.client.ice;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.xxttcrystal.cube_tale_dimensional_rescue.DimensionalRescue;
import com.xxttcrystal.cube_tale_dimensional_rescue.ice.IceFx;
import static com.xxttcrystal.cube_tale_dimensional_rescue.client.ice.IceMesh.*;
import java.io.IOException;
import javax.annotation.Nullable;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterShadersEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.joml.Matrix4f;

/** Animated refraction, haloes and perspective-correct ribbons in a single depth-tested draw. */
@EventBusSubscriber(modid = DimensionalRescue.MOD_ID, value = Dist.CLIENT)
public final class FrostPrism {
    private static final double TAU = Math.PI * 2;
    private static ShaderInstance program;
    private static final RenderType FIELD = RenderType.create("rescue_frost_prism",
            DefaultVertexFormat.POSITION_TEX_COLOR, VertexFormat.Mode.QUADS, 131072, false, true,
            RenderType.CompositeState.builder()
                    .setShaderState(new RenderStateShard.ShaderStateShard(() -> program))
                    .setTransparencyState(RenderStateShard.TRANSLUCENT_TRANSPARENCY)
                    .setCullState(RenderStateShard.NO_CULL)
                    .setWriteMaskState(RenderStateShard.COLOR_WRITE)
                    .createCompositeState(false));
    private final Matrix4f pose;
    private final Vec3 eye, right, up;
    private final VertexConsumer buffer;
    private final FrostSprites sprites;

    @SubscribeEvent public static void setup(RegisterShadersEvent event) throws IOException {
        FrostSprites.register(event);
        event.registerShader(new ShaderInstance(event.getResourceProvider(), DimensionalRescue.id("frost_prism"),
                DefaultVertexFormat.POSITION_TEX_COLOR), shader -> program = shader);
    }

    public static boolean ready() { return program != null && FrostSprites.ready(); }

    FrostPrism(RenderLevelStageEvent event, MultiBufferSource.BufferSource source, double time) {
        program.safeGetUniform("FrostTime").set((float) (time / 20));
        pose = event.getPoseStack().last().pose();
        var camera = event.getCamera();
        eye = camera.getPosition();
        sprites = new FrostSprites(pose, eye, time);
        right = new Vec3(camera.getLeftVector()).reverse();
        up = new Vec3(camera.getUpVector());
        buffer = source.getBuffer(FIELD);
    }

    void finish(MultiBufferSource.BufferSource source) {
        source.endBatch(FIELD);
        sprites.draw(source);
    }

    private void vertex(Vec3 p, double u, double v, int color) {
        buffer.addVertex(pose, (float) (p.x - eye.x), (float) (p.y - eye.y), (float) (p.z - eye.z))
                .setUv((float) u, (float) v).setColor(color);
    }

    private void quad(Vec3 a, Vec3 b, Vec3 c, Vec3 d, int type, int color) {
        strip(a, b, c, d, 0, 1, type, color);
    }

    private void strip(Vec3 a, Vec3 b, Vec3 c, Vec3 d, double u, double v, int type, int color) {
        if ((color >>> 24) < 3) return;
        vertex(a, type * 2 + u, 0, color);
        vertex(b, type * 2 + v, 0, color);
        vertex(c, type * 2 + v, 1, color);
        vertex(d, type * 2 + u, 1, color);
    }

    private void plane(Vec3 p, Vec3 a, Vec3 b, int type, int color) {
        if (type == 1) {
            sprites.mark(p,a,b,color);
            return;
        }
        var u = a.add(b);
        var v = a.subtract(b);
        quad(p.subtract(u), p.add(v), p.add(u), p.subtract(v), type, color);
    }

    private void shine(Vec3 p, double size, int color) {
        if (eye.distanceToSqr(p) < Math.max(.49, size * size * .78)) return;
        plane(p, right.scale(size), up.scale(size), 3, color);
    }

    private void seal(Vec3 p, double size, double angle, int color) {
        plane(p, radial(angle).scale(size), radial(angle + Math.PI * .5).scale(size), 1, color);
    }

    private void light(Vec3 a, Vec3 b, double width, int color) {
        Vec3 side = a.subtract(b).cross(eye.subtract(a)).normalize().scale(width);
        quad(a.subtract(side), b.subtract(side), b.add(side), a.add(side), 4, color);
    }

    // A diamond-shaped cross section, a sloped shoulder and a chisel point.
    private void spire(Vec3 root, Vec3 axis, double radius, double turn, int color) {
        if (axis.lengthSqr() < .004) return;
        Vec3 crest = root.add(axis.scale(.65));
        Vec3 peak = root.add(axis);
        Vec3 edge = radial(turn);
        for (int i = 1; i <= 4; i++) {
            Vec3 next = radial(turn + i * TAU / 4);
            int tint = shade(color, switch (i) { case 1 -> .84; case 2 -> .62; case 3 -> .96; default -> .76; });
            Vec3 l = crest.add(edge.scale(radius * .77)), r = crest.add(next.scale(radius * .77));
            quad(root.add(edge.scale(radius)), root.add(next.scale(radius)), r, l, 5, tint);
            quad(l, r, peak, peak, 5, tint);
            edge = next;
        }
        light(crest,peak,radius*.32,fade(WHITE,.61 * (color >>> 24) / 255.));
    }

    private void veil(Vec3 at, double radius, double start, double span, double height, int color) {
        int parts = span > Math.PI ? 56 : 32;
        Vec3 previous = at.add(radial(start).scale(radius));
        for (int i = 1; i <= parts; i++) {
            double u = (double) i / parts;
            Vec3 next = at.add(radial(start + span * u).scale(radius));
            strip(previous, next, next.add(0, height, 0), previous.add(0, height, 0),
                    u - 1.0 / parts, u, 2, color);
            previous = next;
        }
    }

    private void arc(Vec3 at, double start, double span, double radius, double width,
                     double tilt, double lift, int color) {
        Vec3 inner = null, outer = null;
        for (int i = 0; i <= 48; i++) {
            double u = i / 48.;
            Vec3 dir = radial(start + span * u);
            double h = tilt * (u - .5) + lift * Math.sin(Math.PI * u);
            double w = width * (.08 + .92 * Math.sin(Math.PI * u));
            Vec3 a = at.add(dir.scale(radius - w)).add(0,h - w * .16,0);
            Vec3 b = at.add(dir.scale(radius)).add(0,h + w * .1,0);
            if (i > 0) strip(inner, a, b, outer, (i - 1) / 48., u, 0, color);
            inner = a;
            outer = b;
        }
    }

    // Interleaved, wind-swept snow streamers. Each cell lives in world space, never on the screen.
    void gusts(double age, double power) {
        double drift = .46*age + 1.37*Math.sin(age*.136);
        int x0 = (int)Math.floor((eye.x-drift)/7), z0 = (int)Math.floor((eye.z-.37*drift)/7);
        int y0 = (int)Math.floor(eye.y/5);
        for (int i=x0-4; i<=x0+4; i++) for (int j=z0-4; j<=z0+4; j++) {
            for (int y=y0-1; y<=y0+2; y++) {
                int seed = (int)net.minecraft.util.Mth.getSeed(i,y,j);
                double x = i*7 + drift + (seed & 31)*.222;
                double z = j*7 + drift*.37 + (seed>>>5 & 31)*.217;
                double h = y*5 + (seed>>>10 & 31)*.154 + .54*Math.sin(age*.15+(seed&63));
                Vec3 center = new Vec3(x,h,z);
                double distance = eye.distanceTo(center);
                if (distance < 3.1 || distance > 27) continue;
                double opacity = power * ease((distance-3.1)/3) * (1-ease((distance-16)/11));
                double pulse = .5+.5*Math.sin((seed&255) + age*(.11+(seed>>>20 & 7)*.009));
                double radius = 1.8 + .12*(seed>>>15 & 31);
                double height = (seed&3)==0 ? .9 : .18 + (seed>>>20 & 15)*.025;
                Vec3 span = new Vec3(radius,-.18*radius,.37*radius);
                plane(center,span,UP.scale(height),6,fade((seed&1)==0?WHITE:PALE,opacity*(.16+.51*pulse)));
            }
        }
    }

    // Riven Frost visual controls. Width grows inwards from the unchanged white edge.
    private static final double INWARD_EXTENSION = .40;
    private static final int OUTER_BRANCHES = 6;
    private static final double MAX_THICKNESS_RATIO = .07; // Full top-to-bottom distance / widest body
    private static final double THICKNESS_EXPONENT = 1.18; // Larger values delay the rise

    private record Rib(double s, double v, Vec3 bottom, Vec3 top, int data) {}

    private static Rib rib(Vec3 edge, Vec3 dir, double s, double v, double width, double bank, double half, int data) {
        var mid = edge.subtract(dir.scale((1-v)*width)).add(0,(1-v)*bank,0);
        // Bevel the cutting edge. Keep enough height on the inside to read the side in first person.
        double h = half * (1 - .58*Math.pow(v,5));
        return new Rib(s,v,mid.add(0,-h,0),mid.add(0,h,0),data);
    }

    // The two skins share a radial coordinate across all branches. Mirroring reverses the winding.
    private void skin(Rib a, Rib b, Rib c, Rib d) {
        vertex(a.top,14+a.s,a.v,a.data);
        vertex(b.top,14+b.s,b.v,b.data);
        vertex(c.top,14+c.s,c.v,c.data);
        vertex(d.top,14+d.s,d.v,d.data);
        vertex(d.bottom,14+d.s,d.v,d.data);
        vertex(c.bottom,14+c.s,c.v,c.data);
        vertex(b.bottom,14+b.s,b.v,b.data);
        vertex(a.bottom,14+a.s,a.v,a.data);
    }

    private void wall(Rib a, Rib b) {
        // Type 8 uses the blue channel for height across the exposed cut.
        vertex(a.bottom,16+a.s,a.v,a.data);
        vertex(b.bottom,16+b.s,b.v,b.data);
        vertex(b.top,16+b.s,b.v,b.data | 255);
        vertex(a.top,16+a.s,a.v,a.data | 255);
    }

    private void crescent(Vec3 origin, double front, double hand, double r, double swept,
                          double t, double power, boolean close) {
        int segments = (int)Math.ceil((close ? 48 : 84)*swept);
        if (segments == 0 || t >= FrostCut.BLADE_END) return;
        double radius = close ? r*FrostCut.INNER : r;
        double scale = radius * (close ? .57 : .51) * (.74+.26*swept);
        // Original pigment occupied approximately .15 .. .80 of the old ribbon.
        double width = scale * .65 * (close ? 1 : 1+INWARD_EXTENSION);
        int count = close ? 4 : OUTER_BRANCHES;
        int base = fade(0xff000000 | (close ? 0xff00 : 0), power);
        boolean mirror = hand < 0;
        // Every branch uses identical rings up to the split, including during erosion.
        // Beyond it each tail has its own length and closes continuously at its tip.
        double split = .71;
        int bodySteps = Math.max(1,(int)Math.ceil(segments*split));
        for (int j=0; j<count; j++) {
            boolean rim = j == count-1;
            double end = rim ? .985 : j == count-2 ? .961 : .894 + .076*j/count - (j%2 == 0 ? .05 : 0);
            int tailSteps = Math.max(1,(int)Math.ceil(segments*(end-split)));
            double point = rim ? 1 : .36+.23*(j%2);
            Rib low = null, high = null;
            Vec3 lastEdge = null, lastGlow = null;
            for (int i=0; i<=bodySteps+tailSteps; i++) {
                double fork = Math.max(0,i-bodySteps)/(double)tailSteps;
                double s = i <= bodySteps ? split*i/bodySteps : split+(end-split)*fork;
                double u = swept*(1-s);
                var dir = radial(front + hand*Math.PI*(u-.5));
                var edge = origin.add(dir.scale(radius)).add(0,FrostCut.y(u)+(close ? .035 : 0),0);
                // Keep each ring at its original angle. Fade its cross-section into the white rim.
                double energy = FrostCut.remaining(t,u);
                int data = base | ((int)Math.round(255*energy) << 16);
                double breadth = Math.pow(Math.sin(s*1.83),1.23)*energy;
                double bank = (close ? .21 : .095)*scale*.65*breadth;
                double taper = Math.pow(fork,1.55);
                double h = .5*width*MAX_THICKNESS_RATIO*Math.pow(Math.min(1,s/.80),THICKNESS_EXPONENT)
                        * (1 - Math.pow(fork,4))*energy;
                Rib inner = rib(edge,dir,s,(j+point*taper)/count,width*breadth,bank,h,data);
                Rib outer = rib(edge,dir,s,(j+1-(1-point)*taper)/count,width*breadth,bank,h,data);
                if (i > 0) {
                    if (mirror) skin(inner,low,high,outer);
                    else skin(low,inner,outer,high);
                    if (j == 0 || fork > 0) wall(mirror ? inner : low,mirror ? low : inner);
                    if (rim || fork > 0) wall(mirror ? high : outer,mirror ? outer : high);
                }
                if (rim) {
                    var glow = edge.add(dir.scale(.20*scale*breadth*(1-taper)));
                    if (i > 0) {
                        vertex(lastEdge,18+low.s,0,low.data);
                        vertex(edge,18+s,0,data);
                        vertex(glow,18+s,1,data);
                        vertex(lastGlow,18+low.s,1,low.data);
                    }
                    lastEdge = edge;
                    lastGlow = glow;
                }
                low = inner;
                high = outer;
            }
        }
    }

    private void cutGlints(Vec3 origin, double front, double hand, double r, double swept,
                           double t) {
        // Isolated glints on the white edges, with no separate stroke outside either arc.
        for (int i=0; i<25; i++) {
            double u = .18 + i*.031;
            if (u > swept) break;
            if (i%6 != 3 && i%7 != 1) continue;
            double lift = 1-FrostCut.remaining(t,u);
            var dir = radial(front + hand*Math.PI*(u-.5+.044*lift));
            double flash = FrostCut.glint(t,u)*(.56+.44*Math.cos(7.37*i-1.63*t));
            if (i%6 == 3) {
                var fleck = origin.add(dir.scale(r)).add(0,FrostCut.y(u),0);
                shine(fleck,.37+.18*(i%4),fade(WHITE,flash));
            }
            if (i%7 == 1) {
                var spark = origin.add(dir.scale(r*FrostCut.INNER)).add(0,FrostCut.y(u)+.035,0);
                shine(spark,.29,fade(WHITE,flash));
            }
        }

        // Scatter smaller glints between the large stars. Their phase stays fixed across frames.
        if (eye.distanceToSqr(origin) > 32*32) return;
        int stars = switch (net.minecraft.client.Minecraft.getInstance().options.particles().get()) {
            case ALL -> 32;
            case DECREASED -> 14;
            case MINIMAL -> 0;
        };
        for (int i=0; i<stars; i++) {
            double phase = i*2.39996;
            double u = .035 + .93*(i+.5+.31*Math.sin(phase))/stars;
            if (u > swept) break;
            double flash = FrostCut.glint(t,u)*(.57+.43*Math.sin(phase+1.18*t));
            if (flash < .03) continue;
            boolean inner = i%4 == 1;
            double radius = r*(inner ? FrostCut.INNER : 1);
            double lift = 1-FrostCut.remaining(t,u);
            var dir = radial(front+hand*Math.PI*(u-.5+(.04+.024*Math.sin(phase))*lift));
            var star = origin.add(dir.scale(radius*(.91+.12*Math.cos(phase)+.042*lift)))
                    .add(0,FrostCut.y(u)+.16*Math.sin(phase*3)+.24*lift,0);
            shine(star,(inner ? .17 : .31)*(.82+.29*Math.cos(phase*2)),fade(i%3 == 0 ? PALE : WHITE,flash));
        }
        if (stars > 0 && FrostCut.fadeAge(t,0) > 0)
            driftingStars(origin,front,hand,r,t,stars*6);
    }

    // Stable per-stroke samples. Each star detaches when its own slice fades, then coasts along
    // the curve. Reconstruct from fractional scene time, without spawning a new cloud each frame.
    private void driftingStars(Vec3 origin, double front, double hand, double r, double t, int count) {
        for (int i=0; i<count; i++) {
            double phase = i*2.39996323;
            double u = (i+.5+.42*Math.sin(phase))/count;
            double age = FrostCut.fadeAge(t,u);
            if (age <= 0) break;
            double life = (age-.85-.72*Math.cos(3*phase))/(6.2+1.15*Math.sin(5*phase));
            if (life <= 0 || life >= 1) continue;
            boolean inner = i%4 == 1;
            double coast = life*(2-life);
            double travel = (.092+.054*Math.cos(phase))*coast;
            double along = u + travel*Math.min(1,(1-u)*6);
            var dir = radial(front+hand*Math.PI*(along-.5));
            double inset = (.12+.12*Math.sin(7*phase))*Math.sin(Math.PI*(1-u)*.58);
            double spread = .082*coast*Math.cos(9*phase);
            double radius = r*(inner ? FrostCut.INNER : 1)*(1-inset+spread);
            double lift = (.26+.55*Math.sin(2*phase))*coast-.13*life*life;
            var point = origin.add(dir.scale(radius)).add(0,FrostCut.y(along)+lift+(inner ? .035 : 0),0);
            double opacity = ease(life/.16)*(1-ease((life-.25)/.75));
            double size = (inner ? .17 : .34)*(.92+.47*Math.cos(4*phase))*(1-.45*life);
            int color = i%5 == 0 ? 0xffccafff : i%3 == 0 ? PALE : WHITE;
            shine(point,size,fade(color,opacity*(.8+.2*Math.cos(phase+age*1.8))));
        }
    }

    void draw(IceFx fx, @Nullable Entity actor, Vec3 at, Vec3 to, double t, double q) {
        if (at.distanceToSqr(eye) > 88 * 88) return;
        Vec3 p = at.add(0,.065,0);
        double alpha = 1 - ease((q - .54) / .46);
        double front = Math.atan2(fx.to().x,fx.to().z);
        double yaw = actor == null ? 0 : -Math.toRadians(actor.getYRot());
        switch (fx.kind()) {
            case LINK, HOOK -> {
                Vec3 hand = at.add(radial(yaw + .59).scale(.61)).add(0,1.23,0);
                Vec3 caught = fx.from().lerp(fx.to(),ease((t - 2.8) / 2.5));
                Vec3 tip = hand.lerp(caught, ease((t + 1) / 3.8) * (1 - ease((t - 10) / 4)));
                double beam = hand.distanceTo(tip);
                if (beam < .05) return;
                boolean rescue = fx.kind() == IceFx.Kind.LINK;
                int color = rescue ? GOLD : CYAN;
                var side = tip.subtract(hand).normalize().cross(UP).normalize();
                sprites.chain(hand, tip, fade(PALE, alpha));
                light(hand, tip, .25, fade(BLUE, .32 * alpha));
                for (int strand = 0; strand < 2; strand++) {
                    Vec3 last = hand;
                    int steps = Math.clamp((int) (beam * 6), 16, 80);
                    for (int j = 1; j <= steps; j++) {
                        double r = (double) j / steps;
                        double arc = strand * Math.PI + r * Math.min(39, beam * 3.17) - t * .48;
                        double amp = .164 * Math.sin(Math.PI * r);
                        Vec3 next = hand.lerp(tip, r).add(side.scale(amp * Math.cos(arc))).add(0,amp * Math.sin(arc),0);
                        light(last, next, .055, fade(strand == 0 ? CYAN : color,.85 * alpha));
                        if (j % 5 == 2) shine(next,.162,fade(PALE,alpha));
                        last = next;
                    }
                }
                shine(tip, .67, fade(color,alpha));
                plane(tip, right.scale(.56), up.scale(.56), 1, fade(color, .77 * alpha));
                if (t >= 5) {
                    var low = fx.to().add(0,-.76,0);
                    seal(low,1.22,.067*t,fade(CYAN,alpha));
                    veil(low,.676,-q,TAU,1.54,fade(color,.57*alpha));
                    if (!rescue) for (int i = 0; i < 3; i++) {
                        double pulse = (t - 5 - 2 * i) / 5;
                        if (pulse < 0 || pulse > 1) continue;
                        var axis = right.scale(i % 2 == 0 ? .65 : -.65).add(0,.8,0);
                        light(fx.to().subtract(axis), fx.to().add(axis), .25, fade(WHITE,1-pulse));
                    }
                }
            }
            case SLASH -> {
                double power = FrostCut.arrival(t);
                if (power < .01) break;
                boolean left = actor instanceof net.minecraft.world.entity.LivingEntity e
                        && e.getMainArm() == net.minecraft.world.entity.HumanoidArm.LEFT;
                double hand = left ? -1 : 1;
                double r = fx.scale() * FrostCut.reach(t);
                double swept = FrostCut.bladeSweep(t);
                crescent(fx.from(), front, hand, r, swept, t, power, false);
                crescent(fx.from(), front, hand, r, swept, t, power, true);
                cutGlints(fx.from(), front, hand, r, swept, t);
            }
            case SUMMON -> {
                var spot = fx.to().add(0,.061,0);
                double d = 1.38 * ease((t+2)/5);
                seal(spot,d,-q,fade(CYAN,alpha));
                veil(spot,.9,q*2,TAU,3.18,fade(BLUE,.7*alpha));
                for (int i = 0; i < 6; i++) {
                    Vec3 dir = radial(i*TAU/6 - t*.128);
                    var a = spot.add(dir.scale(.92));
                    var b = spot.add(dir.scale(.57)).add(0, (fx.scale()==3?5.3:3.25)*ease(q*1.63),0);
                    light(a,b,.093,fade(PALE,.93*alpha));
                    shine(b,.31,fade(i%2==1?GOLD:WHITE,alpha));
                }
                if (fx.scale() == 3) {
                    seal(spot.add(0,3.08,0),1.62, q, fade(GOLD,alpha));
                    light(spot,spot.add(0,5.3,0),.83,fade(CYAN,alpha));
                }
            }
            case IMPACT -> {
                Vec3 spot = fx.from().add(0,.066,0);
                int move = (int) fx.scale();
                if (move < 2) {
                    var side = fx.to().cross(UP);
                    for (int i = 0; i < 10; i++) {
                        double n = i / 10.;
                        Vec3 dir = move == 0 ? UP : side.scale(.57).add(0,1,0);
                        Vec3 a = spot.add(fx.to().scale(.41+i*.43));
                        Vec3 b = dir.scale((move==0 ? 2.41 - n*1.64 : .38+n*2.39) * alpha);
                        spire(a,b,.213,i*.2,fade(CYAN,.82*alpha));
                        shine(a.add(b),.36,fade(PALE,alpha));
                    }
                    var start = spot.add(0,move==0?3.42:.21,0);
                    light(start,spot.add(fx.to().scale(4.5)).add(0,move==0?.22:2.7,0),.52,fade(WHITE,alpha));
                } else {
                    double d = 4.5 * ease((t+2)/7);
                    if (move == 2) {
                        arc(spot.add(0,.92,0),front+t*.14,TAU,d,1.39,.42,0,fade(WHITE,alpha));
                        arc(spot.add(0,.67,0),front+Math.PI-t*.15,TAU,d*.86,.82,-.61,0,fade(CYAN,alpha));
                    } else {
                        seal(spot,d+.31,0,fade(CYAN,alpha));
                        veil(spot,d,0,TAU,2.1,fade(CYAN,.8*alpha));
                        for (int i = 0; i < 16; i++) {
                            var dir = radial(i*TAU/16);
                            spire(spot.add(dir.scale(d*.71)),dir.scale(.57).add(0,alpha*(1.16+i%3*.51),0),.336,i,fade(PALE,alpha));
                        }
                    }
                }
            }
            case RUSH -> {
                if (actor == null) return;
                // Position and distance come from the interpolated guard. A blocked lane stops at the wall.
                var dir = fx.to();
                var side = dir.cross(UP);
                var base = fx.from().add(0,.071,0);
                if (t < 10) seal(base,1.05,-t*.13,fade(CYAN,.97 * (1-ease((t-6)/4))));
                if (t < 7) return;
                double d = Math.clamp(at.subtract(fx.from()).dot(dir),0,12);
                if (d < .05) return;
                var head = base.add(dir.scale(d));
                var back = head.subtract(dir.scale(Math.min(d,5.8)));
                light(back,head,.55,fade(CYAN,.89*alpha));
                light(back.add(0,.07,0),head.add(0,.07,0),.127,fade(WHITE,alpha));
                for (int s = -1; s <= 1; s += 2) {
                    Vec3 rim = side.scale(s*.385).add(0,1.27,0);
                    light(back.add(rim).add(0,.29,0),head.add(rim),.117,fade(PALE,.94*alpha));
                    if (((int)fx.scale() & (s == 1 ? 1 : 2)) == 0) continue;
                    var n = side.scale(s);
                    for (int i = 0; i <= d; i++) {
                        double h = Math.sin(Math.PI * Math.clamp((d-i)/6,0,1));
                        if (h <= .005) continue;
                        var foot = base.add(dir.scale(i)).add(n.scale(.91));
                        Vec3 spike = n.scale(.62).subtract(dir.scale(.44)).add(0,(1.02+i%3*.54)*h,0);
                        spire(foot,spike,.29,i*.5,fade(CYAN,h*alpha));
                        shine(foot.add(spike),.45,fade(PALE,h*alpha));
                    }
                }
            }

            case CARVE, SEAL -> {
                boolean item = fx.kind() == IceFx.Kind.CARVE;
                var spot = item ? p.add(radial(yaw).scale(.96)).add(0,.928,0) : fx.to().add(0,.063,0);
                double size = item ? .81 - .56 * q : 1.46;
                double h = item ? 1.02 : 3.36;
                double shrink = .96 - .29 * q;
                seal(spot, size * (1 + .24 * Math.sin(q * Math.PI)), -q, fade(CYAN,.96));
                if (item) {
                    shine(spot,.53+.18*Math.cos(t*.32),GOLD);
                    plane(spot,right.scale(size),up.scale(size),1,fade(GOLD,.79));
                } else {
                    veil(spot,.918 + .36 * (1-q),q*2,TAU,h*ease(q*1.37),fade(CYAN,.49));
                    seal(spot.add(0,3.42 - .84*q,0),1.2-q*.5,2*q,fade(GOLD,.84));
                }
                for (int i = 0; i < 6; i++) {
                    double k = t*.085+i*TAU/6;
                    var dir = radial(k);
                    var next = radial(k+.38);
                    double height = item ? .39*Math.sin(k) : .1 + (i*.166+q*2)%1*h;
                    var pos = spot.add(dir.scale(size * shrink)).add(0,height,0);
                    var end = spot.add(next.scale(size * shrink)).add(0,height+.35,0);
                    int col = fade(i%3==0 ? GOLD : PALE,.78);
                    light(pos,end,.09,col);
                    shine(pos,item?.23:.46,col);
                }
            }
            case BREAK, REVIVE, SHATTER -> {
                boolean revival = fx.kind() == IceFx.Kind.REVIVE;
                boolean shard = fx.kind() == IceFx.Kind.SHATTER;
                double radius = (revival ? 2.31 : shard ? 1.24 : 7) * ease(1.6*q+.042);
                Vec3 base = fx.from().add(0,.061,0);
                int col = revival ? GOLD : CYAN;
                seal(base, radius, q, fade(col,alpha));
                veil(base, radius, q, TAU, revival ? 4 : 1.8, fade(PALE,.52*alpha));
                Vec3 core = base.add(0,1.19,0);
                shine(core,shard?.81:2.37,fade(col,alpha));
                if (revival) {
                    for (int i=0;i<7;i++) {
                        Vec3 dir = radial(i*TAU/7+q*2);
                        light(base.add(dir.scale(.85)),base.add(dir.scale(.13)).add(0,7.15,0),.34,fade(i%2==0?GOLD:PALE,.69*alpha));
                    }
                } else if (!shard) for (int i=0;i<20;i++) {
                    var dir = radial(i*TAU/20);
                    var a = base.add(dir.scale(radius*.86));
                    spire(a,dir.scale(.37).add(0,(1.08+i%4*.3)*alpha,0),.236,i,fade(CYAN,alpha));
                }
            }
            case OATH, PACT -> {
                boolean chanting = fx.kind()==IceFx.Kind.OATH;
                double light = chanting ? ease((t+1)/9) : alpha;
                var b = to.add(0,.065,0);
                double width = chanting ? .79 + q*1.36 : 1.88+q*.53;
                for (int i=0;i<2;i++) {
                    Vec3 mark = i==0 ? p : b;
                    int color = i==0 ? GOLD : CYAN;
                    seal(mark,width,-q,fade(color,light));
                    veil(mark,width*.77,-q*2,TAU,3.11,fade(color,.43*light));
                    shine(mark.add(0,chanting?1.08+q*1.82:2.42,0),.92,fade(color,light));
                }
                double k = chanting ? ease((q-.2)*1.25) : 1;
                Vec3 a1 = p.add(0,2.07,0), b1 = b.add(0,2.07,0);
                Vec3 mid = a1.lerp(b1,.5).add(0,1.64,0);
                for (int i = 0; i < 24; i++) {
                    double u = i/24., v = (i+1)/24.;
                    if (Math.abs(2*u-1) < 1-k) continue;
                    Vec3 x = a1.lerp(mid,u).lerp(mid.lerp(b1,u),u);
                    Vec3 y = a1.lerp(mid,v).lerp(mid.lerp(b1,v),v);
                    light(x,y,.13,fade(i<12?GOLD:CYAN,light));
                    if (i%4==0) shine(x,.41,fade(WHITE,light));
                }
            }
            case BITE, ECHO, HEAL, SHIELD, TOTEM -> {
                boolean bite = fx.kind()==IceFx.Kind.BITE;
                boolean help = fx.kind()==IceFx.Kind.HEAL || fx.kind()==IceFx.Kind.TOTEM;
                int color = help ? GOLD : bite ? BLUE : CYAN;
                Vec3 center = p.add(0, .97, 0);
                if (bite) {
                    plane(center,right.scale(.94),up.scale(.94),1,fade(BLUE,alpha));
                    for (int i = 0; i<3; i++) {
                        Vec3 x = center.add(right.scale((i-1)*.231));
                        var dir = right.scale(.27).add(0,.69,0);
                        light(x.subtract(dir),x.add(dir),.13,fade(CYAN,alpha));
                    }
                } else {
                    seal(p,.96,q,fade(color,.8*alpha));
                    if (eye.distanceToSqr(center) >= 1.21) veil(p,.56,q,TAU,1.48,fade(color,.38*alpha));
                    shine(center,.96,fade(color,alpha));
                }
            }
            case EXPIRE, FADE, CANCEL -> {}
        }
    }
}
