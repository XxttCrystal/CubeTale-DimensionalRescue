package com.xxttcrystal.cube_tale_dimensional_rescue.client;

import com.xxttcrystal.cube_tale_dimensional_rescue.DimensionalRescue;
import com.xxttcrystal.cube_tale_dimensional_rescue.fun.Crossing;
import com.xxttcrystal.cube_tale_dimensional_rescue.fun.DeathKnell;
import com.xxttcrystal.cube_tale_dimensional_rescue.fun.Fun10156;
import net.minecraft.world.entity.player.Player;
import com.xxttcrystal.cube_tale_dimensional_rescue.fun.ReaperCue;
import com.xxttcrystal.cube_tale_dimensional_rescue.fun.ReaperCue.Kind;
import com.xxttcrystal.cube_tale_dimensional_rescue.client.ice.FrostPrism;
import com.xxttcrystal.cube_tale_dimensional_rescue.client.ice.FrostSprites;
import com.xxttcrystal.cube_tale_dimensional_rescue.fun.ReaperSkills;
import com.xxttcrystal.cube_tale_magic_lib.client.spell.ClientSpellState;
import java.util.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

import static com.xxttcrystal.cube_tale_dimensional_rescue.client.ReaperLight.*;
import static java.lang.Math.*;

/** Depth-tested gestures and a bounded, client-side particle system. All timing is in game ticks. */
@EventBusSubscriber(modid=DimensionalRescue.MOD_ID,value=Dist.CLIENT)
public final class ReaperScene {
    private static final int ICE=0xE8FFFF, JADE=0x44F7CB, VIOLET=0x9950FC,
            LILAC=0xD3A0FF, GOLD=0xFFBD50, PALE=0xFFF3AF,
            DUSK=0x9172E3, MOON=0xD8C4FF, TWILIGHT=0x6374BB, IRIS=0xB98DE6;
    private static final Vec3 UP=new Vec3(0,1,0), EAST=new Vec3(1,0,0);
    private record Mark(ReaperCue cue,long born,int life,ReaperSwing swing) {}
    private record Key(int actor, Kind kind) {}
    private record Spark(Vec3 at,Vec3 velocity,int color,double size,double gravity,long born,int life) {}
    private static final Deque<Mark> marks = new ArrayDeque<>();
    private static final Map<Key,Mark> sustained = new LinkedHashMap<>();
    private static final Deque<Spark> embers = new ArrayDeque<>();
    private static final Random random=new Random();
    private static final ReaperParticles particles=new ReaperParticles();
    private static ClientLevel level;
    private static long lastStep=Long.MIN_VALUE;

    private static void world() {
        var next=Minecraft.getInstance().level;
        if (next==level) return;
        level=next;
        marks.clear();
        sustained.clear();
        embers.clear();
        particles.clear();
        lastStep=Long.MIN_VALUE;
    }

    public static void accept(ReaperCue cue) {
        world();
        if (level==null || !cue.world().equals(level.dimension().location())) return;
        if (cue.kind()==Kind.MELEE) {
            if (level.getEntity(cue.owner()) instanceof Player p)
                EclipseSwing.begin(p);
            return;
        }
        if (cue.kind()==Kind.SLASH && level.getEntity(cue.owner()) instanceof Player caster)
            EclipseSwing.begin(caster);
        long now=level.getGameTime();
        particles.begin(now);
        particles.cue(cue);
        int lifetime=switch(cue.kind()) {
            case MIRROR, GHOST, SOUL, FIELD -> 10;
            case LAST -> 35;
            case OPEN, SAVE -> 24;
            case IMPACT, LOCK, SHATTER -> 10;
            case HIT -> 7;
            case FADE -> 13;
            case REAP -> ReaperSwing.LIFE;
            case SLASH, EXECUTE -> 14;
            case CHANT -> 80;
            default -> 18;
        };
        var mark=new Mark(cue,now,lifetime,null);
        switch(cue.kind()) {
            case MIRROR, GHOST, SOUL, FIELD -> {
                var key=new Key(cue.owner(),cue.kind());
                if (sustained.size()>=128 && !sustained.containsKey(key))
                    sustained.remove(sustained.keySet().iterator().next());
                sustained.put(key,mark);
                if (cue.kind()==Kind.GHOST) {
                    emit(cue.to(),0x376477,5,.055,.067,-.002,15);
                    emit(cue.to().add(0,1.08,0),0x79BAAF,3,.051,.042,-.001,14);
                }
                return;
            }
            case CROSS, CHANT -> marks.removeIf(m->m.cue.kind()==Kind.CHANT && m.cue.owner()==cue.owner());
            case RECALL -> sustained.remove(new Key(cue.owner(),Kind.GHOST));
            case BREAK -> sustained.remove(new Key(cue.owner(),Kind.SOUL));
            case REAP -> {
                // Reflection sends each endpoint separately. Either packet defines the whole
                // reflection, so both edges can share a clock even when the packets straddle a tick.
                for (var m:marks) {
                    if (m.swing!=null && m.cue.owner()==cue.owner() && m.cue.to().equals(cue.to())) return;
                }
                var mirror=sustained.remove(new Key(cue.owner(),Kind.MIRROR));
                int id=mirror==null ? -1 : mirror.cue.subject();
                mark=new Mark(cue,now,lifetime,ReaperSwing.capture(level,cue,id));
            }
            default -> {}
        }
        if (marks.size()>=144) marks.removeFirst();
        marks.addLast(mark);
        // The flash and its sparks belong to the crossing, not to either launch.
        if (cue.kind()==Kind.REAP || cue.kind()==Kind.CHANT) return;
        if (cue.kind()==Kind.RELEASE && cue.subject()==0) return;
        if (cue.kind()==Kind.HIT) {
            if (cue.subject()!=1) emit(cue.from(),cue.subject()==0 ? JADE : IRIS,8,.118,.103,.012,10);
            return;
        }
        if (cue.kind()==Kind.SHATTER || cue.kind()==Kind.FADE) {
            boolean wall=cue.kind()==Kind.SHATTER;
            emit(cue.from(),ScytheWaveMesh.color(cue.subject()),wall?12:7,wall?.097:.056,
                    wall?.14:.076,wall?.023:.003,wall?12:15);
            return;
        }
        int color=switch(cue.kind()) {
            case SAVE -> GOLD;
            case OPEN, LAST, LOCK, SLASH -> DUSK;
            case SWAP, EXECUTE -> LILAC;
            case IMPACT -> ScytheWaveMesh.color(cue.subject());
            default -> JADE;
        };
        int count=switch(cue.kind()) {
            case LOCK -> 2;
            case LAST -> 60;
            case IMPACT -> 9;
            default -> 13;
        };
        var point=switch(cue.kind()) {
            case CROSS, BACK, SWAP, RECALL, SLASH, BREAK -> cue.to();
            case IMPACT -> contact(cue);
            default -> cue.from();
        };
        boolean big=cue.kind()==Kind.LAST;
        if (cue.kind()!=Kind.SLASH && cue.kind()!=Kind.IMPACT) point=point.add(0,.6,0);
        emit(point,color,count,big?.47:.17,big?.49:.22,big?.017:.009,big?32:17);
    }

