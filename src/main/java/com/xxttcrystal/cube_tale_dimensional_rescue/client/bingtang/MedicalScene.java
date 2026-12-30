package com.xxttcrystal.cube_tale_dimensional_rescue.client.bingtang;

import com.xxttcrystal.cube_tale_dimensional_rescue.DimensionalRescue;
import com.xxttcrystal.cube_tale_dimensional_rescue.medical.*;
import com.xxttcrystal.cube_tale_dimensional_rescue.medical.MedicalFx.Kind;
import com.xxttcrystal.cube_tale_dimensional_rescue.mixin.RollStockAccess;
import com.xxttcrystal.cube_tale_magic_lib.client.spell.CastInputClient;
import java.util.ArrayDeque;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.joml.Matrix4f;
import static java.lang.Math.*;

@EventBusSubscriber(modid=DimensionalRescue.MOD_ID,value=Dist.CLIENT)
public final class MedicalScene {
    private static final int MILK=0xF6FFCB, LIME=0xB9FB3B, LEAF=0x53DB51,
            DARK=0x052F25, GOLD=0xFFCE5C, RED=0xB72038, INK=0x110E1E, RUST=0xFF6142;
    private static final double TAU=PI*2;
    private static final RenderType FX=RenderType.create("medical_scene",DefaultVertexFormat.POSITION_COLOR,
            VertexFormat.Mode.QUADS,262144,false,false,RenderType.CompositeState.builder()
            .setShaderState(RenderStateShard.POSITION_COLOR_SHADER).setCullState(RenderStateShard.NO_CULL)
            .setWriteMaskState(RenderStateShard.COLOR_WRITE)
            .setTransparencyState(RenderStateShard.TRANSLUCENT_TRANSPARENCY).createCompositeState(false));

    private record Cue(MedicalFx msg,long start) {}
    private static final ArrayDeque<Cue> queue=new ArrayDeque<>();
    private static net.minecraft.client.multiplayer.ClientLevel level;
    private static boolean armed,refill;
    private static long exitUntil;

    private static void world() {
        if(level!=Minecraft.getInstance().level) {
            level=Minecraft.getInstance().level;
            queue.clear();
            exitUntil=0;
            armed=refill=false;
        }
    }

    public static void receive(MedicalFx msg) {
        world();
        if(level==null) return;
        if(msg.kind()==Kind.ROLL) { refill=true; AmpouleEffects.refreshed(msg.source()); return; }
        if(msg.kind()==Kind.MELTDOWN) AmpouleEffects.refreshed(msg.source());
        int id=msg.source();
        if(msg.kind()==Kind.UNMARK || msg.kind()==Kind.UNLINK || msg.kind()==Kind.RETURN) {
            Kind stop=switch(msg.kind()) { case UNMARK -> Kind.MARK; case UNLINK -> Kind.LINK; default -> Kind.FLIGHT; };
            queue.removeIf(c->c.msg.source()==id && c.msg.kind()==stop);
            if(msg.kind()!=Kind.RETURN) return;
            if(Minecraft.getInstance().player.getId()==id) exitUntil=0;
        }
        if(msg.kind()==Kind.FLIGHT && Minecraft.getInstance().player.getId()==id) {
            exitUntil=level.getGameTime()+msg.ticks();
            armed=false;
        }
        if(queue.size()>=128) queue.removeFirst();
        queue.add(new Cue(msg,level.getGameTime()));
    }

    @SubscribeEvent public static void input(ClientTickEvent.Post event) {
        world();
        var mc=Minecraft.getInstance();
        if(level==null || mc.player==null) return;
        long now=level.getGameTime();
        queue.removeIf(c->now-c.start>c.msg.ticks());
        if(refill && mc.player instanceof net.combat_roll.internals.RollingEntity rolling) {
            var manager=(RollStockAccess)(Object)rolling.getRollManager();
            manager.rescue$available(manager.rescue$max());
            manager.rescue$progress(0);
            refill=false;
        }
        if(!mc.player.isSpectator() || now>=exitUntil || mc.screen!=null) return;
        boolean down=CastInputClient.CAST.isDown() || mc.options.keyUse.isDown();
        if(!armed && !down) {
            PacketDistributor.sendToServer(MedicalFx.Exit.RELEASE);
            armed=true;
        } else if(armed && down) {
            PacketDistributor.sendToServer(MedicalFx.Exit.END);
            exitUntil=0;
        }
    }

