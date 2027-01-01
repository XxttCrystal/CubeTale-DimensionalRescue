package com.xxttcrystal.cube_tale_dimensional_rescue.client;

import com.xxttcrystal.cube_tale_dimensional_rescue.fun.DeathKnell;
import com.xxttcrystal.cube_tale_dimensional_rescue.fun.ReaperCue;
import java.util.ArrayDeque;
import java.util.Random;
import net.minecraft.client.Minecraft;
import net.minecraft.client.particle.Particle;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.world.phys.Vec3;

import static java.lang.Math.*;
import static net.minecraft.core.particles.ParticleTypes.*;

/** Vanilla sprites driven by the local effect clock. No work or emissions in render callbacks. */
final class ReaperParticles {
    private record Live(Particle particle,long end) {}
    private static final double NEAR_SQ=1.48*1.48;
    private final ArrayDeque<Live> live=new ArrayDeque<>();
    private final Random random=new Random();
    private long tick=Long.MIN_VALUE;
    private int remaining, limit;
    private Vec3 eye=Vec3.ZERO;

    void clear() {
        live.forEach(e->e.particle.remove());
        live.clear();
        tick=Long.MIN_VALUE;
    }

    void begin(long now) {
        if (now==tick) return;
        tick=now;
        Minecraft mc=Minecraft.getInstance();
        // A teleport can arrive before the next camera render. Prefer the new eye position
        // for the local first-person player, retaining the active lens for third-person views.
        eye=mc.player!=null && mc.getCameraEntity()==mc.player && mc.options.getCameraType().isFirstPerson()
                ?mc.player.getEyePosition():mc.gameRenderer.getMainCamera().getPosition();
        remaining=switch (mc.options.particles().get()) {
            case ALL -> 72;
            case DECREASED -> 26;
            case MINIMAL -> 0;
        };
        limit=remaining*4;
        live.removeIf(e->{
            if (!e.particle.isAlive()) return true;
            if (now<e.end && e.particle.getPos().distanceToSqr(eye)>=NEAR_SQ) return false;
            e.particle.remove();
            return true;
        });
        while (live.size()>limit) live.removeFirst().particle.remove();
    }

    private Vec3 radial(double a) { return new Vec3(cos(a),0,sin(a)); }
    private double roll() { return random.nextDouble(); }

    private void add(SimpleParticleType type,Vec3 at,Vec3 v,float size,int life) {
        if (remaining<=0 || live.size()>=limit) return;
        // Enchant and portal take an offset, whereas soul fire, sparks and rods take velocity.
        boolean offset=type==ENCHANT || type==PORTAL;
        Vec3 start=offset ? at.add(v) : at;
        double d=start.distanceToSqr(eye);
        if (d>1024 || d<NEAR_SQ || (d>324 && roll()<.56) || (limit<200 && roll()<.49)) return;
        if (d<25 && (offset?at:at.add(v.scale(6))).distanceToSqr(eye)<NEAR_SQ) return;
        var particle=Minecraft.getInstance().particleEngine.createParticle(type,at.x,at.y,at.z,v.x,v.y,v.z);
        if (particle==null) return;
        remaining--;
        particle.scale(size);
        if (!offset && type!=REVERSE_PORTAL) particle.setParticleSpeed(v.x,v.y,v.z);
        particle.setLifetime(min(particle.getLifetime(),life));
        if (type==ENCHANT) particle.setColor(.62f,1,.91f);
        live.addLast(new Live(particle,tick+particle.getLifetime()+2));
    }

    private void runes(Vec3 center,double radius,int count) {
        for(int i=0;i<count;i++) {
            Vec3 ray=radial(TAU*(i+roll())/count);
            Vec3 start=center.add(ray.scale(radius*(.81+.19*roll()))).add(0,.19+.29*roll(),0);
            Vec3 end=center.add(ray.scale(radius*.17)).add(0,1.64+.58*roll(),0);
            add(ENCHANT,end,start.subtract(end),1.48f,24);
        }
    }