    // Collision uses an inflated target box. Keep the response on its visible surface,
    // even when the centre of a wide wave is still over a block away.
    private static Vec3 contact(ReaperCue c) {
        Vec3 toward=c.from().subtract(c.to());
        return c.to().add(toward.scale(.34/max(.34,toward.length())));
    }

    private static void emit(Vec3 at,int color,int count,double speed,double rise,double gravity,int life) {
        if (at.distanceToSqr(Minecraft.getInstance().gameRenderer.getMainCamera().getPosition())>3600) return;
        int budget=switch(Minecraft.getInstance().options.particles().get()) {
            case MINIMAL -> 4;
            case DECREASED -> 2;
            default -> 1;
        };
        for (int i=0;i<count;i+=budget) {
            var v=radial(random.nextDouble()*TAU).scale(speed*(.18+random.nextDouble()*.82))
                    .add(0,rise*(.14+.86*random.nextDouble()),0);
            if (embers.size()>=768) embers.removeFirst();
            embers.addLast(new Spark(at,v,i%5==0 ? ICE : color,.035+random.nextDouble()*.087,
                    gravity,level.getGameTime(),life-random.nextInt(max(1,life/3))));
        }
    }

    private static ClientSpellState.Marker chant(int owner) {
        var entity=level.getEntity(owner);
        if (entity==null) return null;
        return ClientSpellState.marker(entity).filter(m->m.spell()==ReaperSkills.PASSAGE.get()).orElse(null);
    }

    @SubscribeEvent public static void step(ClientTickEvent.Post event) {
        world();
        if (level==null || lastStep==level.getGameTime()) return;
        long now=lastStep=level.getGameTime();
        particles.begin(now);
        marks.removeIf(m->now-m.born>=m.life ||
                m.cue.kind()==Kind.CHANT && now-m.born>2 && chant(m.cue.owner())==null);
        sustained.values().removeIf(m->now-m.born>=m.life);
        embers.removeIf(m->now-m.born>=m.life);
        for (var m:marks) if (now>m.born) particles.after(m.cue,(int)(now-m.born));
    }

    // Entity removal may be delivered a frame after the slash. Only show one bearer.
    static boolean finishing(int mirrorId) {
        for (var m:marks) if (m.swing!=null && m.swing.mirrorId()==mirrorId) return true;
        return false;
    }

    @SubscribeEvent public static void finishingMirrors(RenderLevelStageEvent e) {
        if (e.getStage()!=RenderLevelStageEvent.Stage.AFTER_ENTITIES || marks.isEmpty()
                || level==null || level!=Minecraft.getInstance().level) return;
        var mc=Minecraft.getInstance();
        var eye=e.getCamera().getPosition();
        double now=level.getGameTime()+(double)mc.getTimer().getGameTimeDeltaPartialTick(false);
        for (var m:marks) if (m.swing!=null)
            m.swing.render(e.getPoseStack(),mc.renderBuffers().bufferSource(),eye,now-m.born);
    }

    @SubscribeEvent public static void render(RenderLevelStageEvent e) {
        if (e.getStage()!=RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS || level==null ||
                level!=Minecraft.getInstance().level || !ReaperLight.ready() ||
                marks.isEmpty() && sustained.isEmpty() && embers.isEmpty()) return;
        var mc=Minecraft.getInstance();
        var src=mc.renderBuffers().bufferSource();
        var camera=e.getCamera();
        var eye=camera.getPosition();
        var side=new Vec3(camera.getLeftVector()).reverse();
        var up=new Vec3(camera.getUpVector());
        var pose=e.getPoseStack().last().pose();
        float partial=mc.getTimer().getGameTimeDeltaPartialTick(false);
        double time=level.getGameTime()+partial;
        var pen=new ReaperLight(src.getBuffer(EFFECT),pose,eye,time);
        var links=FrostPrism.ready()?new FrostSprites(pose,eye,time):null;
        var frame=new ReaperScene(pen,links,eye,side,up,partial);
        for (var mark:sustained.values()) frame.draw(mark);
        for (var mark:marks) frame.draw(mark);
        for (var spark:embers) frame.draw(spark);
        src.endBatch(EFFECT);
        if (links!=null) links.draw(src);
    }

    private final ReaperLight pen;
    private final FrostSprites links;
    private final Vec3 eye,right,up;
    private final float partial;
    private final double time;

    private ReaperScene(ReaperLight pen,FrostSprites links,Vec3 eye,Vec3 right,Vec3 up,float partial) {
        this.pen=pen;
        this.links=links;
        this.eye=eye;
        this.right=right;
        this.up=up;
        this.partial=partial;
        this.time=level.getGameTime()+partial;
    }
    private static Vec3 radial(double a) { return new Vec3(cos(a),0,sin(a)); }
    private static Vec3 across(Vec3 d) {
        return d.horizontalDistanceSqr()<1e-6 ? EAST : new Vec3(d.z,0,-d.x).normalize();
    }
    private static double ease(double x) { return 1-pow(1-clamp(x,0,1),3); }
    private Vec3 actor(int id,Vec3 fallback) {
        var entity=level.getEntity(id);
        return entity==null ? fallback : entity.getPosition(partial);
    }

    private void draw(Spark m) {
        double age=time-m.born;
        if (age<0 || age>=m.life) return;
        double x=age/m.life;
        Vec3 at=m.at.add(m.velocity.scale(age*(1-.22*x))).add(0,-.5*m.gravity*age*age,0);
        if (at.distanceToSqr(eye)<.5 || at.distanceToSqr(eye)>3600) return;
        double r=m.size*sqrt(1-x);
        var a=right.scale(r*.43);
        var b=up.scale(r);
        pen.quad(at.add(a),at.add(b),at.subtract(a),at.subtract(b),m.color,1-x*x);
        pen.line(at,at.subtract(m.velocity.scale(1.6)).add(0,m.gravity*age,0),r*.36,m.color,.63*(1-x));
        if (m.size>.098) star(at,r*1.27,m.color,(1-x)*.89);
    }

