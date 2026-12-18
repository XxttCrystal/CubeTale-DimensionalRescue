package com.xxttcrystal.cube_tale_dimensional_rescue.client.styx;

import com.xxttcrystal.cube_tale_dimensional_rescue.white.*;
import com.xxttcrystal.cube_tale_magic_lib.api.effect.CameraShake;
import com.xxttcrystal.cube_tale_magic_lib.api.spell.SpellTarget;
import com.xxttcrystal.cube_tale_magic_lib.client.effect.CameraShakeRenderer;
import com.xxttcrystal.cube_tale_magic_lib.client.spell.ClientSpellState;
import java.util.ArrayDeque;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.ParticleStatus;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.*;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;
import org.joml.Matrix4f;
import static com.xxttcrystal.cube_tale_dimensional_rescue.client.styx.RuneMesh.*;

/** Visual lifetimes are independent of the projectile lifetime, especially after a wall hit. */
public final class WhiteScenes {
    private static final Minecraft MC = Minecraft.getInstance();
    private static final CameraShake KICK = new CameraShake(5.4, .84f, 1.3f, .57f,
            List.of(new CameraShake.Key(0,.7f),new CameraShake.Key(1,1),new CameraShake.Key(4,.38f),new CameraShake.Key(9,0)));
    private static final DustColorTransitionOptions PETAL = new DustColorTransitionOptions(
            Vec3.fromRGB24(0xffdee6).toVector3f(),Vec3.fromRGB24(0xd3eee3).toVector3f(),.72f);
    private static final ArrayDeque<Scene> ACTIVE = new ArrayDeque<>();
    private static ClientLevel level;
    private static int particles;
    private static long lastTick = -1;

    private WhiteScenes() {}

    private record Scene(WhiteFx fx, long start, int duration) {}
    private static void world() {
        if (level == MC.level) return;
        ACTIVE.clear();
        FlightTrail.clear();
        lastTick = -1;
        level = MC.level;
    }

    public static void add(WhiteFx fx) {
        world();
        if (level == null || MC.player == null) return;
        long now = level.getGameTime();
        Entity actor = level.getEntity(fx.actor());
        if (fx.kind()==WhiteFx.Kind.VANISH)
            ACTIVE.removeIf(s -> s.fx.actor()==fx.actor() && s.fx.kind()==WhiteFx.Kind.NIGHT);
        if (WhitePassives.hidden(MC.player,actor)) return;
        int duration = switch (fx.kind()) {
            case LAUNCH -> 10;
            case WALL -> 28;
            case SEAL -> 40;
            case NIGHT -> 100;
            case VANISH, PIERCE -> 6;
            case RECALL, BLOOM, FALL -> 4;
            case REVEAL -> 2;
            default -> 3;
        };
        if (fx.kind()==WhiteFx.Kind.WALL) FlightTrail.stop(fx.actor(),fx.at(),fx.direction(),now);
        if (fx.kind()==WhiteFx.Kind.SIP || fx.kind()==WhiteFx.Kind.NIGHT)
            ACTIVE.removeIf(s -> s.fx.actor()==fx.actor() && s.fx.kind()==fx.kind());
        if (ACTIVE.size()>=96) ACTIVE.removeFirst();
        ACTIVE.addLast(new Scene(fx, now, duration));
        if(actor instanceof net.minecraft.world.entity.player.Player p) VeilParticles.from(p,()->burst(fx));
        else burst(fx);
    }

    private static void burst(WhiteFx fx) {
        Vec3 at=fx.at();
        switch (fx.kind()) {
            case LEAP, SLIP -> spray(ParticleTypes.POOF, at.add(0,.08,0),2,.18);
            case RECALL -> spray(ParticleTypes.ENCHANT,at.add(0,.8,0),2,.45);
            case NIGHT -> spray(ParticleTypes.SQUID_INK,at.add(0,.48,0),2,.16);
            case VANISH -> spray(ParticleTypes.SMOKE,at.add(0,.83,0),2,.18);
            case BLOOM -> spray(PETAL,at.add(0,1.6,0),1,.25);
            case LAUNCH -> spray(ParticleTypes.ELECTRIC_SPARK,at.add(fx.direction().scale(1.7)),2,.32);
            case WALL -> spray(ParticleTypes.CRIT,at.subtract(fx.direction().scale(.16)),3,.32);
            case SEAL -> spray(ParticleTypes.ENCHANTED_HIT,at.add(0,.9,0),4,.28);
            case CUT, FALL -> spray(ParticleTypes.CRIT,at,fx.kind()==WhiteFx.Kind.FALL ? 2 : 1,.1);
            default -> {}
        }
    }

