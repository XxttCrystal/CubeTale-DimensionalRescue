package com.xxttcrystal.cube_tale_dimensional_rescue.client.styx;

import java.util.LinkedHashMap;
import com.xxttcrystal.cube_tale_dimensional_rescue.white.WhiteBlade;
import net.minecraft.world.entity.Entity;
import net.neoforged.neoforge.event.entity.EntityLeaveLevelEvent;
import org.joml.Matrix4f;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.tick.EntityTickEvent;
import com.xxttcrystal.cube_tale_dimensional_rescue.mixin.styx.ArrowState;

/** A short history of the real arrow nock, sampled independently of the frame rate. */
final class FlightTrail {
    // The same dimensions on both sides of impact keep the silhouette from shrinking.
    static final float SCALE=.045f, SPAN=.120f, PIVOT=19f;
    static final float GIANT_NOCK=8.03f;
    static Matrix4f dragon(Matrix4f matrix, float reveal) {
        return matrix.scale(reveal).translate(-GIANT_NOCK,0,0).scale(5*SCALE,5*SPAN,5*SPAN);
    }
    private static final LinkedHashMap<Integer, FlightTrail> PATHS = new LinkedHashMap<>();
    private final Vec3[] knots;
    private final boolean dragon;
    private int count;
    private Vec3 origin;
    private long last, stopped = -1;
    private Vec3 direction = Vec3.ZERO;

    private FlightTrail(boolean dragon) { this.dragon=dragon; knots=new Vec3[dragon?23:16]; }

    static boolean flying(AbstractArrow a){
        return !((ArrowState)a).styx$embedded()&&!a.onGround()&&a.getDeltaMovement().lengthSqr()>.00001;
    }
    // LevelRenderer interpolates xOld/yOld/zOld. The simulation's xo/yo/zo can
    // refer to a different position immediately after the spawn packet.
    static Vec3 centerAt(AbstractArrow a,float partial){
        return new Vec3(Mth.lerp(partial,a.xOld,a.getX()),Mth.lerp(partial,a.yOld,a.getY()),
                        Mth.lerp(partial,a.zOld,a.getZ()));
    }
    static float launchScale(AbstractArrow a,float partial){
        var camera=Minecraft.getInstance().gameRenderer.getMainCamera();
        if(camera.isDetached()||camera.getEntity()==null||a.getOwner()!=camera.getEntity()
                ||((ArrowState)a).styx$embedded()||a.onGround())return 1f;
        // Clear the entire rear glow (36.5 model units) before revealing the nock.
        // Use distance, not time, so weak shots and delayed packets are safe too.
        double d=centerAt(a,partial).distanceTo(camera.getPosition());
        float f=Mth.clamp((float)((d-1.8)/2.6),0f,1f);
        return f*f*(3f-2f*f);
    }

    static void tick(EntityTickEvent.Post event) {
        Entity e = event.getEntity();
        if (!e.level().isClientSide()) return;
        boolean dragon = e instanceof WhiteBlade blade && blade.phase()==WhiteBlade.Phase.ARROW;
        if (!dragon && (!(e instanceof AbstractArrow a) || !Styx.classify(a))) return;
        long now=e.level().getGameTime();
        FlightTrail path=PATHS.get(e.getId());
        if(e.isRemoved() || (e instanceof AbstractArrow a && !flying(a))) {
            if (path!=null && path.stopped<0) {
                path.stopped=now;
                if(!dragon && path.count>0)
                    path.knots[0]=e.position().subtract(path.direction.scale(path.offset()));
            }
            return;
        }
        if(path==null || path.stopped>=0){
            if(PATHS.size()>=96)PATHS.pollFirstEntry();
            path=new FlightTrail(dragon);
            PATHS.put(e.getId(),path);
        }
        path.last=now;
        path.direction=e.getDeltaMovement().normalize();
        if (dragon && path.origin==null) path.origin=new Vec3(e.xOld,e.yOld,e.zOld);
        if (dragon && path.origin.distanceTo(e.position())<GIANT_NOCK+1.35) return;
        Vec3 tip=e.position().subtract(path.direction.scale(path.offset()));
        if(path.count>0 && tip.distanceToSqr(path.knots[0])>144)path.count=0;
        path.count=Math.min(path.count+1,path.knots.length);
        System.arraycopy(path.knots,0,path.knots,1,path.count-1);
        path.knots[0]=tip;
    }

    // The tip follows the server shot. Grow the shaft out from the bow during the first few metres.
    static float reveal(WhiteBlade blade, float partial) {
        var path = PATHS.get(blade.getId());
        Vec3 start = path != null ? path.origin : null;
        if (start==null) start=blade.getOwner()!=null ? blade.getOwner().getEyePosition(partial) : blade.position();
        double distance = blade.getPosition(partial).distanceTo(start);
        return Mth.clamp((float)((distance-1.35) / GIANT_NOCK),0,1);
    }

    static void leave(EntityLeaveLevelEvent event) {
        if (!event.getLevel().isClientSide()) return;
        FlightTrail path=PATHS.get(event.getEntity().getId());
        if(path!=null && path.stopped<0)path.stopped=event.getLevel().getGameTime();
    }

    static void stop(int id, Vec3 point, Vec3 direction, long time){
        FlightTrail path=PATHS.get(id);
        if(path==null || !path.dragon)return;
        path.stopped=time;
        path.direction=direction;
        if(path.count==0)path.count=1;
        path.knots[0]=point.subtract(direction.scale(path.offset()));
    }

    static void clear(){PATHS.clear();}