    private void draw(Mark m) {
        var c=m.cue;
        double age=time-m.born, u=age/m.life;
        if (u<0 || u>=1) return;
        Vec3 a=c.from(), b=c.to();
        double fade=1-u*u, drift=time*.071;
        // Five, six or seven ticks between renewals. Only fade past the longest normal interval.
        double sustain=clamp((m.life-age)/2.5,0,1);
        switch(c.kind()) {
            case SAVE -> wings(actor(c.owner(),a),c.owner(),u);
            case HIT -> {
                var point=a.add(b.subtract(a).normalize().scale(.32));
                double size=(c.subject()==1 ? .34 : .68)*(.55+.45*ease(u*3));
                int tint=c.subject()==0?JADE:c.subject()==3?MOON:IRIS;
                for (int i=0;i<2;i++) {
                    var edge=right.scale(i==0 ? .82 : -.38).add(up.scale(i==0 ? .51 : .39)).scale(size);
                    pen.gleaming(point.subtract(edge),point.add(edge),.066*(1-u),tint,fade);
                }
                star(point,.22*(1-u),ICE,fade);
            }
            case RELEASE -> {
                if (c.subject()!=0) {
                    var p=actor(c.subject(),a);
                    var x=across(p.subtract(actor(c.owner(),b)));
                    glass(p.add(0,1.21,0),x,1.24,u,LILAC);
                    pulse(p,1.39,u,VIOLET);
                    return;
                }
                haunt(a,u,fade);
            }
            case EXTRACT -> {
                var center=a.add(0,.095,0);
                pulse(a,2.44,u,JADE);
                var soul=a.add(0,2.05*ease(u*2.1),0);
                for (int i=0;i<5;i++) {
                    var offset=radial(TAU*i/5+.95*u);
                    stream(center.add(offset.scale(1.82)),soul,offset.scale(.55),-.45,
                            .045,i%2==0?JADE:ICE,fade);
                }
                star(soul,.59,JADE,fade);
            }
            case GHOST -> {
                // The substitute can be outside this viewer's tracking range.
                if (level.getEntity(c.subject())!=null && a.distanceToSqr(eye)>2.25)
                    pen.plane(a.add(0,.72,0),right.scale(.68),UP.scale(.89),WRAITH,0x417477,.66*sustain);
                if (level.getEntity(c.owner()) instanceof Player caster && Fun10156.apparition(caster))
                    mantle(caster.getPosition(partial),caster,sustain);
            }
            case RECALL -> {
                Vec3 root=a.add(0,1,0), end=b.add(0,1,0);
                Vec3 side=across(end.subtract(root));
                for (int sign=-1;sign<=1;sign+=2)
                    stream(root,end,side.scale(sign*.65),1.25,.044,sign<0?LILAC:JADE,fade);
                thread(root,end,JADE,fade,ease(u*1.31),1.25);
                haunt(b,1-u,fade);
            }
            case SHATTER, FADE -> {
                boolean wall=c.kind()==Kind.SHATTER;
                Vec3 direction=b.subtract(a);
                Vec3 edge=across(direction);
                Vec3 lift=direction.cross(edge);
                int tint=ScytheWaveMesh.color(c.subject());
                double width=c.subject()==1?1.13:.54;
                for (int i=-3;i<=3;i++) {
                    double f=i/3.;
                    Vec3 origin=a.add(edge.scale(f*width)).add(lift.scale(.16*width*f));
                    Vec3 driftDir=direction.scale((wall?.42:.08)*(1-.71*abs(f)))
                            .add(edge.scale(f*(wall?.46:.18))).add(lift.scale(sin(i*3.7)*.29));
                    Vec3 end=origin.add(driftDir.scale(ease(u*1.07))).add(0,wall?.33*u-.64*u*u:.48*u,0);
                    pen.gleaming(end.subtract(driftDir.scale(.39*fade)),end,.044*fade,tint,fade);
                    if (i%2==0) star(end,.12*fade,tint,fade);
                }
            }
            case IMPACT -> {
                Vec3 p=contact(c).add(eye.subtract(b).normalize().scale(.12));
                int color=ScytheWaveMesh.color(c.subject());
                double size=c.subject()==1?.89:.63;
                star(p,.71*fade*size,color,fade);
                if (p.distanceToSqr(eye)<.75) return;
                Vec3 dir=right.add(up.scale(c.subject()==1?-.75:.75)).normalize().scale(size*ease(u*4));
                pen.gleaming(p.subtract(dir),p.add(dir),.073*fade,ICE,fade);
                for(int i=0;i<6;i++) {
                    var ray=right.scale(cos(i*2.4)).add(up.scale(sin(i*2.4))).scale(size*(.5+.22*(i%3)));
                    pen.gleaming(p.add(ray.scale(u)),p.add(ray.scale(ease(u*2))),.031*fade,color,fade);
                }
            }
            case SOUL -> {
                var soul=a.add(0,2.05,0);
                var target=actor(c.subject(),b).add(0,1.02,0);
                orbit(a,.55,1.93,drift*1.7,JADE,.71*sustain);
                star(soul,.32,JADE,.58*sustain);
                // A small halo follows the captive, separate from the ten-block pull boundary.
                var halo=soul.add(0,.4+.05*sin(time*.11),0);
                for (int i=0;i<3;i++) {
                    double phase=drift*1.6+TAU*i/3;
                    arc(halo,EAST,SOUTH,.37,phase,1.71,.028,JADE,sustain);
                    star(circle(halo,EAST,SOUTH,.37,phase),.096,ICE,sustain);
                }
                field(a,10,false,sustain);
                if (soul.distanceToSqr(target)>1.5) {
                    if (links!=null) links.chain(target,soul,((int)(243*sustain)<<24)|0x81FFEE);
                    thread(target,soul,JADE,.76*sustain,(time%19)/19,.14);
                }
            }
            case BREAK, EXECUTE -> {
                boolean snap=c.kind()==Kind.BREAK;
                if (snap) pulse(a,2.45,u,LILAC);
                var first=a.add(0,snap?2.05:1,0);
                var second=b.add(0,1,0);
                if (snap && links!=null) {
                    var split=first.lerp(second,.5).add(0,.83*u,0);
                    int tint=((int)(231*fade)<<24)|JADE;
                    links.chain(first,first.lerp(split,1-ease(u)),tint);
                    links.chain(second,second.lerp(split,1-ease(u)),tint);
                    star(split,.53,ICE,fade);
                    // The loose links at the break tumble independently of the two recoiling halves.
                    for (int i=0;i<5;i++) {
                        double spin=2.4*i+u*(i%2==0?6:-5);
                        var p=split.add(radial(2.4*i).scale((1+.28*i)*u)).add(0,1.7*u-3.6*u*u,0);
                        var v=right.scale(cos(spin)).add(up.scale(sin(spin))).scale(.26);
                        links.chain(p.subtract(v),p.add(v),tint);
                    }
                }
                thread(first,second,GOLD,fade,u,.31);
                Vec3 point=snap?second:first;
                point=point.add(eye.subtract(point).normalize().scale(.42));
                if (!snap) {
                    double f=ease(u);
                    var mote=first.lerp(second,f).add(0,.64*sin(PI*f),0);
                    star(mote,.41,PALE,fade);
                    stream(first,mote,across(second.subtract(first)).scale(.23),.31,.052,GOLD,fade);
                }
                if (point.distanceToSqr(eye)<1.5) return;
                for(int s=-1;s<=1;s+=2) {
                    var edge=right.scale(s).add(up.scale(1.4)).scale(.88*ease(3*u));
                    pen.gleaming(point.subtract(edge),point.add(edge),.103*(1-u),s>0?JADE:LILAC,fade);
                }
            }
            case CHANT -> {
                var marker=chant(c.owner());
                if (marker==null) return;
                double progress=marker.ratioAt(level.getGameTime(),partial);
                Vec3 landing=level.getEntity(c.owner()) instanceof LivingEntity caster ? Crossing.landing(caster) : b;
                // One quiet circumference. The two parts occupy complementary angles, never two radii.
                Vec3 point=landing.add(0,.13,0);
                double swept=TAU*clamp(progress,0,1);
                if (swept<TAU) arc(point,EAST,SOUTH,4,swept,TAU-swept,.094,JADE,.86);
                if (swept>0) arc(point,EAST,SOUTH,4,0,swept,.104,ICE,.95);
                star(circle(point,EAST,SOUTH,4,swept),.19,JADE,.88);
                // Inward teeth and upright notches keep the single boundary readable at grazing angles.
                for (int i=0;i<12;i++) {
                    var normal=radial(i*TAU/12);
                    var edge=point.add(normal.scale(4));
                    boolean major=i%3==0;
                    pen.line(edge,edge.subtract(normal.scale(major?.51:.24)),.05,ICE,.88);
                    pen.gleaming(edge,edge.add(0,major?.55:.25,0),.049,JADE,.94);
                }
            }
            case CROSS, BACK -> {
                double r=c.kind()==Kind.CROSS?4:1.35;
                int tint=c.kind()==Kind.CROSS?JADE:LILAC;
                var p=b.add(0,.072,0);
                arc(p,EAST,SOUTH,r*ease(2.1*u),0,TAU,.048,tint,.72*fade);
                for (int i=0;i<10;i++) {
                    var foot=p.add(radial(i*TAU/10).scale(r*ease(2.1*u)));
                    pen.gleaming(foot,foot.add(0,(.17+.18*(i%2))*fade,0),.03,tint,fade);
                }
            }
            case SWAP -> swap(a,b,u);
            case MIRROR -> {
                if (level.getEntity(c.subject())==null) return;
                mirror(actor(c.owner(),a),actor(c.subject(),b),sustain);
            }
            case REAP -> {
                double flight=ReaperSwing.bladeTime(age);
                if (flight>0 && flight<1) reap(c,flight);
            }
            case OPEN, FIELD -> {
                if (!(level.getEntity(c.owner()) instanceof Player caster) || !DeathKnell.active(caster)) return;
                var center=caster.getPosition(partial);
                if (c.kind()==Kind.FIELD) field(center,DeathKnell.RADIUS,true,sustain);
                else {
                    pulse(center,DeathKnell.RADIUS,u,DUSK);
                    bell(center.add(0,3.25,0),.88,age,fade);
                }
            }
            case LOCK -> {
                var p=actor(c.subject(),a);
                double blink=1-.68*u;
                seal(p,.65+.11*u,DUSK,drift*.51,blink*.84);
                Vec3 point=p.add(0,2.27+.16*(1-u),0);
                gem(point,right,up,.134,DUSK,.79*blink);
                pen.gleaming(point,point.add(0,.35*(1-u),0),.033,DUSK,fade);
            }
            case SLASH -> crescent(a,b,u,c.subject());
            case LAST -> last(a,age,u);
        }
    }