    @EventBusSubscriber(modid=DimensionalRescue.MOD_ID,value=Dist.CLIENT)
    public static final class Renderers {
        @SubscribeEvent public static void register(net.neoforged.neoforge.client.event.EntityRenderersEvent.RegisterRenderers e) {
            e.registerEntityRenderer(MedicalUnit.TYPE.get(),net.minecraft.client.renderer.entity.NoopRenderer::new);
        }
    }

    @SubscribeEvent public static void render(RenderLevelStageEvent event) {
        if(queue.isEmpty() || level==null || event.getStage()!=RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS) return;
        var buffers=Minecraft.getInstance().renderBuffers().bufferSource();
        var camera=event.getCamera();
        var pen=new Pen(buffers.getBuffer(FX),event.getPoseStack().last().pose(),camera.getPosition(),
                new Vec3(camera.getLeftVector()).scale(-1));
        float part=Minecraft.getInstance().getTimer().getGameTimeDeltaPartialTick(false);
        for(var c:queue) pen.paint(c.msg,level.getGameTime()-c.start+part,part);
        buffers.endBatch(FX);
    }

    private record Pen(VertexConsumer out,Matrix4f pose,Vec3 eye,Vec3 right) {
        void vertex(Vec3 p,int rgb,double alpha) {
            var q=p.subtract(eye);
            out.addVertex(pose,(float)q.x,(float)q.y,(float)q.z).setColor((int)(255*clamp(alpha,0,1))<<24 | rgb);
        }
        void plate(Vec3 a,Vec3 b,Vec3 c,Vec3 d,int rgb,double alpha) {
            vertex(a,rgb,alpha);vertex(b,rgb,alpha);vertex(c,rgb,alpha);vertex(d,rgb,alpha);
        }
        void line(Vec3 a,Vec3 b,double w,int rgb,double alpha) {
            if(alpha<=0 || w<=0) return;
            Vec3 n=a.subtract(eye).cross(b.subtract(eye)).normalize().scale(w/2);
            plate(a.add(n),a.subtract(n),b.subtract(n),b.add(n),rgb,alpha);
        }
        void light(Vec3 a,Vec3 b,double w,int rgb,double alpha) {
            line(a,b,w*5,rgb,alpha*.09);line(a,b,w*2.2,rgb,alpha*.32);
            line(a,b,w, rgb,alpha);line(a,b,w*.42,MILK,alpha*.95);
        }
        Vec3 unit(double a) { return new Vec3(cos(a),0,sin(a)); }
        Vec3 flat(double a) { return new Vec3(cos(a),sin(a),0); }
        void orbit(Vec3 p,double r,double phase,int count,int color,double alpha,boolean upright) {
            for(int i=0;i<64;i++) {
                if(count>0 && i%(64/count)==0) continue;
                double a=i*TAU/64+phase,b=a+TAU/64;
                var q=p.add((upright?flat(a):unit(a)).scale(r));
                var z=p.add((upright?flat(b):unit(b)).scale(r));
                light(q,z,.014+.013*min(r,1),color,alpha);
                if(i%8==4)line(q,p.add(q.subtract(p).scale(1.09)),.018,MILK,alpha);
            }
        }
        void cross(Vec3 p,double r,int color,double alpha) {
            for (var axis:new Vec3[]{right.scale(r),new Vec3(0,r,0)}) {
                line(p.subtract(axis),p.add(axis),r*.83,DARK,alpha);
                light(p.subtract(axis.scale(.88)),p.add(axis.scale(.88)),r*.57,color,alpha);
            }
        }
        void gem(Vec3 p,double r,int rgb,double alpha) {
            var a=p.add(0,r*1.5,0);var b=p.subtract(right.scale(r));
            var c=p.add(0,-r*1.5,0);var d=p.add(right.scale(r));
            plate(a,b,c,d,rgb,alpha*.38);
            light(a,b,.025,rgb,alpha);light(c,d,.025,rgb,alpha);
            line(b,c,.023,MILK,alpha);line(a,d,.023,MILK,alpha);
        }
        void motes(Vec3 p,double t,int color,double alpha) {
            for (int i=0;i<25;i++) {
                double f=(t*.037+i*.37)%1;
                var q=p.add(unit(i*2.4+f*.4).scale(.5+.12*(i%5))).add(0,f*2.35-1,0);
                if(i%5==0)cross(q,.086,color,alpha*sin(PI*f));
                else light(q,q.add(0,.05+.04*(i%4),0),.022,color,alpha*sin(PI*f));
            }
        }
        void ecg(Vec3 p,double w,double t,double alpha) {
            double[] h={0,0,0,.12,-.12,.62,-.41,.14,0,0,0};
            for(int j=1;j<h.length;j++){
                if(j>t*11) break;
                light(p.add(right.scale((5-j+1)*w/10)).add(0,h[j-1],0),p.add(right.scale((5-j)*w/10)).add(0,h[j],0),.04,LIME,alpha);
            }
        }
        double ramp(double t) { return clamp(t,0,1); }
        double gate(double t,double start,double end) {return ramp((t-start)/4)*ramp((end-t)/7);}
        void column(Vec3 p,double r,double h,int color,double alpha) {
            for(int i=0;i<28;i++) {
                var a=p.add(unit(i*TAU/28).scale(r));
                var b=p.add(unit((i+1)*TAU/28).scale(r));
                vertex(a,color,alpha);vertex(b,color,alpha);
                vertex(b.add(0,h,0),color,0);vertex(a.add(0,h,0),color,0);
            }
        }
        void shield(Vec3 p,double t,double alpha) {
            for(int i=0;i<6;i++) {
                double a=i*TAU/6+t*.025;
                var v=p.add(unit(a).scale(.8));
                var dx=unit(a+PI/2).scale(.29);
                var top=v.add(0,.53,0);var low=v.add(0,-.59,0);
                Vec3[] pts={top,v.add(dx).add(0,.34,0),v.add(dx).add(0,-.29,0),low,
                        v.subtract(dx).add(0,-.29,0),v.subtract(dx).add(0,.34,0)};
                plate(pts[1],pts[2],pts[4],pts[5],GOLD,.08*alpha);
                for(int j=0;j<6;j++)line(pts[j],pts[(j+1)%6],.021,GOLD,.82*alpha);
                light(low,low.lerp(pts[2],.65),.027,GOLD,alpha);
            }
        }


