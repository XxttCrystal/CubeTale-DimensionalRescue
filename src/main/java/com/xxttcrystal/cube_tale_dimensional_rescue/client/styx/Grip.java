package com.xxttcrystal.cube_tale_dimensional_rescue.client.styx;

import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.common.ModConfigSpec;
import net.neoforged.neoforge.common.NeoForge;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/** Client-only poses. The sight line and all vanilla projectile physics are unchanged. */
final class Grip {
    private static final ModConfigSpec.IntValue selection;
    private static final ModConfigSpec spec;
    private static KeyMapping cycle;
    static {
        ModConfigSpec.Builder builder=new ModConfigSpec.Builder();
        selection=builder.comment("First person: 0 canted, 1 raised, 2 side profile").defineInRange("grip",0,0,2);
        spec=builder.build();
    }
    static void init(IEventBus events,ModContainer container){
        container.registerConfig(ModConfig.Type.CLIENT,spec);
        events.addListener(Grip::register);
        NeoForge.EVENT_BUS.addListener(Grip::input);
    }
    private static void register(RegisterKeyMappingsEvent event){
        cycle=new KeyMapping("key.styx.grip",-1,KeyMapping.CATEGORY_MISC);
        event.register(cycle);
    }
    private static void input(ClientTickEvent.Post event){
        var mc=Minecraft.getInstance();
        if(cycle==null)return;
        while(cycle.consumeClick()){
            var p=mc.player;
            if(mc.screen!=null||p==null||!Styx.marked(p.getMainHandItem())&&!Styx.marked(p.getOffhandItem()))continue;
            select((selection.get()+1)%3);
            p.displayClientMessage(Component.translatable("styx.grip."+selection.get()),true);
        }
    }
    static void select(int which){selection.set(which);selection.save();}
    // The carry position is relative to the camera. The aimed position follows the arrow.
    // Angles are in radians, distances are in eye space before the hand projection.
    private record GripStyle(float yaw, float wrist, float bank, float right, float down,
                             float aimYaw, float aimWrist, float aimBank, float gap, float clearance) {}
    // Move the tip along the projected shaft to keep its extension on the crosshair.
    private static final float REST_BANK=.730f-8f*Mth.DEG_TO_RAD;
    private static final GripStyle CANTED=new GripStyle(.411f,-.190f,REST_BANK,.544f,.216f,
        .315f,-.215f,.285f,.646f,0f);
    private static final float TIP_DEPTH=1.7792503f;
    private static final GripStyle[] styles={
        CANTED,
        new GripStyle(1.540f,-.295f,.470f,.665f,.146f, .860f,-.602f,.185f,.625f,.115f),
        new GripStyle(1.510f, .200f,.520f,.726f,.155f,1.040f, .160f,.145f,.588f,0f)
    };
    private static final float SCALE=.0288f; // bow, string, nocked arrow and effects share one transform
    private record Framing(float zoom, float pan, float lower) {}
    private static final Framing[] FRAMES={
        new Framing(1.42f,.303f,0f),
        new Framing(1.52f,.157f,.057f),
        new Framing(1.52f,.157f,.022f)
    };
    private static final float SLOPE=.032f, LENGTH=1018f/27f;
    private static float ease(float t){
        t=Mth.clamp(t,0f,1f);
        return t*t*(3f-2f*t);
    }
    private record Pose(float x,float y,float z,float yaw,float wrist,float bank,float stability){
        Matrix4f orientation(float flip){
            return new Matrix4f().rotateZ(-flip*bank)
                .rotateY(Mth.HALF_PI+flip*yaw)
                .rotateX(flip*wrist)
                .rotateZ((float)Math.atan(SLOPE)).scale(SCALE,SCALE,SCALE*flip);
        }
        Pose blend(Pose b,float f){
            if(f<=0)return this;
            if(f>=1)return b;
            return new Pose(Mth.lerp(f,x,b.x), Mth.lerp(f,y,b.y), Mth.lerp(f,z,b.z),
                Mth.lerp(f,yaw,b.yaw), Mth.lerp(f,wrist,b.wrist), Mth.lerp(f,bank,b.bank),Mth.lerp(f,stability,b.stability));
        }
    }

    // Per player, per hand. A release starts at the last displayed wrist position,
    // including a partial draw. A second press during lowering picks up there.
    static final class Motion {
        private Pose last,from;
        private boolean pulling;
        private int changed,seen=-1000;
        private float subTick;
        private int style=-1;
        private float side;
        private Pose advance(Pose target,boolean using,int tick,float part,int grip,float flip){
            if(tick<seen||tick-seen>10||style!=grip||side!=flip){
                last=from=null;
                pulling=using;
                style=grip;
                side=flip;
            }
            seen=tick;
            if(using!=pulling){
                // Normal draws already have an authored lift curve.
                from=using&&from==null?null:last;
                changed=tick;
                subTick=part;
                pulling=using;
            }
            if(from!=null){
                float age=tick-changed+part-subTick;
                float f=using?ease(age/5f):ease((age-1.6f)/7f);
                target=from.blend(target,f);
                if(f>=1f)from=null;
            }
            return last=target;
        }
    }