    private static final Vec3 SOUTH=new Vec3(0,0,1);
    private static Vec3 circle(Vec3 p,Vec3 x,Vec3 y,double r,double t) {
        return p.add(x.scale(r*cos(t))).add(y.scale(r*sin(t)));
    }

    // Draw connected strips. Each new pair of vertices is the exact end of the previous segment.
    private void arc(Vec3 p,Vec3 x,Vec3 y,double r,double start,double sweep,double width,int color,double opacity) {
        if (opacity<.005 || width<=0) return;
        int steps=clamp((int)ceil(abs(sweep)*(9+r)),6,144);
        var v=circle(p,x,y,r,start);
        var side=pen.edge(v,x.scale(-sin(start)).add(y.scale(cos(start))),width);
        for (int i=1;i<=steps;i++) {
            double theta=start+sweep*i/steps;
            var w=circle(p,x,y,r,theta);
            var edge=pen.edge(w,x.scale(-sin(theta)).add(y.scale(cos(theta))),width);
            pen.strip(v.subtract(side),w.subtract(edge),w.add(edge),v.add(side),THREAD,0,1,color,opacity);
            v=w;
            side=edge;
        }
    }

    private void annulus(Vec3 p,Vec3 x,Vec3 y,double inner,double outer,double phase,
                         int pattern,int color,double alpha) {
        if (outer<=.02 || alpha<.005) return;
        int steps=outer>4?144:64;
        Vec3 a=circle(p,x,y,inner,phase), b=circle(p,x,y,outer,phase);
        for (int i=1;i<=steps;i++) {
            double t=phase+TAU*i/steps;
            var c=circle(p,x,y,inner,t);
            var d=circle(p,x,y,outer,t);
            pen.strip(a,c,d,b,pattern,(i-1.)/steps,(double)i/steps,color,alpha);
            a=c;
            b=d;
        }
    }

    private void gem(Vec3 p,Vec3 x,Vec3 y,double radius,int color,double alpha) {
        Vec3 dx=x.scale(radius*.63), dy=y.scale(radius);
        var a=p.add(dx);
        var b=p.add(dy);
        var c=p.subtract(dx);
        var d=p.subtract(dy);
        pen.quad(a,b,c,d,color,.16*alpha);
        double w=radius*.142;
        pen.line(a,b,w,color,alpha);
        pen.line(b,c,w,color,alpha);
        pen.line(c,d,w,color,alpha);
        pen.line(d,a,w,color,alpha);
    }

