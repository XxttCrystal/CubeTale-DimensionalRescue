package com.xxttcrystal.cube_tale_dimensional_rescue.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.xxttcrystal.cube_tale_dimensional_rescue.fun.ScytheWave;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.phys.Vec3;

import static com.xxttcrystal.cube_tale_dimensional_rescue.client.ReaperLight.*;
import static java.lang.Math.*;

/** An oriented, closed sickle with five individually tapered tips and a cut-glass ridge. */
final class ScytheWaveMesh {
    private static final int JADE=0x31FFD0, VIOLET=0xC195FF, AMBER=0xFFB35C;
    static int color(int mode) { return mode==2 ? VIOLET : mode==1 ? AMBER : JADE; }
    private static final double[] BEVEL = {0,.19,.46,.61,.81,1};
    private static final double[] LENGTH = {.703,.785,.839,.918,1};
    private static final double[] POINT = {.25,.63,.44,.72,1};
    private static final double SPLIT=.47;
    private static final Vec3 EAST=new Vec3(1,0,0);

    private ScytheWaveMesh() {}

    static void render(ScytheWave wave, float partial, PoseStack poses, MultiBufferSource buffers) {
        if (!ReaperLight.ready()) return;
        Vec3 f=wave.getDeltaMovement().normalize();
        if (f.lengthSqr()<.5) return;
        double r=wave.radius(), age=wave.tickCount+partial;
        boolean ghost=wave.spectral(), wide=wave.strong();
        double bank=(ghost?-.38:wide?.18:.29)+.052*sin(.32*age);
        // The camera can be inside the newly created projectile. Let the lip clear the eye first.
        double distance=Minecraft.getInstance().gameRenderer.getMainCamera().getPosition()
                .distanceTo(wave.getPosition(partial));
        double opacity=smoothstep(.46*r,1.75*r,distance);
        if (opacity<=0) return;
        var brush=new ReaperLight(buffers.getBuffer(EFFECT),poses.last().pose(),Vec3.ZERO,
                wave.level().getGameTime()+partial);
        // Collision is tested with the centreline against a box inflated by r.
        // The sharp edge is at the leading side of that volume, not its centre.
        draw(brush,f.scale(r),f,r,bank,color(ghost?2:wide?1:0),opacity,age,wide,distance>22,true);
    }

    private record Rib(Vec3 low,Vec3 high,double v) {}
    private record Section(Vec3 lip,Vec3 root,Vec3 halo,Vec3 tail,double half,double u) {
        Rib rib(Vec3 normal, double v) {
            // Both skins share each sample. An asymmetric ridge catches the light from either side.
            Vec3 middle=root.lerp(lip,v);
            double slope=v<.46 ? .36+1.39*v : 1.0-1.68*(v-.46);
            Vec3 rise=normal.scale(half*slope);
            return new Rib(middle.subtract(rise),middle.add(rise),v);
        }
    }

    private static Section at(Vec3 center,Vec3 f,Vec3 span,Vec3 n,double r,double t,double age,boolean wide) {
        double angle=t*1.44, across=sin(angle), along=cos(angle);
        double arc=r*(1-along)*1.42;
        Vec3 lip=center.add(span.scale(r*across/sin(1.44))).subtract(f.scale(arc))
                .add(n.scale(r*(.035-.15*t*t+.07*t*t*t)));
        // Turn the cross-section with the arc. A straight extrusion bunches all five points together.
        double mass=1-.52*t*t;
        double half=r*(wide?.119:.127)*mass;
        double breadth=r*(wide?.60:.50)*mass;
        Vec3 root=lip.subtract(f.scale(breadth*(.21+.79*along)))
                .subtract(span.scale(breadth*.62*across)).add(n.scale(.44*half));
        Vec3 halo=lip.add(f.scale(r*.18*along)).add(span.scale(r*.14*across));
        double reach=r*(wide?.71:.54)*mass;
        Vec3 tail=root.subtract(f.scale(reach)).subtract(span.scale(reach*.37*across))
                .add(n.scale(half*(.14*sin(4*t-age*.29)-.31)));
        return new Section(lip,root,halo,tail,half,(t+1)*.5);
    }