    private static Pose solve(Matrix4f eye,GripStyle style,float ticks,float draw,float nockX,
                              float flip,float aspect){
        // Turn the wrist, bring the grip up and in, then let the last bit of
        // string travel settle the sight. No periodic sway at full draw.
        float level=style==CANTED?ease(ticks/6.5f):.90f*ease(ticks/6.5f)+.10f*draw;
        float turn=.82f*ease(ticks/8.5f)+.18f*draw;
        float reach=ease(ticks/11.5f);
        float margin=1.04f*Math.max(0f,(2.36f-.36f*draw*reach)/aspect-1f);
        float depth=(style==CANTED?Mth.lerp(reach*draw,1.4f,1.310226f):1.42f+style.clearance)+margin;
        Pose carry=new Pose(flip*style.right*depth*Math.min(1f,aspect/(3440f/1400f)),
            -(style.down-(style==CANTED?.022f*4f*reach*(1f-reach):0f))*depth,-depth,Mth.lerp(turn,style.yaw,style.aimYaw),
            Mth.lerp(turn,style.wrist,style.aimWrist),Mth.lerp(level,style.bank,style.aimBank),reach);
        if(reach<=0f)return carry;

        // Solve in eye space. Transform the actual nock and arrow axis as a pair
        // so neither the nock nor the light rings can float off the bowstring.
        Vector3f axis=new Vector3f(1,-SLOPE,0).normalize();
        Vector3f tip=new Vector3f(nockX,.04177778f-SLOPE*nockX,1.962963f).fma(LENGTH,axis);
        // Vanilla adds camera lag and walking bob to the hand matrix. Cancel
        // only the local bow's share as it comes up, before solving the sight.
        if(reach>=1f)eye.identity();
        else eye.lerp(new Matrix4f(),reach);
        Matrix4f toEye=new Matrix4f(eye).translate(carry.x,carry.y,carry.z).mul(carry.orientation(flip));
        toEye.transformPosition(tip);
        toEye.transformDirection(axis);
        float len=(float)Math.hypot(axis.x,axis.y);
        if(len<1e-5f)return carry;
        // Offset along the projected shaft. Both axes must move together to
        // keep the sight line through the crosshair as the bow moves right.
        float gap=style.gap;
        if(style==CANTED)gap*=-tip.z/(TIP_DEPTH+1.04f*Math.max(0f,2f/aspect-1f));
        Vector3f delta=new Vector3f(-tip.x-axis.x*gap/len,-tip.y-axis.y*gap/len,0);
        new Matrix4f(eye).invert().transformDirection(delta);
        return new Pose(carry.x+delta.x*reach,carry.y+delta.y*reach,carry.z+delta.z*reach,
                        carry.yaw,carry.wrist,carry.bank,reach);
    }
    static void orient(Matrix4f mat,Motion motion,int tick,float part,float held,float draw,
                       float nockX,float flip,float swing,float equip,float aspect,boolean using){
        int grip=selection.get();
        Matrix4f eye=new Matrix4f(RenderSystem.getModelViewMatrix()).mul(mat);
        Pose target=solve(eye,styles[grip],held,draw,nockX,flip,aspect);
        Pose p=motion.advance(target,using,tick,part,grip,flip);
        // Inverse model-view keeps the locked pose in camera space. Blending
        // the same weight on lowering also handles a quick release and redraw.
        if(p.stability>0f){
            Matrix4f locked=new Matrix4f(RenderSystem.getModelViewMatrix()).invert();
            if(p.stability>=1f)mat.set(locked);
            else mat.lerp(locked,p.stability);
        }
        mat.translate(p.x-.14f*flip*swing,p.y-.6f*equip,p.z)
           .rotateY(flip*.33f*swing).rotateZ(-.29f*swing).mul(p.orientation(flip));

        // Reframe the whole hand in eye space like a longer lens. Changing only
        // model scale would pull the near string past the camera on full draw.
        // Mirror the idle offset and ease it out as the sight solver takes over.
        Framing frame=FRAMES[grip];
        // Enlarge by 17% around the projected wrist instead of pushing the tips offscreen.
        float zoom=frame.zoom*1.17f;
        float pan=(frame.pan*(1f-p.stability)-.17f*Mth.lerp(p.stability,.835f,.59f))*Math.min(1f,aspect/(16f/9f));
        float lower=frame.lower*(1f-p.stability)-.17f*Mth.lerp(p.stability,.25f,.12f);
        Matrix4f view=RenderSystem.getModelViewMatrix();
        Matrix4f lens=new Matrix4f().scale(zoom,zoom,1f).m20(-flip*pan).m21(lower);
        mat.mulLocal(new Matrix4f(view).invert().mul(lens).mul(view));
    }
}