    private void star(Vec3 p,double size,int color,double alpha) {
        if (p.distanceToSqr(eye)<max(.74,size*size*1.35)) return;
        pen.plane(p,right.scale(size*1.47),up.scale(size*1.74),GLINT,color,alpha);
    }

    private void pulse(Vec3 p,double radius,double u,int color) {
        Vec3 a=p.add(0,.105,0);
        double r=radius*(.09+.91*ease(u)), fade=1-u*u;
        annulus(a,EAST,SOUTH,.47*r,r,0,PULSE,color,fade);
        for(int i=0;i<8;i++) {
            Vec3 tip=a.add(radial(i*TAU/8).scale(r*.96));
            star(tip,(.1+.018*r)*fade,color,fade);
        }
    }

    private void shroud(Vec3 at,double radius,double height,double phase,int color,double alpha) {
        if (height<.01) return;
        Vec3 a=null,b=null;
        for (int i=0;i<=48;i++) {
            double t=i/48.;
            var bottom=at.add(radial(phase+TAU*t).scale(radius)).add(0,.105,0);
            var top=at.add(radial(phase+TAU*t+.28).scale(radius*.83)).add(0,height,0);
            if (i>0) pen.strip(a,bottom,top,b,VEIL,t-1./48,t,color,alpha);
            a=bottom;
            b=top;
        }
    }

    private void haunt(Vec3 p,double phase,double alpha) {
        for (int i=0;i<8;i++) {
            var axis=radial(2.4*i+phase*.42);
            double progress=clamp(phase*1.37-i*.05,0,1);
            var center=p.add(axis.scale(.34+progress*(.58+.16*sin(3*i))))
                    .add(0,.39+progress*(.78+.66*cos(5*i)),0);
            if (center.distanceToSqr(eye)<1.8) continue;
            pen.plane(center,right.scale(.47),UP.scale(.75+.26*progress),WRAITH,
                    i%2==0 ? 0x379696 : 0x485781,alpha*(1-.63*progress));
        }
    }

    // Short torn wisps at the waist. Leave the missing legs as open air.
    private void mantle(Vec3 p,Player caster,double alpha) {
        alpha*=clamp((p.add(0,1.29,0).distanceTo(eye)-.8)/1.07,0,1);
        if (alpha<.01) return;
        Vec3 trail=caster.getDeltaMovement().scale(-2.4);
        if (trail.lengthSqr()>2.25) trail=trail.normalize().scale(1.5);
        for (int k=0;k<9;k++) {
            double theta=k*2.4+time*.024, wave=time*.084+k*1.71;
            var out=radial(theta);
            var side=radial(theta+PI/2);
            int tint=switch(k%4) { case 0 -> 0x519895; case 1 -> 0x395878; default -> 0x182142; };
            var root=p.add(0,1.12+.08*sin(wave),0).add(out.scale(.18));
            var a=root;
            var b=root;
            for (int j=1;j<=10;j++) {
                double t=j*.1;
                var middle=root.add(0,-t*(.55+.16*cos(wave*1.3)),0)
                        .add(out.scale(t*(.24+.10*sin(wave+6*t)))).add(side.scale(.17*t*sin(t*5+wave)))
                        .add(trail.scale(t*t));
                var width=side.scale(.131*sin(PI*pow(t,.63)));
                pen.strip(a,middle.subtract(width),middle.add(width),b,SHRED,(j-1)*.1,t,tint,alpha*.64);
                a=middle.subtract(width);
                b=middle.add(width);
            }
            double f=(time*.025+k*.617)%1;
            var shard=root.add(out.scale(f*(.13+.09*sin(wave)))).add(trail.scale(.35*f))
                    .add(0,-.07-.68*f,0);
            var dx=right.scale(.032+.012*cos(wave));
            var dy=up.scale(.041);
            pen.quad(shard.subtract(dx).subtract(dy),shard.add(dx).subtract(dy),
                    shard.add(dx).add(dy),shard.subtract(dx).add(dy),k%3==0 ? JADE : tint,alpha*.8*sin(PI*f));
        }
    }

    private void wings(Vec3 p,int owner,double u) {
        var actor=level.getEntity(owner);
        double yaw=actor==null?0:toRadians(actor.getViewYRot(partial));
        Vec3 across=new Vec3(cos(yaw),0,sin(yaw));
        Vec3 back=new Vec3(sin(yaw),0,-cos(yaw));
        double open=ease(u*4.5), fade=1-pow(u,2.8);
        pulse(p,3.1,u,GOLD);
        var shoulder=p.add(back.scale(.23)).add(0,1.24+u*.34,0);
        for (int sign=-1;sign<=1;sign+=2) {
            var side=across.scale(sign);
            // Two banks of curved primaries, each anchored behind the shoulder.
            for (int i=0;i<7;i++) {
                double fan=i/6.;
                Vec3 root=shoulder.add(side.scale(.16)).add(0,-fan*.42,0);
                Vec3 tip=root.add(side.scale(open*(2.03-.91*fan)))
                        .add(back.scale(.12+.83*fan+.23*sin(u*TAU)))
                        .add(0,open*(1.16-1.79*fan+.32*sin(PI*u)),0);
                Vec3 a=null,b=null;
                int tint=i<3?GOLD:i==3?PALE:JADE;
                for (int j=0;j<=16;j++) {
                    double t=j/16.;
                    double h=.154*pow(sin(t*PI),.68)*open;
                    Vec3 mid=root.lerp(tip,t).add(0,(-.21+.34*fan)*sin(t*PI),0)
                            .add(back.scale(.28*sin(t*PI)));
                    var edge=mid.add(0,h,0);
                    var inner=mid.add(0,-h,0);
                    if (j>0) pen.strip(a,inner,edge,b,PINION,t-.0625,t,tint,fade);
                    a=inner;
                    b=edge;
                }
                if (i%3==0) star(tip,.23,tint,fade);
            }
        }
        var heart=shoulder.add(0,1.07*open,0);
        gem(heart,across,UP,.29*open,PALE,fade);
        star(heart,.38,GOLD,fade);
    }

    private void sigil(Vec3 p,double r,double phase,int tint,double alpha) {
        if (r<.13 || p.distanceToSqr(eye)>1600 || alpha<.01) return;
        pen.plane(p,radial(phase).scale(r),radial(phase+.5*PI).scale(r),SIGIL,tint,alpha);
    }