        private Vec3 center(net.minecraft.world.entity.Entity e,float part) {
            return e.getPosition(part).add(0,e.getBbHeight()*.5,0);
        }
        void paint(MedicalFx msg,double t,float part) {
            var owner=level.getEntity(msg.source());
            var q=level.getEntity(msg.target());
            Vec3 at=q==null?msg.to():center(q,part);
            Vec3 from=owner==null?msg.from():center(owner,part);
            if(at.distanceToSqr(eye)>10000 && from.distanceToSqr(eye)>10000) return;
            Vec3 foot=at.add(0,-(q==null?0:q.getBbHeight()*.5)+.04,0);
            double a=gate(t,0,msg.ticks());
            if(a<=0) return;
            switch(msg.kind()) {
                case DEFIB -> {
                    Vec3 front=at.add(eye.subtract(at).normalize().scale(.52));
                    double f=gate(t,5,32);
                    for(int side:new int[]{-1,1}) {
                        var origin=front.add(right.scale(side*(1.52-ramp((t-4)/13))));
                        gem(origin,.21,LIME,f);
                        for(int j=0;j<8;j++) {
                            Vec3 x=origin.lerp(front,j/8.),y=origin.lerp(front,(j+1)/8.);
                            light(x.add(0,.12*sin(j*18+t),0),y.add(0,.12*sin((j+1)*18+t),0),.033,MILK,f);
                        }
                    }
                    double flash=gate(t,14,38);
                    column(foot,.69,2.9,LIME,.55*flash);
                    orbit(foot,.15+2*ramp((t-16)/23),t*.05,4,MILK,flash,false);
                    ecg(front,2.6,ramp((t-11)/18),gate(t,12,53));
                    motes(at,t,LEAF,gate(t,20,75));
                    orbit(at.add(0,1.1,0),.5,t*.06,4,GOLD,gate(t,25,74),false);
                }
                case AID -> {
                    double r=.55+.42*(1-ramp(t/12));
                    for(int i=0;i<4;i++) {
                        Vec3 h=right.scale(i%2==0?r:-r),v=new Vec3(0,i<2?r:-r,0);
                        var corner=at.add(h).add(v);
                        light(corner,corner.subtract(h.scale(.48)),.04,LIME,gate(t,0,35));
                        light(corner,corner.subtract(v.scale(.48)),.04,LIME,gate(t,0,35));
                    }
                    Vec3 muzzle=msg.from();
                    if(owner==Minecraft.getInstance().getCameraEntity() && Minecraft.getInstance().options.getCameraType().isFirstPerson())
                        muzzle=muzzle.lerp(msg.to(),min(.6,1.15/max(.1,muzzle.distanceTo(msg.to())))).add(0,-.22,0);
                    light(muzzle,msg.to(),.125,LIME,gate(t,1,18));
                    cross(at,.32,MILK,gate(t,3,40));
                    column(foot,.69,2.5,LEAF,gate(t,3,40)*.5);
                    shield(at,t,gate(t,13,68));motes(at,t,LIME,gate(t,6,46));
                    var lock=at.add(0,1.32,0);
                    cross(lock,.19,GOLD,gate(t,36,76));
                    var d=right.scale(.21).add(0,.2,0);
                    light(lock.add(d),lock.subtract(d),.048,RED,gate(t,36,76));
                }
                case LINK -> {
                    if(owner==null || q==null || !owner.isAlive() || !q.isAlive() || owner.isSpectator() || q.isSpectator()) return;
                    if(t<76) for(var who:new Vec3[]{from,at}) {
                        orbit(who.add(0,-.86,0),.77,t*.055,4,LEAF,gate(t,0,76),false);
                        motes(who,t,LIME,gate(t,0,50));
                        column(who.add(0,-.86,0),.62,2.5,LIME,.4*gate(t,2,27));
                        gem(who.add(0,1.23,0),.17,GOLD,gate(t,2,76));
                    }
                    if(from.distanceToSqr(at)>96*96) return;
                    double link=gate(t,6,msg.ticks());
                    for(int i=0;i<48;i++)for(int s:new int[]{1,-1}) {
                        double u=i/48.,v=(i+1)/48.;
                        Vec3 p=from.lerp(at,u).add(0,.13*sin(4*PI*u-t*.16)*s-.48*sin(PI*u),0);
                        Vec3 z=from.lerp(at,v).add(0,.13*sin(4*PI*v-t*.16)*s-.48*sin(PI*v),0);
                        light(p,z,.026,s<0?LEAF:LIME,link);
                    }
                    for(int i=0;i<2;i++) {
                        double u=(t%31)/31;
                        if(i==1)u=1-u;
                        var bead=from.lerp(at,u).add(0,-.48*sin(PI*u),0);
                        cross(bead,.13,i==0?LIME:GOLD,link);gem(bead,.16,MILK,link);
                    }
                }
                case THROW -> {
                    if(q==null) return;
                    gem(at,.19,LIME,a);cross(at,.1,MILK,a);
                    var v=q.getDeltaMovement();
                    light(at,at.subtract(v.scale(1.2)),.042,LEAF,a);
                }
                case IMPACT -> {
                    double r=4*ramp(t/9);
                    orbit(foot,r,.02*t,8,LIME,a,false);
                    orbit(foot,r*.93,-.02*t,0,LEAF,a,false);
                    for(int i=0;i<12;i++){
                        var tip=foot.add(unit(i*TAU/12).scale(r));
                        light(tip,tip.add(0,.38,0),.031,LEAF,a);
                    }
                }
                case HEAL -> { cross(at,.28,MILK,a); motes(at,t,LIME,a); }
                case WOUND -> {
                    for(int sign:new int[]{-1,1}) {
                        var v=right.scale(.33*sign).add(0,.27,0);
                        line(at.add(v),at.subtract(v),.14,RED,a);
                        line(at.add(v),at.subtract(v),.048,INK,a);
                    }
                }
                case MELTDOWN -> {
                    if(!(owner instanceof net.minecraft.world.entity.LivingEntity actor) || !owner.isAlive()
                            || t>8 && !actor.hasEffect(Medicine.MELTDOWN)) return;
                    double heat=gate(t,12,msg.ticks());
                    if(t<78) {
                        orbit(foot,1.5-.65*ramp(t/16),-t*.07,8,t<16?LIME:RED,gate(t,0,78),false);
                        column(foot,.8,3,RED,gate(t,13,39)*.58);
                    }
                    Vec3 back=Vec3.directionFromRotation(0,actor.yBodyRot).scale(-1);
                    Vec3 wing=back.cross(new Vec3(0,1,0));
                    if(owner!=Minecraft.getInstance().getCameraEntity() || !Minecraft.getInstance().options.getCameraType().isFirstPerson())
                    for(int side:new int[]{-1,1}) for(int i=0;i<4;i++) {
                        double span=ramp((t-12-2*i)/9);
                        Vec3 base=at.add(back.scale(.35)).add(wing.scale(.28*side)).add(0,-.55+.22*i,0);
                        Vec3 tip=base.add(wing.scale(side*(1.6-.32*i)*span)).add(back.scale(.16))
                                .add(0,(.36+.27*i+.085*sin(t*.23+i))*span,0);
                        Vec3 mid=base.lerp(tip,.57).add(0,.18,0);
                        plate(base,mid,tip,mid.add(0,-.37,0),INK,.96*heat);
                        light(base,mid,.033,RED,heat);light(mid,tip,.042,RUST,heat);
                        line(tip,mid.add(0,-.37,0),.04,RED,heat);
                    }
                    motes(at,t,RED,heat*.6);
                }
                case MARK -> {
                    if(q==null) return;
                    gem(at.add(0,1.4,0),.27,LIME,a);
                    orbit(foot,.7,t*.06,4,LEAF,a,false);
                }
                case FLIGHT -> {
                    var soul=from.add(0,.36+.18*sin(t*.23),0);
                    gem(soul,.46,MILK,a);cross(soul,.24,LIME,a);
                    for(int i=0;i<2;i++){
                        var orb=soul.add(unit(i*PI+t*.085).scale(1.05));
                        gem(orb,.2,GOLD,a);light(orb,soul,.02,LEAF,a*.68);
                    }
                    orbit(foot,1.56+t*.011,t*.018,8,LIME,a,false);
                }
                case PROTECT -> {
                    orbit(foot,.78,-t*.035,4,GOLD,a,false);
                    column(foot,.69,4,MILK,.65*gate(t,0,27));shield(at,t,a);motes(at,t,LIME,a);
                    for(int j=0;j<3;j++) orbit(at.add(0,1.42+j*.1,0),.44-j*.08,t*.06,4,GOLD,a,false);
                }
                case RETURN -> {
                    orbit(foot,3.1,-t*.02,8,GOLD,a,false);
                    column(foot,.65,3.65,LIME,.5*gate(t,0,32));
                    cross(foot.add(0,2.31,0),.22,LIME,a);
                }
                default -> {}
            }
        }
    }
}