    private void fan(Vec3 origin,SimpleParticleType type,int count,double radius,double lift,double speed) {
        for (int i=0;i<count && remaining>0;i++) {
            Vec3 v=radial(TAU*(i+roll())/count);
            Vec3 p=origin.add(v.scale(radius*(.76+.24*roll()))).add(0,roll()*.25,0);
            add(type,p,v.scale(speed*(.68+.32*roll())).add(0,lift*(.5+roll()),0),.85f,18);
        }
    }

    // The blade itself never trails sprites. Emit at its last server position only.
    private void dissolve(ReaperCue cue) {
        boolean wall=cue.kind()==ReaperCue.Kind.SHATTER;
        Vec3 back=cue.to().subtract(cue.from());
        Vec3 span=back.horizontalDistanceSqr()<1.e-6 ? new Vec3(1,0,0) : new Vec3(back.z,0,-back.x).normalize();
        var type=switch (cue.subject()) {
            case 1 -> WAX_ON;
            case 2 -> REVERSE_PORTAL;
            default -> SOUL_FIRE_FLAME;
        };
        int count=wall ? 14 : 8;
        for (int i=0;i<count;i++) {
            double x=(i+roll())/count*2-1;
            var point=cue.from().add(span.scale(x*(cue.subject()==1 ? 1.11 : .46)));
            var v=span.scale(x*.064).add(back.scale(wall?.046+.13*roll():.017)).add(0,.12*roll()-.023,0);
            add(wall && i%3==0?ELECTRIC_SPARK:type,point,v,.68f,wall?12:16);
        }
    }

    // Sustained cues already arrive at intervals of 5, 6 or 7 ticks. Emit just once per refresh.
    // Only the travelling field follows the caster. The final toll stays on the targeted block.
    private static Vec3 origin(ReaperCue c) {
        if (c.kind()==ReaperCue.Kind.OPEN || c.kind()==ReaperCue.Kind.FIELD) {
            var level=Minecraft.getInstance().level;
            var caster=level==null ? null : level.getEntity(c.owner());
            if (caster!=null) return caster.position();
        }
        return c.from();
    }