    private void seal(Vec3 a,double r,int color,double phase,double alpha) {
        a=a.add(0,.084,0);
        annulus(a,EAST,SOUTH,r*.50,r,phase,SEAL,color,alpha);
        if (r>=.8) sigil(a,r*.55,phase,color,alpha);
        for (int i=0;i<4;i++) {
            var dir=radial(phase+PI*.5*i);
            gem(a.add(dir.scale(r*.918)),across(dir),dir,min(.27,r*.159),ICE,alpha);
        }
    }

    private void orbit(Vec3 a,double r,double y,double phase,int color,double alpha) {
        Vec3 prev=null;
        for (int i=0;i<=20;i++) {
            double t=i*.05;
            var q=a.add(radial(phase+3.7*t).scale(r)).add(0,y+.42*t-.24+.1*sin(phase+3*t),0);
            if (i>0) pen.gleaming(prev,q,.048*t,color,t*alpha);
            else if (q.distanceToSqr(eye)<.56) return;
            if (i==20) star(q,.135,color,alpha);
            prev=q;
        }
    }

    private void thread(Vec3 a,Vec3 b,int color,double alpha,double progress,double lift) {
        Vec3 delta=b.subtract(a);
        int steps=clamp((int)(delta.length()*2),12,48);
        Vec3 prev=a;
        for (int i=1;i<=steps;i++) {
            double t=(double)i/steps;
            var q=a.lerp(b,t).add(0,lift*sin(PI*t),0);
            pen.gleaming(prev,q,.046,color,.86*alpha);
            prev=q;
        }
        star(a.lerp(b,progress).add(0,lift*sin(PI*progress),0),.285,color,alpha);
    }

    private void stream(Vec3 a,Vec3 b,Vec3 side,double lift,double width,int color,double opacity) {
        var delta=b.subtract(a);
        int n=clamp((int)ceil(delta.length()*2.4),16,72);
        var bend=side.add(0,lift,0);
        var previous=a;
        var edge=Vec3.ZERO;
        for (int i=1;i<=n;i++) {
            double t=(double)i/n;
            Vec3 point=a.lerp(b,t).add(bend.scale(sin(t*PI)));
            Vec3 tangent=delta.add(bend.scale(PI*cos(t*PI)));
            Vec3 next=pen.edge(point,tangent,width*sqrt(sin(t*PI)));
            pen.strip(previous.subtract(edge),point.subtract(next),point.add(next),previous.add(edge),
                    THREAD,(i-1.)/n,t,color,opacity);
            previous=point;
            edge=next;
        }
    }

    private void field(Vec3 a,double radius,boolean clock,double alpha) {
        a=a.add(0,.105,0);
        double phase=clock?0:time*.009;
        int color=clock?DUSK:JADE;
        if (clock) {
            pen.plane(a.add(0,-.038,0),EAST.scale(radius),SOUTH.scale(radius),NIGHT,DUSK,.84*alpha);
        }
        annulus(a,EAST,SOUTH,radius-(clock?2.45:1.93),radius,phase,clock?DIAL:VORTEX,color,alpha);
        arc(a,EAST,SOUTH,radius,0,TAU,.044,color,.89*alpha);
        int count=clock?12:8;
        for(int i=0;i<count;i++) {
            double angle=TAU*i/count+phase;
            var dir=radial(angle);
            var tangent=across(dir);
            var base=a.add(dir.scale(radius-(clock?1.25:.89)));
            if (clock) {
                double pulse=pow(.5+.5*cos(angle-time*.105),3);
                double h=.38+1.48*pulse;
                var top=base.add(0,h,0);
                pen.gleaming(base,top,.047,DUSK,(.33+.43*pulse)*alpha);
                gem(top,tangent,UP,.17+.14*pulse,MOON,.9*alpha);
                star(base,.19+.17*pulse,DUSK,alpha);
                // Each hour lifts one pair of dusk-coloured shards before fading back into the dial.
                double t=(time/83.+i*.391)%1;
                Vec3 center=base.add(tangent.scale(.68*sin(t*TAU))).add(0,.39+2.66*t,0);
                double opacity=sin(PI*t)*alpha;
                for (int sign=-1;sign<=1;sign+=2) {
                    Vec3 reach=tangent.scale(sign*(.14+.10*cos(6*PI*t))).add(dir.scale(.065*sign));
                    Vec3 tip=center.add(reach).add(0,.21,0);
                    pen.quad(center,center.add(reach.scale(.89)),tip,center.add(0,.05,0),IRIS,opacity*.82);
                    pen.line(center,tip,.029,MOON,opacity);
                    pen.quad(center,center.add(0,-.03,0),center.add(reach.scale(.64)).add(0,-.15,0),
                            center.add(reach.scale(.74)),TWILIGHT,opacity);
                }
                // Twelve hour stations. Quarter hours carry the longer, split inward points.
                if (i%3==0) {
                    var foot=a.add(dir.scale(radius-2.38));
                    var end=a.add(dir.scale(radius-3.72));
                    pen.quad(foot,foot.add(tangent.scale(.21)),end,foot.subtract(tangent.scale(.21)),DUSK,.57*alpha);
                    pen.gleaming(foot,end,.041,MOON,.93*alpha);
                }
            } else {
                double f=(time*.029+i*.254)%1;
                var to=a.add(dir.scale(7.98-f*6.63)).add(0,.14+.36*f,0);
                double strength=.84*sin(PI*f)*alpha;
                stream(base,to,tangent.scale(1.46*f),.3,.059,JADE,strength);
                for(int sign=-1;sign<=1;sign+=2) {
                    var point=to.add(dir.scale(.43)).add(tangent.scale(.31*sign));
                    pen.gleaming(to,point,.051,JADE,strength);
                }
                star(to,.17,ICE,strength);
            }
        }
        sigil(a,clock?1.16:1.46,clock?-.013*time:phase,color,alpha);
        if (!clock) return;
        annulus(a,EAST,SOUTH,1.12,2.05,-time*.03,SEAL,DUSK,.7*alpha);
        for(int i=0;i<2;i++) {
            var v=radial(time*(i==0?.052:.012));
            var x=across(v);
            var root=a.add(v.scale(1.38));
            var tip=a.add(v.scale(i==0?9.43:6.36));
            var heel=root.lerp(tip,.76);
            int tint=i==0?MOON:TWILIGHT;
            pen.quad(root,heel.add(x.scale(.16)),tip,heel.subtract(x.scale(.16)),tint,.34*alpha);
            pen.gleaming(root,tip,.073,tint,.84*alpha);
            gem(heel,x,v,.45,tint,.9*alpha);
        }
    }