    private static void skin(ReaperLight ink, Rib a,Rib b,Rib c,Rib d,
                             double u,double v,int color,double opacity) {
        // In the local frame span x normal = forward. Wind outward; the shader rejects back faces.
        ink.vertex(a.high,BLADE,u,a.v,color,opacity);
        ink.vertex(d.high,BLADE,u,d.v,color,opacity);
        ink.vertex(c.high,BLADE,v,c.v,color,opacity);
        ink.vertex(b.high,BLADE,v,b.v,color,opacity);
        ink.vertex(a.low,BLADE,u,a.v,color,opacity);
        ink.vertex(b.low,BLADE,v,b.v,color,opacity);
        ink.vertex(c.low,BLADE,v,c.v,color,opacity);
        ink.vertex(d.low,BLADE,u,d.v,color,opacity);
    }

    static void draw(ReaperLight ink,Vec3 center,Vec3 f,double r,double bank,
                     int tint,double opacity,double age,boolean wide,boolean distant) {
        draw(ink,center,f,r,bank,tint,opacity,age,wide,distant,false);
    }

    private static void draw(ReaperLight ink,Vec3 center,Vec3 f,double r,double bank,
                             int tint,double opacity,double age,boolean wide,boolean distant,boolean wave) {
        if (opacity<.006 || r<.012 || f.lengthSqr()<.5) return;
        Vec3 across=f.horizontalDistanceSqr()<1e-6 ? EAST : new Vec3(f.z,0,-f.x).normalize();
        Vec3 span=across.scale(cos(bank)).add(f.cross(across).scale(sin(bank)));
        Vec3 normal=f.cross(span);
        if (wave) {
            // Flatten in blade space, keeping the point of contact fixed. The mirrored finisher
            // and the 8 x 5 bell sweep share the mesh but retain their own reach and silhouette.
            f=f.scale(.54);
            span=span.scale(1.16);
            normal=normal.scale(.57);
        }
        int middle=distant?20:40, forkSteps=distant?12:24;
        Section[] body=new Section[middle+1];
        for (int i=0;i<=middle;i++) {
            body[i]=at(center,f,span,normal,r,SPLIT*(2.*i/middle-1),age,wide);
        }
        // The wake follows the back of the blade. It fades before the forks and never fills the entire arc.
        int steps=middle+2*forkSteps;
        Section prev=null;
        for (int i=0;i<=steps;i++) {
            double t=2.*i/steps-1;
            var now=at(center,f,span,normal,r,t,age,wide);
            if (i>0) {
                double mid=abs(t-1./steps);
                double a=opacity*(1-smoothstep(.34,.72,mid));
                ink.strip(prev.root,now.root,now.tail,prev.tail,wide?AFTER:WAKE,prev.u,now.u,tint,a);
                ink.strip(prev.lip,now.lip,now.halo,prev.halo,HALO,prev.u,now.u,tint,
                        opacity*(1-smoothstep(.79,1,mid)));
            }
            prev=now;
        }

        // Share complete sections in the body. Beyond each split, cut five separate blades,
        // closing the exposed sides and shrinking width and thickness together at every tip.
        for (int j=0;j<LENGTH.length;j++) {
            Rib lo=null, hi=null;
            double u=0;
            for (int i=-forkSteps;i<=middle+forkSteps;i++) {
                int offset=max(-i,i-middle);
                double fork=max(0,offset)/(double)forkSteps;
                double t=copySign(SPLIT+(LENGTH[j]-SPLIT)*fork,i);
                Section s=offset>0 ? at(center,f,span,normal,r,t,age,wide) : body[i];
                double cut=pow(fork,1.45);
                double end=BEVEL[j]+(BEVEL[j+1]-BEVEL[j])*POINT[j];
                double low=BEVEL[j]+cut*(end-BEVEL[j]);
                double high=BEVEL[j+1]+cut*(end-BEVEL[j+1]);
                Vec3 n=normal.scale(1-cut*cut);
                var inner=s.rib(n,low);
                var outer=s.rib(n,high);
                if (lo!=null) {
                    skin(ink,lo,inner,outer,hi,u,s.u,tint,opacity);
                    boolean open=i<=0 || i>middle;
                    if (j==0 || open)
                        ink.strip(inner.low,lo.low,lo.high,inner.high,j==0?CUT:FACET,s.u,u,tint,opacity);
                    if (j==LENGTH.length-1 || open)
                        ink.strip(hi.low,outer.low,outer.high,hi.high,j==LENGTH.length-1?CUT:FACET,u,s.u,tint,opacity);
                }
                lo=inner;
                hi=outer;
                u=s.u;
            }
        }
    }

    private static double smoothstep(double a,double b,double t) {
        double x=clamp((t-a)/(b-a),0,1);
        return x*x*(3-2*x);
    }
}