    static void expire(long now) {
        PATHS.values().removeIf(path -> now<path.last || now-path.last>16
                || (path.stopped>=0 && now-path.stopped>=path.duration()));
    }

    static float glow(AbstractArrow arrow,float partial) {
        FlightTrail path=PATHS.get(arrow.getId());
        if(path==null)return flying(arrow)?1:0;
        return path.factor(arrow.level().getGameTime(),partial);
    }

    private double offset(){return dragon?GIANT_NOCK:PIVOT*SCALE;}
    private int duration(){return dragon?15:12;}
    private float factor(long now,float partial){
        return stopped<0 ? 1 : 1-DragonPose.ease((now-stopped+partial)/duration());
    }

    static void draw(Matrix4f world, MultiBufferSource buffers, Vec3 eye, long tick, float partial) {
        if(PATHS.isEmpty())return;
        RuneMesh mesh=new RuneMesh(world,buffers);
        PATHS.forEach((id, path) -> {
            if(path.count==0 || path.knots[0].distanceToSqr(eye)>100*100)return;
            Entity live=Minecraft.getInstance().level.getEntity(id);
            float fade=path.factor(tick,partial);
            if(fade<=0)return;
            Vec3 start=path.knots[0];
            if(live instanceof AbstractArrow arrow) {
                // Vanilla can advance another full segment on the embedding tick. Follow
                // the interpolated nock even while the historical knots are fading.
                start=centerAt(arrow,partial).subtract(path.direction.scale(path.offset()));
            } else if(live!=null && path.stopped<0) {
                start=live.getPosition(partial).subtract(path.direction.scale(path.offset()));
            }
            if (live instanceof net.minecraft.world.entity.projectile.Projectile p && p.getOwner()==Minecraft.getInstance().gameRenderer.getMainCamera().getEntity()
                    && live.getPosition(partial).distanceToSqr(eye)<Math.pow(path.offset()+1.45,2))return;
            if(!path.dragon && live==null && path.stopped>=0 && start.distanceToSqr(eye)>3) {
                Vec3 p=start.subtract(eye),d=path.direction;
                var m=new Matrix4f(world).translate((float)p.x,(float)p.y,(float)p.z)
                        .rotateY((float)-Math.atan2(d.z,d.x)).rotateZ((float)Math.atan2(d.y,d.horizontalDistance()))
                        .scale(SCALE,SPAN,SPAN);
                new RuneMesh(m,buffers).braid((tick%80)+partial,fade,false,1.18*fade);
            }
            if(path.count>1)path.render(mesh,start,eye,tick,partial,fade);
        });
    }

    private void render(RuneMesh mesh,Vec3 start,Vec3 eye,long tick,float partial,float fade) {
        Vec3 axis=direction;
        if(axis.lengthSqr()<.5)return;
        Vec3 side=axis.cross(Math.abs(axis.y)>.95 ? new Vec3(1,0,0) : new Vec3(0,1,0)).normalize();
        Vec3 up=side.cross(axis).normalize();
        double radius=(dragon?.86:.155)*fade;
        double phase=((tick%80)+partial)*RuneMesh.TAU/20;
        int steps=dragon?10:9, strands=dragon?3:2;
        Vec3[] prev=new Vec3[strands];
        double travelled=0;
        Vec3 from=start;
        for(int i=1;i<count;i++){
            Vec3 to=knots[i].lerp(knots[i-1],stopped<0 ? partial : 0);
            double length=from.distanceTo(to);
            if(length>15 || from.distanceToSqr(eye)<1.65 || to.distanceToSqr(eye)<1.65)break;
            if(length<.001)continue;
            for(int sub=0;sub<=steps;sub++){
                double u=(double)sub/steps, life=(i-1+u)/(count-1);
                double angle=phase+(travelled+length*u)*(dragon?.78:1.54);
                Vec3 center=start.lerp(from.lerp(to,u),fade);
                double r=radius*(.72+.68*Math.sin(life*Math.PI))*(1-life*.55)*Math.min(1,(travelled+length*u)*1.45);
                double alpha=fade*(1-life*life);
                for(int j=0;j<strands;j++){
                    double h=angle+RuneMesh.TAU*j/strands;
                    Vec3 knot=center.add(side.scale(r*Math.cos(h))).add(up.scale(r*Math.sin(h)));
                    if(prev[j]!=null && sub!=0) {
                        int tint=j==0 ? RuneMesh.ICE : j==1 ? RuneMesh.BLUE : RuneMesh.GOLD;
                        double width=(dragon?.064:.024)*(1-life*.65);
                        line(mesh,prev[j],knot,eye,width*2.7,RuneMesh.ink(tint,alpha*.22));
                        line(mesh,prev[j],knot,eye,width,RuneMesh.ink(tint,alpha*.94));
                    }
                    prev[j]=knot;
                }
            }
            travelled+=length;
            from=to;
        }
    }

    static void line(RuneMesh mesh, Vec3 a, Vec3 b, Vec3 eye, double width, int color) {
        Vec3 normal=b.subtract(a).cross(a.subtract(eye)).normalize().scale(width);
        Vec3 near=a.subtract(eye), far=b.subtract(eye);
        Vec3 p=near.add(normal), q=near.subtract(normal), r=far.subtract(normal), s=far.add(normal);
        mesh.point(p.x,p.y,p.z,color);
        mesh.point(q.x,q.y,q.z,color);
        mesh.point(r.x,r.y,r.z,color);
        mesh.point(s.x,s.y,s.z,color);
    }
}
