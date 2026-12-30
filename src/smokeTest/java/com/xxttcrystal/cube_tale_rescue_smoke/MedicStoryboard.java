package com.xxttcrystal.cube_tale_rescue_smoke;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.monster.Husk;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.joml.Matrix4f;
import static java.lang.Math.*;

/** Art study in a disposable test world. No spells, attributes, damage or effect registrations. */
@EventBusSubscriber(modid=CharacterSmokeFixtures.MOD_ID,value=Dist.CLIENT)
public final class MedicStoryboard {
    static int tick=-1, drawn;
    static final int LENGTH=560;
    static final Vec3 C=new Vec3(.5,-59,4.5), A=C.add(2.5,0,0), B=C.add(-2.5,0,0);
    private static final int MILK=0xF6FFCB, LIME=0xB9FB3B, LEAF=0x53DB51,
            DARK=0x052F25, GOLD=0xFFCE5C, RED=0xB72038, INK=0x110E1E, RUST=0xFF6142;
    private static final double TAU=PI*2;
    private static final RenderType FX=RenderType.create("medical_study",DefaultVertexFormat.POSITION_COLOR,
            VertexFormat.Mode.QUADS,262144,false,false,RenderType.CompositeState.builder()
            .setShaderState(RenderStateShard.POSITION_COLOR_SHADER).setCullState(RenderStateShard.NO_CULL)
            .setWriteMaskState(RenderStateShard.COLOR_WRITE)
            .setTransparencyState(RenderStateShard.TRANSLUCENT_TRANSPARENCY).createCompositeState(false));

    static void set(ServerPlayer p,ServerPlayer ally,ServerPlayer other,Husk mob) {
        var level=p.serverLevel();
        level.setDayTime(13100);
        level.getGameRules().getRule(net.minecraft.world.level.GameRules.RULE_DAYLIGHT).set(false,p.server);
        for (int i=-14;i<=14;i++) for (int j=-7;j<=15;j++) {
            var tile=(i%5==0 || j%5==0) ? Blocks.DEEPSLATE_TILES : Blocks.GRAY_CONCRETE;
            if (abs(i)==8 && j%4==0) tile=Blocks.SEA_LANTERN;
            level.setBlockAndUpdate(new BlockPos(i,-61,j),tile.defaultBlockState());
        }
        for (int y=-60;y<-47;y++) for(int i=-14;i<=14;i++) {
            var tile = abs(i)%5==2 ? Blocks.POLISHED_DEEPSLATE : Blocks.CYAN_TERRACOTTA;
            if (y==-60 || y==-54) tile=Blocks.BLACK_CONCRETE;
            if (abs(i)%5==2 && (y==-59 || y==-55)) tile=Blocks.SEA_LANTERN;
            level.setBlockAndUpdate(new BlockPos(i,y,12),tile.defaultBlockState());
        }
        scene(0,p,ally,other,mob);
    }

    private static void place(ServerPlayer p,Vec3 at,float yaw) {
        p.moveTo(at.x,at.y-1,at.z,yaw,0);
        p.setYHeadRot(yaw);
        p.setYBodyRot(yaw);
    }
    static void scene(int t, ServerPlayer p,ServerPlayer ally,ServerPlayer other,Husk mob) {
        if (t>400 && t!=438 && t!=502) return;
        int i=t/80;
        boolean pair=i>=1 && i<=3;
        Vec3 away=C.add(0,0,14);
        var home=pair ? A : C;
        var left=i==3 ? B.add(.7,0,1) : B;
        var right=A;
        if(t==438) { home=away; left=away.add(3,0,0); right=away.add(-3,0,0); }
        if(t==502) { left=C.add(-1.65,0,0);right=C.add(1.65,0,0); }
        p.connection.teleport(home.x,home.y-1,home.z,pair?90:158,0);
        place(ally,pair || i>=5 ? left : away.add(2,0,0),-125);
        place(other,i>=5 ? right : away.add(-2,0,0),130);
        mob.moveTo(i==3?-1:9,-60,i==3?3:16,164,0);
    }

    @SubscribeEvent public static void render(RenderLevelStageEvent event) {
        if (tick<0 || event.getStage()!=RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS) return;
        var buffers=Minecraft.getInstance().renderBuffers().bufferSource();
        var pen=new Pen(buffers.getBuffer(FX),event.getPoseStack().last().pose(),event.getCamera().getPosition());
        pen.scene(tick);
        buffers.endBatch(FX);
        drawn++;
    }