    private static void spray(ParticleOptions type,Vec3 at,int count,double radius) {
        if (MC.options.particles().get()==ParticleStatus.MINIMAL || MC.gameRenderer.getMainCamera().getPosition()
                .distanceToSqr(at)>24*24) return;
        for (int i=0;i<count && particles<12;i++,particles++) {
            Vec3 v=Vec3.ZERO.offsetRandom(level.random,(float)(2*radius));
            Vec3 p=at.add(v);
            if(type==ParticleTypes.ENCHANT) level.addParticle(type,at.x,at.y,at.z,v.x,v.y-1,v.z);
            else level.addParticle(type,p.x,p.y,p.z,v.x*.12,type==PETAL?-.06:.024,v.z*.12);
        }
    }

    static void tick(ClientTickEvent.Post event) {
        world();
        if(level==null || lastTick==level.getGameTime())return;
        lastTick=level.getGameTime();
        particles=0;
        FlightTrail.expire(lastTick);
        ACTIVE.removeIf(s -> lastTick<s.start || lastTick-s.start>=s.duration);
        for(Scene s : ACTIVE) {
            if(s.fx.kind()!=WhiteFx.Kind.WALL)continue;
            long age=lastTick-s.start;
            if(age>=16) {
                Vec3 at=s.fx.at().subtract(s.fx.direction().scale(8.1*(27-age)/11.0));
                spray(ParticleTypes.ASH,at,2,.31);
                spray(ParticleTypes.SMOKE,at,1,.19);
            }
        }
        for(var p:level.players()){
            if (!p.isAlive() || WhitePassives.hidden(MC.player,p))continue;
            if(DragonPose.active(p)){
                int age=(int)DragonPose.age(p,0);
                if(age==50)VeilParticles.from(p,()->spray(ParticleTypes.ELECTRIC_SPARK,p.getEyePosition().add(p.getLookAngle().scale(2)),2,.3));
                if(age%9==0){
                    double angle=turn(age,true);
                    VeilParticles.from(p,()->spray(ParticleTypes.ENCHANT,p.position().add(Math.cos(angle)*1.46,.08,Math.sin(angle)*1.46),1,.32));
                }
            } else if(Styx.marked(p.getUseItem()) && p.getTicksUsingItem()>=20 && p.tickCount%10==0) {
                VeilParticles.from(p,()->spray(ParticleTypes.ENCHANT,p.getEyePosition().add(p.getLookAngle().scale(1.45)),1,.24));
            }
        }
    }

    static void shake(ViewportEvent.ComputeCameraAngles event) {
        if(level==null || level!=MC.level || MC.player==null || ACTIVE.isEmpty())return;
        double best=0, elapsed=0;
        int seed=0;
        for(Scene s:ACTIVE) if(s.fx.kind()==WhiteFx.Kind.LAUNCH) {
            double age=level.getGameTime()-s.start+event.getPartialTick();
            double amount=(s.fx.full()?1:.66)*Math.max(0,1-MC.player.getEyePosition().distanceTo(s.fx.at())/22);
            if(age<9 && amount*(1-age/9)>best*(1-elapsed/9)){
                best=amount; elapsed=age; seed=(int)s.start*397+s.fx.actor();
            }
        }
        if(best>0) CameraShakeRenderer.apply(event,KICK.sample(elapsed,seed,best*MC.options.screenEffectScale().get()));
    }

    private static Matrix4f at(Matrix4f view,Vec3 eye,Vec3 p) {
        return new Matrix4f(view).translate((float)(p.x-eye.x),(float)(p.y-eye.y),(float)(p.z-eye.z));
    }

