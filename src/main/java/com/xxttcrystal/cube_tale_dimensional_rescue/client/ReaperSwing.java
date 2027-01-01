package com.xxttcrystal.cube_tale_dimensional_rescue.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.xxttcrystal.cube_tale_dimensional_rescue.fun.ReaperCue;
import com.xxttcrystal.cube_tale_dimensional_rescue.fun.Shade;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/** One last pose sequence after the server removes the mirror. Never keep an entity or a world alive. */
record ReaperSwing(int mirrorId, Vec3 origin, float yaw, float turn, float pitch, int idleTicks) {
    static final int CUT_TICKS=14, LIFE=28;
    private static final ReaperModel MODEL=new ReaperModel();

    static ReaperSwing capture(ClientLevel level, ReaperCue cue, int id) {
        Vec3 center=cue.to();
        Vec3 origin=cue.subject()==1 ? cue.from() : center.add(center.subtract(cue.from()));
        Vec3 aim=center.subtract(origin);
        var image=level.getEntity(id) instanceof Shade shade && shade.kind()==Shade.MIRROR ? shade : null;
        float direction=aim.horizontalDistanceSqr()<1.e-6 ? (image==null ? 0 : image.getYRot())
                : (float)-Math.toDegrees(Math.atan2(aim.x,aim.z));
        float old=image==null ? direction : image.getYRot();
        // Leave room below the grip for the hook when aiming down at a lower target.
        float pitch=(float)Mth.clamp(Math.atan2(aim.y,aim.horizontalDistance()),-.09,.27);
        return new ReaperSwing(id,origin,old,Mth.wrapDegrees(direction-old),pitch,image==null ? 0 : image.tickCount);
    }

    private static float ramp(double age,double start,double end) {
        float x=(float)Mth.clamp((age-start)/(end-start),0,1);
        return x*x*(3-2*x);
    }

    // Hold the edges at the two hands while the scythe draws back, then catch up by contact.
    static double bladeTime(double age) {
        return Math.max(0,age-2*(1-ramp(age,2,7)))/CUT_TICKS;
    }

    static float opacity(double age) {
        return 1-ramp(age,CUT_TICKS,LIFE);
    }

    void render(PoseStack stack, MultiBufferSource buffers, Vec3 eye, double age) {
        Vec3 at=origin.subtract(eye);
        if (age<0 || age>=LIFE || at.lengthSqr()>64*64 ||
                at.horizontalDistanceSqr()<.25 && at.y<.25 && at.y> -2.45) return;
        float alpha=opacity(age);
        if (Math.round(255*alpha)==0) return;
        float prepare=ramp(age,0,2.4), strike=ramp(age,2.4,6.65), settle=ramp(age,7.2,14);
        float draw=prepare*(1-strike), cut=strike*(1-settle);
        // Cloth and wrist follow the shoulder. Keep the low finishing pose as the robe lifts away.
        float follow=ramp(age,3.2,7.65)*(1-ramp(age,8,CUT_TICKS));
        double clock=(idleTicks+age)*.095;
        float breathe=(float)Math.sin(clock);
        double lunge=.29*cut+.1*settle-.09*draw;
        float facing=yaw+turn*ramp(age,0,3.8);
        stack.pushPose();
        stack.translate(at.x,at.y+.085+.055*breathe+.12*draw+.025*cut+.32*(1-alpha),at.z);
        stack.mulPose(Axis.YP.rotationDegrees(-facing));
        stack.translate(0,1.1,lunge);
        stack.mulPose(Axis.XP.rotation(.12f*cut-.1f*draw-.05f*settle));
        stack.translate(0,-1.1,0);
        MODEL.swing(stack,buffers,breathe,draw,cut,follow,settle,pitch*prepare,alpha);
        stack.popPose();
    }
}