    // Two fans of fractured mirror-glass part around the silhouette, then retract into the line.
    private void glass(Vec3 p,Vec3 x,double r,double u,int tint) {
        double alpha=(1-u*u)*clamp((eye.distanceTo(p)-.91)/1.17,0,1);
        if (alpha<.01) return;
        double open=ease(u*3.72), spread=(.19+.81*open)*r;
        var normal=x.cross(UP);
        for (int s=-1;s<=1;s+=2) {
            Vec3 lateral=x.scale(s);
            Vec3 rim=p.add(lateral.scale(spread*.83));
            for(int dir=-1;dir<=1;dir+=2) {
                var tip=p.add(0,dir*r*1.21,0);
                pen.gleaming(rim,tip,.041,tint,.93*alpha);
                pen.gleaming(rim.lerp(tip,.18),rim.lerp(tip,.37),.067,ICE,alpha);
            }
            star(rim,.31,tint,alpha);
            for(int i=0;i<5;i++) {
                double h=(i-2)*.365;
                double d=1.16-.69*abs(h);
                var point=p.add(lateral.scale(d*spread))
                        .add(normal.scale(r*sin(i*1.74+5*u)*.39*open)).add(0,r*h,0);
                Vec3 top=UP.add(lateral.scale(.25*h)).scale(r*(.46-.15*abs(h))*(1-.76*u));
                Vec3 mid=lateral.scale(.14*r*(1-.71*u));
                int c=i%2==1?JADE:tint;
                pen.quad(point.add(top),point.add(mid),point.subtract(top),point.subtract(mid),c,alpha*.35);
                pen.gleaming(point.subtract(mid),point.add(top),.038,ICE,alpha);
                pen.gleaming(point.add(mid),point.subtract(top),.03,c,.84*alpha);
            }
        }
    }

    private void swap(Vec3 a,Vec3 b,double u) {
        Vec3 x=across(b.subtract(a));
        double fade=1-u*u;
        var start=a.add(0,1.16,0);
        var end=b.add(0,1.16,0);
        for (int sign=-1;sign<=1;sign+=2) {
            var center=sign<0?start:end;
            int tint=sign<0?JADE:LILAC;
            glass(center,x.scale(sign),1.18,u,tint);
            Vec3 bend=x.scale(sign*.41);
            stream(start,end,bend,.53*sign,.104,tint,.83*fade);
            stream(start,end,bend.scale(1.13),.76*sign,.028,ICE,.77*fade);
            double progress=sign<0 ? 1-ease(u*1.74) : ease(u*1.74);
            var p=start.lerp(end,progress).add(bend.add(0,.53*sign,0).scale(sin(progress*PI)));
            star(p,.41,tint,fade);
        }
        pulse(b,1.76,u,LILAC);
    }

    private void mirror(Vec3 body,Vec3 image,double alpha) {
        var a=body.add(0,.94,0);
        var b=image.add(0,.94,0);
        var d=b.subtract(a);
        if (d.lengthSqr()<.002) return;
        Vec3 x=across(d);
        pen.gleaming(a,b,.105,VIOLET,.87*alpha);
        pen.line(a,b,.026,ICE,alpha);
        int steps=clamp((int)ceil(d.length()*3.25),20,96);
        for (int s=-1;s<=1;s+=2) {
            Vec3 prev=a;
            for(int j=1;j<=steps;j++) {
                double t=(double)j/steps, phase=t*TAU*2.5+time*.19;
                Vec3 q=circle(a.lerp(b,t),x,UP,s*.17*sin(t*PI),phase);
                pen.gleaming(prev,q,.026,s<0?JADE:LILAC,.86*alpha);
                prev=q;
            }
            double t=(time*.022)%1;
            star(a.lerp(b,s>0?t:1-t),.186,s<0?LILAC:JADE,.95*alpha);
        }
        var center=b.add(0,.31,0).add(d.normalize().scale(.43));
        annulus(center,x,UP,.91,1.26,time*.021,SEAL,LILAC,.86*alpha);
        for (int i=0;i<6;i++) {
            double phi=time*.043+TAU*i/6;
            arc(center,x,UP,1.31,phi,.62,.045,VIOLET,.92*alpha);
            var v=circle(center,x,UP,1.31,phi);
            var radial=v.subtract(center).normalize();
            var tangent=x.scale(-sin(phi)).add(UP.scale(cos(phi)));
            gem(v,tangent,radial,.145,i%2==0?JADE:ICE,.97*alpha);
        }
    }

    private static final double[] BANKS={.35,-.46,.22,-.84,.63,-.32,.19};

    private void crescent(Vec3 a,Vec3 b,double u,int index) {
        Vec3 dir=b.subtract(a).normalize();
        if (dir.lengthSqr()<.5) return;
        double sign=(index&1)==0?1:-1;
        double tilt=BANKS[clamp(index,0,6)]+sign*(.22*sin(u*PI)+.07*u);
        double advance=ease(u*1.62);
        double radius=2.5*(.76+.24*ease(4*u))*(1-.81*pow(u,3));
        // Clear the local swing plane with the lower, swept-back tip. Keep pitched aim intact.
        double down=radius*(abs(sin(tilt))+(tilt>0?.185:.045)*cos(tilt));
        double lift=max(0,down-1.54)*dir.horizontalDistance();
        Vec3 front=a.lerp(b,advance).add(0,lift,0);
        double distance=eye.distanceTo(front);
        double fade=(1-pow(u,2.44))*clamp((distance-.81*radius)/(1.13*radius),0,1);
        ScytheWaveMesh.draw(pen,front,dir,radius,tilt,IRIS,fade,u*14,true,distance>24);
    }

    // Signed offset from the mirror plane. Keep the central few blocks readable on long lines.
    // The derivative at the midpoint stays positive: neither edge brakes or reverses there.
    private static double reapOffset(double reach,double phase) {
        double speed=min(5.5,reach*1.10);
        return phase*(speed+(reach-speed)*phase*phase);
    }

    private void reap(ReaperCue cue,double u) {
        Vec3 pivot=cue.to();
        Vec3 axis=cue.subject()==1 ? cue.from().subtract(pivot) : pivot.subtract(cue.from());
        double distance=axis.length();
        Vec3 dir=distance<1e-4 ? EAST : axis.scale(1/distance);
        double phase=2*u-1;
        double offset=reapOffset(max(2.6,distance),phase);
        double arc=sin(PI*u);
        double radius=clamp(.48*distance,1.15,2.18)*(.8+.2*arc);
        double tilt=.46+.18*arc;
        double down=radius*(sin(tilt)+.185*cos(tilt));
        Vec3 center=pivot.add(0,1+max(0,down-.94)*dir.horizontalDistance(),0);
        Vec3 shift=dir.scale(offset);
        double opacity=clamp(9*u,0,1)*(1-pow(u,7));
        if (phase>=0) pulse(pivot,2.38,phase,LILAC);
        // Equal bank in opposing local frames produces an X along the caster's sightline.
        reapBlade(center.add(shift),dir,radius,tilt,0xB486FF,opacity,u);
        reapBlade(center.subtract(shift),dir.reverse(),radius,tilt,JADE,opacity,u);
        if (phase>=0) crossingLight(center,phase);
    }