    void cue(ReaperCue c) {
        if (remaining<=0) return;
        Vec3 a=origin(c), b=c.to();
        switch(c.kind()) {
            case IMPACT, SLASH, REAP -> { } // All flying and swept edges are entirely geometric.
            case SHATTER, FADE -> dissolve(c);
            case SAVE -> {
                fan(a.add(0,.74,0),TOTEM_OF_UNDYING,18,.48,.16,.126);
                fan(a,WAX_ON,22,.57,.074,.124);
                fan(a,END_ROD,8,.28,.126,.066);
            }
            case RELEASE -> {
                if (c.subject()!=0) {
                    fan(a.add(0,.67,0),END_ROD,8,.18,.093,.097);
                    fan(a,REVERSE_PORTAL,19,.77,.137,.017);
                } else {
                    fan(a,SCULK_SOUL,8,.62,.112,.009);
                    fan(a,SMOKE,18,.48,.083,.022);
                }
            }
            case GHOST -> {
                fan(a,SOUL_FIRE_FLAME,4,.55,.046,0);
                fan(b.add(0,.2,0),SCULK_SOUL,5,.42,.075,.021);
                fan(b.add(0,.52,0),SMOKE,5,.51,.041,.009);
            }
            case RECALL -> {
                for(int i=0;i<18;i++) {
                    Vec3 q=a.lerp(b,(i+roll())/18).add(0,.82+.36*roll(),0);
                    add(i%3==0?SOUL:REVERSE_PORTAL,q,b.subtract(a).normalize().scale(.17),.81f,12);
                }
                fan(b,SCULK_SOUL,10,.62,.092,.013);
            }
            case EXTRACT -> {
                fan(a,SCULK_SOUL,14,.63,.167,-.031);
                runes(a,2.56,24);
            }
            case SOUL -> {
                runes(a,2.6,7);
                fan(a.add(0,1.67,0),GLOW,5,.44,.044,-.009);
                for (int i=0;i<8;i++) {
                    Vec3 v=radial(i*TAU/8+tick*.028);
                    add(i%2==0?SOUL_FIRE_FLAME:GLOW,a.add(v.scale(9.33)).add(0,.15,0),
                            v.scale(-.14).add(0,.024,0),.84f,15);
                }
            }
            case BREAK, EXECUTE -> {
                fan(a.add(0,1,0),ENCHANTED_HIT,12,.16,.074,.2);
                fan(b.add(0,.7,0),ELECTRIC_SPARK,14,.24,.09,.14);
            }
            case CHANT -> { } // Only the shared landing circumference during the chant.
            case SWAP -> {
                Vec3 dir=b.subtract(a).normalize();
                for(int sign=-1; sign<=1; sign+=2) {
                    Vec3 end=sign==1?b:a;
                    fan(end.add(0,.86,0),ELECTRIC_SPARK,12,.16,.086,.154);
                    for (int i=0;i<12;i++) {
                        Vec3 p=a.lerp(b,(i+roll())/12).add(0,1+.46*sign,0);
                        add(sign>0?END_ROD:REVERSE_PORTAL,p,dir.scale(sign*.205),.64f,10);
                    }
                }
            }
            case CROSS, BACK -> {
                fan(b,REVERSE_PORTAL,22,.92,.126,.045);
                fan(b,c.kind()==ReaperCue.Kind.CROSS?SOUL_FIRE_FLAME:SCULK_SOUL,24,.63,.07,.19);
            }
            case MIRROR -> {
                fan(b,REVERSE_PORTAL,5,.49,.078,.018);
                var along=b.subtract(a).normalize();
                for (int i=0;i<4;i++) {
                    Vec3 at=a.lerp(b,(i+roll())/4).add(0,.91+.16*roll(),0);
                    add(i%2==0?GLOW:END_ROD,at,along.scale(i%2==0?.086:-.086),.57f,9);
                }
            }
            case OPEN -> {
                runes(a,3.65,20);
                fan(a,REVERSE_PORTAL,32,.67,.105,.19);
                fan(a,SCULK_SOUL,14,1.8,.081,.036);
            }
            case FIELD -> {
                for (int i=0;i<24;i++) {
                    Vec3 dir=radial(i*TAU/24);
                    add(i%6==0?END_ROD:REVERSE_PORTAL,a.add(dir.scale(10.96)).add(0,.21,0),
                            dir.scale(-.013).add(0,.04+.085*roll(),0),.78f,18);
                }
            }
            case LOCK -> fan(a.add(0,1.41,0),REVERSE_PORTAL,4,.32,.051,.026);
            case LAST -> {
                fan(a.add(0,1.1,0),END_ROD,15,.89,.25,.18);
                fan(a,REVERSE_PORTAL,40,1.89,.18,.4);
                fan(a,SCULK_SOUL,12,4,.08,.084);
            }
        }
    }

    void after(ReaperCue c,int age) {
        if (remaining<=0) return;
        Vec3 a=origin(c);
        switch(c.kind()) {
            case SAVE -> {
                if (age==6) fan(a.add(0,1.8,0),END_ROD,10,1.54,.041,.055);
            }
            case CROSS, BACK -> {
                if (age==5) fan(c.to(),GLOW,14,1.2,.024,.141);
            }
            case OPEN, LAST -> {
                if (age>14 || age%2!=0) return;
                double r=(c.kind()==ReaperCue.Kind.LAST?16:DeathKnell.RADIUS)*(1-pow(1-age/16.,3));
                fan(a,REVERSE_PORTAL,22,r,.112,.055);
                if (age==8) fan(a.add(0,2.32,0),ELECTRIC_SPARK,18,1.95,.076,.11);
            }
            default -> {}
        }
    }
}