    private record Pen(VertexConsumer out,Matrix4f pose,Vec3 eye) {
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
            for (var axis:new Vec3[]{new Vec3(r,0,0),new Vec3(0,r,0)}) {
                line(p.subtract(axis),p.add(axis),r*.83,DARK,alpha);
                light(p.subtract(axis.scale(.88)),p.add(axis.scale(.88)),r*.57,color,alpha);
            }
        }
        void gem(Vec3 p,double r,int rgb,double alpha) {
            var a=p.add(0,r*1.5,0);var b=p.add(-r,0,0);
            var c=p.add(0,-r*1.5,0);var d=p.add(r,0,0);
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
                light(p.add((5-j+1)*w/10,h[j-1],0),p.add((5-j)*w/10,h[j],0),.04,LIME,alpha);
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

        void scene(int tick) {
            int scene=min(5,tick/80);
            double t=tick-80*scene;
            double a=gate(t,4,77);
            var foot=C.add(0,-.96,0);
            var front=C.add(-.24,.1,-.56);
            switch(scene) {
                case 0 -> {
                    double f=gate(t,5,32);
                    for(int side:new int[]{-1,1}) {
                        var origin=C.add(side*(1.52-ramp((t-4)/13)),.16,-.28);
                        gem(origin,.21,LIME,f);
                        for(int j=0;j<8;j++) {
                            Vec3 x=origin.lerp(front,j/8.),y=origin.lerp(front,(j+1)/8.);
                            light(x.add(0,.12*sin(j*18+tick),0),y.add(0,.12*sin((j+1)*18+tick),0),.033,MILK,f);
                        }
                    }
                    double flash=gate(t,14,38);
                    column(foot,.69,2.9,LIME,.55*flash);
                    orbit(foot,.15+2*ramp((t-16)/23),t*.05,4,MILK,flash,false);
                    ecg(front,2.6,ramp((t-11)/18),gate(t,12,53));
                    motes(C,t,LEAF,gate(t,20,75));
                    orbit(C.add(0,1.1,0),.5,t*.06,4,GOLD,gate(t,25,74),false);
                }
                case 1 -> {
                    var target=B.add(0,.14,-.47);
                    var source=A.add(-.8,.31,-.24);
                    double r=.55+.42*(1-ramp((t-4)/12));
                    for(int i=0;i<4;i++) {
                        var p=target.add(flat(PI/4+PI*i/2).scale(r*1.5));
                        var off=p.subtract(target);
                        light(p,p.add(-off.x*.48,0,0),.04,LIME,gate(t,4,35));
                        light(p,p.add(0,-off.y*.48,0),.04,LIME,gate(t,4,35));
                    }
                    double shot=gate(t,13,30);
                    light(source,target,.125,LIME,shot);
                    cross(target,.32,MILK,gate(t,12,41));
                    column(B.add(0,-.97,0),.69,2.5,LEAF,gate(t,12,41)*.5);
                    shield(B,t,gate(t,20,68));motes(B,t,LIME,gate(t,15,46));
                    var lock=B.add(0,1.32,0);
                    cross(lock,.19,GOLD,gate(t,36,76));
                    light(lock.add(.21,.2,0),lock.add(-.21,-.2,0),.048,RED,gate(t,36,76));
                }
                case 2 -> {
                    var from=A.add(0,.16,-.36); var to=B.add(0,.16,-.36);
                    double link=gate(t,16,79);
                    for(var who:new Vec3[]{A,B}) {
                        orbit(who.add(0,-.97,0),.77,t*.055,4,LEAF,a,false);
                        motes(who,t,LIME,link);
                        column(who.add(0,-.97,0),.62,2.5,LIME,.4*gate(t,12,31));
                        gem(who.add(0,1.23,0),.17,GOLD,link);
                    }
                    for(int i=0;i<48;i++)for(int s:new int[]{1,-1}) {
                        double u=i/48.,v=(i+1)/48.;
                        Vec3 p=from.lerp(to,u).add(0,.13*sin(4*PI*u-t*.16)*s-.48*sin(PI*u),0);
                        Vec3 q=from.lerp(to,v).add(0,.13*sin(4*PI*v-t*.16)*s-.48*sin(PI*v),0);
                        light(p,q,.026,s<0?LEAF:LIME,link);
                    }
                    for(int i=0;i<2;i++) {
                        double cur=ramp((t-17-28*i)/23);
                        if(i==1)cur=1-cur;
                        var bead=from.lerp(to,cur).add(0,-.48*sin(PI*cur),0);
                        cross(bead,.16,i==0?LIME:GOLD,link);gem(bead,.21,MILK,link);
                    }
                }
                case 3 -> {
                    for(int i=0;i<3;i++) {
                        double age=t-6-18*i;
                        if(age<0 || age>34)continue;
                        var dest=foot.add(-1.6,0,(i-1)*.92);
                        var tip=A.add(-.55,.25,0);
                        for(int j=0;j<9;j++) {
                            double v=ramp((age-j*.55)/7);
                            var next=A.add(-.55,.25,0).lerp(dest,v).add(0,3.2*v*(1-v),0);
                            if(j==0)gem(next,.17,LIME,gate(age,0,11));
                            else light(tip,next,.072-j*.006,LEAF,gate(age,0,14));
                            tip=next;
                        }
                        double f=gate(age,6,28);
                        double r=4*(1-pow(1-ramp((age-7)/13),2));
                        orbit(dest,r,.02*t,8,LIME,f,false);orbit(dest,r*.92,-.02*t,4,LEAF,f,false);
                        column(dest,r,.92,LIME,f*.32);
                        for(int k=0;k<12;k++) {
                            var q=dest.add(unit(k*TAU/12).scale(r));
                            light(q,q.add(0,.38,0),.031,LEAF,f);
                        }
                        cross(B.add(.7,.3,.55),.28,MILK,f);
                        var enemy=C.add(-1.5,0,-1.93);
                        for(int sign:new int[]{-1,1}) {
                            var l=enemy.add(.33*sign,.27,0);
                            line(l,l.add(-.66*sign,-.54,0),.14,RED,f);
                            line(l,l.add(-.66*sign,-.54,0),.048,INK,f);
                        }
                    }
                }
                case 4 -> {
                    double heat=gate(t,12,78);
                    orbit(foot,1.5-.65*ramp(t/16),-t*.07,8,t<16?LIME:RED,a,false);
                    column(foot,.8,3,RED,gate(t,13,39)*.58);
                    for(int side:new int[]{-1,1}) for(int i=0;i<4;i++) {
                        double span=ramp((t-12-2*i)/9);
                        Vec3 base=C.add(.28*side,-.55+.22*i,.35);
                        Vec3 tip=base.add(side*(1.6-.32*i)*span,(.36+.27*i+.085*sin(t*.23+i))*span,.16);
                        Vec3 mid=base.lerp(tip,.57).add(0,.18,0);
                        plate(base,mid,tip,mid.add(0,-.37,0),INK,.96*heat);
                        light(base,mid,.033,RED,heat);light(mid,tip,.042,RUST,heat);
                        line(tip,mid.add(0,-.37,0),.04,RED,heat);
                    }
                    motes(C,t,RED,heat);
                    for(int i=0;i<4;i++) {
                        double f=gate(t,24+i*10,33+i*10);
                        Vec3 muzzle=C.add(-.33,.48,-.83);
                        Vec3 end=muzzle.add(-1.4,-.11,-2.35);
                        line(muzzle,end,.114,RED,f);line(muzzle,end,.061,INK,f);
                        gem(muzzle,.15,RUST,f);
                    }
                }
                case 5 -> {
                    for(int i=0;i<2;i++) {
                        var q=i==0?A:B;
                        double f=gate(t,i*12,44);
                        gem(q.add(0,1.4,0),.27,LIME,f);
                        orbit(q.add(0,-.95,0),.7,t*.06,4,LEAF,f,false);
                        column(q.add(0,-.95,0),.63,3,LIME,.67*gate(t,26,49));
                    }
                    double flight=gate(t,32,108);
                    var soul=C.add(sin(t*.1)*.68,.36+.18*sin(t*.23),0);
                    gem(soul,.46,MILK,flight);cross(soul,.24,LIME,flight);
                    for(int i=0;i<2;i++){
                        var from=(i==0?A:B).add(0,.75,0);
                        var to=C.add(i==0?1.65:-1.65,0,0);
                        var mid=soul.add(unit(i*PI+t*.085).scale(1.05));
                        var orb=from.lerp(mid,ramp((t-31)/13)).lerp(to,ramp((t-91)/12));
                        gem(orb,.2,GOLD,flight);
                        light(orb,soul,.02,LEAF,flight*.68);
                        var feet=to.add(0,-.95,0);
                        double returnGlow=gate(t,98,155);
                        orbit(feet,.78,-t*.035,4,GOLD,returnGlow,false);
                        column(feet,.69,4,MILK,.65*gate(t,97,126));
                        shield(to,t,returnGlow);
                        motes(to,t,LIME,returnGlow);
                        for(int j=0;j<3;j++)
                            orbit(to.add(0,1.42+j*.1,0),.44-j*.08,t*.06,4,GOLD,returnGlow,false);
                    }
                    orbit(foot,1.56+t*.011,t*.018,8,LIME,flight,false);
                    orbit(foot,3.1,-t*.02,8,GOLD,gate(t,100,153),false);
                    column(foot,.65,3.65,LIME,.5*gate(t,94,126));
                    cross(C.add(0,1.31,0),.22,LIME,gate(t,104,153));
                }
            }
        }
    }
}