    static void draw(RenderLevelStageEvent event) {
        if(event.getStage()!=RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS || level==null || level!=MC.level)return;
        var buffers=MC.renderBuffers().bufferSource();
        Matrix4f view=event.getPoseStack().last().pose();
        Vec3 eye=event.getCamera().getPosition();
        float part=event.getPartialTick().getGameTimeDeltaPartialTick(false);
        long now=level.getGameTime();
        for(var p:level.players()) {
            if(!p.isAlive() || p.distanceToSqr(eye)>64*64 || WhitePassives.hidden(MC.player,p))continue;
            var marker=ClientSpellState.marker(p).orElse(null);
            if(marker==null)continue;
            float age=(float)marker.progressAt(now,part);
            if(marker.spell()==WhiteMage.ARROW.get()) {
                // Separate axial offsets avoid fighting the floor and each other.
                Vec3 foot=p.getPosition(part).add(0,.04,0);
                float raise=DragonPose.ease(age/12);
                var floor=at(view,eye,foot).rotateZ(Mth.HALF_PI);
                new RuneMesh(floor,buffers).seal(0,.036,(1.33+.006*age)*raise,age,.88*raise,true,true);
            } else if(marker.spell()==WhiteMage.SWORDS.get() && marker.target() instanceof SpellTarget.EntityTarget lock) {
                Entity victim=lock.resolve(level);
                if(victim!=null && victim.isAlive() && !WhitePassives.hidden(MC.player,victim))
                    corners(at(view,eye,victim.getPosition(part)),buffers,1.14-.55*DragonPose.ease(age/Math.max(1,marker.chantLength())),.74);
            }
        }
        for(Scene scene:ACTIVE){
            WhiteFx f=scene.fx;
            float age=now-scene.start+part;
            double life=age/scene.duration;
            if(life<0 || life>=1 || eye.distanceToSqr(f.at())>100*100)continue;
            Entity actor=level.getEntity(f.actor());
            if (WhitePassives.hidden(MC.player,actor))continue;
            Vec3 place=f.at();
            if(f.kind()==WhiteFx.Kind.NIGHT || f.kind()==WhiteFx.Kind.SEAL || f.kind()==WhiteFx.Kind.REVEAL) {
                if(actor==null || !actor.isAlive())continue;
                place=actor.getPosition(part);
            }
            Matrix4f local=at(view,eye,place);
            switch(f.kind()) {
                case LAUNCH, WALL, PIERCE -> shock(local,buffers,age,f);
                case SEAL -> corners(local,buffers,.57,.76*(1-life*life));
                case CUT -> {}
                case LEAP, SLIP -> {
                    RuneMesh mesh=new RuneMesh(local.rotateZ(Mth.HALF_PI),buffers);
                    for(int i=0;i<2;i++)mesh.arc(.08,.42+life*.43,.033,i*Math.PI+life*.4,1.08,ink(ICE,1-life));
                }
                case FALL -> new RuneMesh(local,buffers).arc(0,.18,.035,2.6,1.2,ink(WHITE,1-life));
                case RECALL -> {
                    RuneMesh mesh=new RuneMesh(local.translate(0,.87f,0).rotateZ(Mth.HALF_PI),buffers);
                    for(int i=0;i<2;i++)mesh.arc(0,.62-.45*life,.024,i*Math.PI+life,1.08,ink(ICE,1-life));
                }
                case SIP -> {
                    Vec3 point=MC.player.getEyePosition(part).add(MC.player.getViewVector(part).scale(.82)).add(0,-.2,0);
                    var ring=new RuneMesh(at(view,eye,point).rotateZ(Mth.HALF_PI),buffers);
                    ring.arc(0,.28,.018,life*3,.8,ink(ICE,1-life));
                }
                case NIGHT, VANISH, REVEAL -> {
                    boolean linger=f.kind()==WhiteFx.Kind.NIGHT;
                    if(linger && actor==event.getCamera().getEntity() && !event.getCamera().isDetached())continue;
                    double r=linger?.46: .52-.39*life;
                    double alpha=(1-life)*(linger && age>5?.34:.86);
                    RuneMesh mesh=new RuneMesh(local.rotateZ(Mth.HALF_PI),buffers);
                    for(int side=0;side<2;side++)for(int i=0;i<10;i++){
                        double h=i*.11;
                        mesh.arc(.59+.83*h,r-.12*h,.065,side*Math.PI+h+age*.038,1-h*.5,ink(i==9?ICE:0x6A5598,alpha*(1-h*.35)));
                    }
                }
                case BLOOM -> {
                    RuneMesh mesh=new RuneMesh(local.translate(0,(float)(1.73-.65*life),0).rotateY(age*.57f),buffers);
                    int petal=ink(0xFFE5EF,.91*(1-life));
                    mesh.point(0,-.085,0,petal); mesh.point(.044,0,0,petal);
                    mesh.point(0,.085,0,petal); mesh.point(-.044,0,0,petal);
                }
            }
        }
        FlightTrail.draw(view,buffers,eye,now,part);
        buffers.endBatch(LIGHT);
        buffers.endBatch(LETTERS);
    }