    private void reapBlade(Vec3 front,Vec3 dir,double radius,double tilt,int tint,double opacity,double u) {
        Vec3 sight=front.subtract(eye);
        double distance=sight.length();
        if (distance<.81*radius) return;
        double fade=opacity*clamp((distance-.81*radius)/(1.13*radius),0,1);
        // In first person the tips of the outgoing sickle sweep back toward the lens.
        // Limit their angular extent without moving the leading edge or the meeting point.
        double receding=max(0,sight.dot(dir)/distance);
        double visibleRadius=min(radius,distance*(1-.69*receding*receding));
        ScytheWaveMesh.draw(pen,front,dir,visibleRadius,tilt,tint,fade,u*14,true,distance>24);
    }

    private void crossingLight(Vec3 center,double phase) {
        double visibility=clamp((eye.distanceTo(center)-1.3)/1.5,0,1);
        if (visibility<=0) return;
        // Place the core just in front of the struck entity, retaining the world's depth test.
        Vec3 at=center.add(eye.subtract(center).normalize().scale(.55));
        double flash=visibility*exp(-9*phase*phase);
        if (flash>.007) {
            double reach=(2.71+.64*ease(phase*4))*(.7+.3*visibility);
            pen.plane(at,right.scale(reach),up.scale(reach*.78),CROSSING,ICE,flash);
        }
        // One fan of short, diverging fragments remains between the departing blades.
        double travel=ease(phase), fade=visibility*(1-phase)*(1-phase);
        for (int i=0;i<10;i++) {
            double a=i*TAU/10+.28;
            Vec3 ray=right.scale(cos(a)).add(up.scale(sin(a)));
            int color=(i&1)==0?JADE:LILAC;
            Vec3 tip=at.add(ray.scale(.12+travel*(1.18+.24*(i%4))));
            pen.gleaming(tip.subtract(ray.scale(.41*travel)),tip,.042*fade,color,fade);
            star(tip,.12*travel,color,fade);
        }
    }

    // The crown is the common pivot. Surface UV height follows the metal, including the flared lip.
    private static final double[] HEIGHT={-.96,-.86,-.8,-.56,-.16,.23,.54,.70,.84,.93,.97};
    private static final double[] RADIUS={1.18,1.18,1.09,.91,.80,.76,.69,.57,.41,.26,.12};
    private void bell(Vec3 p,double scale,double age,double alpha) {
        double tilt=.23*cos(age*.43)*exp(-age*.039);
        var axis=new Vec3(sin(tilt),cos(tilt),0);
        var width=new Vec3(cos(tilt),-sin(tilt),0);
        p=p.add(UP.subtract(axis).scale(scale));
        double safety=clamp((p.distanceTo(eye)/scale-.89)/.57,0,1);
        alpha*=safety;
        if (alpha<.005) return;
        int sides=scale>1?64:48;
        Vec3[] previous=new Vec3[sides+1];
        for (int j=0;j<HEIGHT.length;j++) {
            Vec3 q=p.add(axis.scale(HEIGHT[j]*scale));
            if (j==0 || j==2 || j==6 || j==8)
                arc(q,width,SOUTH,RADIUS[j]*scale,0,TAU,(j==0?.066:.032)*scale,j==0?MOON:DUSK,alpha);
            Vec3 last=null,base=null;
            for(int i=0;i<=sides;i++) {
                double u=(double)i/sides;
                Vec3 point=circle(q,width,SOUTH,RADIUS[j]*scale,u*TAU);
                if (j>0 && i>0) {
                    double low=(HEIGHT[j-1]+.96)/1.93,high=(HEIGHT[j]+.96)/1.93;
                    pen.vertex(base,BELL,u-1./sides,low,DUSK,alpha);
                    pen.vertex(previous[i],BELL,u,low,DUSK,alpha);
                    pen.vertex(point,BELL,u,high,DUSK,alpha);
                    pen.vertex(last,BELL,u-1./sides,high,DUSK,alpha);
                }
                base=previous[i];
                previous[i]=point;
                last=point;
            }
        }
        arc(p.add(axis.scale(1.13*scale)),width,axis,.231*scale,0,TAU,.081*scale,MOON,alpha);
        Vec3 clapper=p.subtract(axis.scale(1.23*scale)).add(width.scale(.49*sin(age*.43)*scale));
        pen.gleaming(p.subtract(axis.scale(.69*scale)),clapper,.092*scale,DUSK,alpha);
        gem(clapper,width,axis,.26*scale,MOON,alpha);
        star(clapper,.36*scale,DUSK,alpha);
    }

    private void last(Vec3 a,double age,double u) {
        double fade=1-pow(u,2.44), drop=ease(u*3.54);
        Vec3 crown=a.add(0,7.8-3.47*drop,0);
        bell(crown,2.6,age,fade);
        pulse(a,16,min(1,u*1.31),DUSK);
        pen.plane(a.add(0,.088,0),EAST.scale(16*drop),SOUTH.scale(16*drop),NIGHT,DUSK,.86*fade);
        sigil(a.add(0,.13,0),4*drop,-.48+u*.91,DUSK,.88*fade);
        shroud(a,8.7*drop,4.7*fade,time*.041,DUSK,.61*fade);
        for(int i=0;i<12;i++) {
            double angle=TAU*i/12;
            var dir=radial(angle);
            var foot=a.add(dir.scale(6.4+2*drop)).add(0,.14,0);
            Vec3 top=foot.add(0,(i%2==0?10:6)*fade,0);
            int tint=i%2==0?DUSK:TWILIGHT;
            pen.gleaming(foot,top,.117*fade,tint,.79*fade);
            gem(top,across(dir),UP,.52*fade,MOON,fade);
            star(foot,.43,tint,fade);
        }
        var q=a.add(0,2.12+.35*cos(age*.23),0);
        for (int i=0;i<4;i++)
            arc(q,EAST,SOUTH,4.3,time*.082+PI*.5*i,1.27,.082,DUSK,fade);
        star(a.add(0,1.5,0),1.37*fade,MOON,fade);
    }
}