    private static void corners(Matrix4f position,MultiBufferSource buffers,double r,double opacity){
        RuneMesh mesh=new RuneMesh(position,buffers);
        for(int i=-1;i<=1;i+=2) for(int j=-1;j<=1;j+=2) {
            int c=ink(0xC3B0ED,opacity);
            mesh.point(i*r,.045,j*r,c); mesh.point(i*(r-.32),.045,j*r,c);
            mesh.point(i*(r-.32),.045,j*(r-.038),c); mesh.point(i*(r-.038),.045,j*(r-.038),c);
            mesh.point(i*r,.045,j*r,c); mesh.point(i*r,.045,j*(r-.32),c);
            mesh.point(i*(r-.038),.045,j*(r-.32),c); mesh.point(i*(r-.038),.045,j*(r-.038),c);
        }
    }

    private static void shock(Matrix4f position,MultiBufferSource buffers,float age,WhiteFx fx){
        Vec3 d=fx.direction();
        position.rotateY((float)-Math.atan2(d.z,d.x)).rotateZ((float)Math.atan2(d.y,d.horizontalDistance()));
        boolean wall=fx.kind()==WhiteFx.Kind.WALL, muzzle=fx.kind()==WhiteFx.Kind.LAUNCH;
        if(wall && Stage.get()!=null) {
            // The server projectile is gone. Anchor its tip inside the contacted plane,
            // leaving the full shaft on the approach side until the ash front reaches it.
            float ash=Mth.clamp((age-16)/12,0,1);
            var shaft=FlightTrail.dragon(new Matrix4f(position),1);
            int light=net.minecraft.client.renderer.LevelRenderer.getLightColor(level,BlockPos.containing(fx.at().subtract(d)));
            Stage.get().arrow(shaft,buffers,light,age,true,1-DragonPose.ease(age/15),ash);
            if(ash>0) {
                // Short flecks lift off the burn front. They don't leave another projectile behind.
                RuneMesh cinders = new RuneMesh(position,buffers);
                for (int i=0; i<16; i++) {
                    double a=i*2.4, f=(i*.618+age*.16)%1;
                    double x=-FlightTrail.GIANT_NOCK+(ash-f*.18)*8.55;
                    double y=Math.cos(a)*(.22+.27*f)+f*f*.81, z=Math.sin(a)*(.25+.44*f);
                    double w=(1-f)*.093;
                    int color=ink(i%4==0 ? GOLD : i%3==0 ? ICE : 0x868A97, .95-f*.8);
                    cinders.point(x-w,y,z,color); cinders.point(x,y+w,z+w,color);
                    cinders.point(x+w,y,z,color); cinders.point(x,y-w,z-w,color);
                }
            }
        }
        float k=age/(wall?10:muzzle?9:6);
        if(k>=1)return;
        double radius=(.18+(1-(1-k)*(1-k))*(wall?3.75:muzzle?2.75:1.48))*(fx.full()?1:.78);
        double x=wall?-.18:muzzle?1.6+k*2.3:0;
        var mesh=new RuneMesh(position,buffers);
        mesh.arc(x,radius,.17*(1-k),0,TAU,ink(BLUE,.34*(1-k)));
        mesh.arc(x,radius,.046,0,TAU,ink(WHITE,.95*(1-k)));
        for(int i=0;i<6;i++)
            mesh.arc(x-.09,radius*.83,.034,i*TAU/6+k,.66,ink(i%3==0 && fx.full()?GOLD:ICE,.87*(1-k)));
    }
}
