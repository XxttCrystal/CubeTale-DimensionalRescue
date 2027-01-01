package com.xxttcrystal.cube_tale_dimensional_rescue.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.xxttcrystal.cube_tale_dimensional_rescue.DimensionalRescue;
import com.xxttcrystal.cube_tale_dimensional_rescue.client.styx.LimbBend;
import com.xxttcrystal.cube_tale_dimensional_rescue.item.RescueItems;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.player.PlayerModelPart;
import net.minecraft.world.item.ItemStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderHandEvent;
import net.neoforged.neoforge.event.entity.player.AttackEntityEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** A left attack drives both views. A vanilla arm swing also happens on right click, mining and Reap. */
@EventBusSubscriber(modid=DimensionalRescue.MOD_ID,value=Dist.CLIENT)
public final class EclipseSwing {
    private static final float LIFT=1.8f, FINISH=6.1f, END=11.5f;
    private record Stroke(int tick, HumanoidArm arm, int slot) {}
    private static final Map<Player,Stroke> strokes=new WeakHashMap<>();
    private EclipseSwing() {}

    @SubscribeEvent(priority=EventPriority.LOWEST)
    public static void attack(AttackEntityEvent event) {
        if (event.getEntity().level().isClientSide) begin(event.getEntity());
    }

    @SubscribeEvent
    public static void miss(PlayerInteractEvent.LeftClickEmpty event) {
        if (event.getEntity().level().isClientSide) begin(event.getEntity());
    }

    static void begin(Player p) {
        if (!eligible(p)) return;
        var previous=strokes.get(p);
        if (previous!=null && p.tickCount-previous.tick<3) return;
        strokes.put(p,new Stroke(p.tickCount,p.getMainArm(),p.getInventory().selected));
    }

    private static boolean eligible(Player p) {
        return p.isAlive() && !p.isSpectator() && !p.isSwimming() && !p.isSleeping() && !p.isFallFlying()
                && !p.isAutoSpinAttack() && p.getMainHandItem().is(RescueItems.ECLIPSE_SCYTHE);
    }

    @SubscribeEvent
    public static void expire(ClientTickEvent.Post event) {
        if (strokes.isEmpty()) return;
        var world=Minecraft.getInstance().level;
        strokes.entrySet().removeIf(e -> {
            var p=e.getKey();
            var s=e.getValue();
            return p.level()!=world || !eligible(p) || p.getMainArm()!=s.arm
                    || p.getInventory().selected!=s.slot || p.tickCount-s.tick>40;
        });
    }

    private static float age(Player p,float partial) {
        var s=strokes.get(p);
        if (s==null) return -1;
        float age=(p.tickCount-s.tick)+partial;
        if (age<0 || (age>END && p.getAttackStrengthScale(partial)>=1) || !eligible(p)
                || s.arm!=p.getMainArm() || s.slot!=p.getInventory().selected) {
            strokes.remove(p);
            return -1;
        }
        return age;
    }

    private static float smooth(float x) {
        x=Mth.clamp(x,0,1);
        return x*x*(3-2*x);
    }

    // The turn leads the wrist. The weapon lags it during windup and overtakes it on the cut.
    private record Phase(float raised,float across,float speed,float settle) {
        static Phase at(float age) {
            float up=smooth(age/LIFT);
            float cut=smooth((age-LIFT)/(FINISH-LIFT));
            float back=smooth((age-FINISH)/(END-FINISH));
            return new Phase(up-back,cut-back,4*cut*(1-cut),4*back*(1-back));
        }
    }

    private record Arm(float yaw,float x,float y,float z) {
        static Arm at(float t,float h) {
            var v=Phase.at(t+.38f*smooth(t/1.5f));
            return new Arm(h*(.51f*v.raised-1.18f*v.across),
                    -.31416f-1.38f*v.raised+.53f*v.across+.26f*v.settle,
                    h*(.98f*v.raised-1.98f*v.across),
                    h*(.641f-.37f*v.raised-.54f*v.across-.23f*v.speed));
        }
        Matrix4f hand(float h) {
            // PlayerModel.translateToHand followed by ItemInHandLayer. The slim-arm and
            // crouch offsets are constant, so they stay in the unanimated parent frame.
            return new Matrix4f().translation(-h*.3125f*Mth.cos(yaw),0,h*.3125f*Mth.sin(yaw))
                    .rotateZYX(z,y,x).rotateX(-Mth.HALF_PI).rotateY(Mth.PI)
                    .translate(h/16,.125f,-.625f);
        }
    }

    public static void pose(Player p,PlayerModel<?> model,float modelAge) {
        float t=age(p,modelAge-p.tickCount);
        if (t<0 || t>=END) return;
        boolean right=p.getMainArm()==HumanoidArm.RIGHT;
        float h=right?1:-1;
        Arm a=Arm.at(t,h);
        float weight=smooth(t/.7f)*smooth((END-t)/1.4f);
        var hand=right?model.rightArm:model.leftArm;
        var spare=right?model.leftArm:model.rightArm;
        hand.setRotation(a.x,a.y,a.z);
        model.body.yRot=a.yaw;
        model.rightArm.x=-5*Mth.cos(a.yaw);
        model.rightArm.z=5*Mth.sin(a.yaw);
        model.leftArm.x=-model.rightArm.x;
        model.leftArm.z=-model.rightArm.z;
        if (p.getOffhandItem().isEmpty()) {
            spare.xRot=Mth.lerp(weight,spare.xRot,-.25f-.56f*a.yaw*h);
            spare.zRot=Mth.lerp(weight,spare.zRot,-h*(.31f+.14f*Phase.at(t).speed));
            spare.yRot=Mth.lerp(weight,spare.yRot,.64f*a.yaw);
        }
        model.rightSleeve.copyFrom(model.rightArm);
        model.leftSleeve.copyFrom(model.leftArm);
        model.jacket.copyFrom(model.body);
    }

    private static Matrix4f firstPose(Matrix4f root,float h,float t) {
        var f=Phase.at(t);
        float lift=f.raised, cut=f.across, contact=f.speed;
        float scale=Mth.lerp(lift,EclipseRenderer.GRIP_SCALE,.0298f);
        return new Matrix4f(root)
                .translate(h*(Mth.lerp(lift,EclipseRenderer.WRIST_X,.742f)-1.066f*cut+.052f*contact),
                        Mth.lerp(lift,EclipseRenderer.WRIST_Y,-.36f)+.165f*contact+.11f*cut-.154f*f.settle,
                        Mth.lerp(lift,EclipseRenderer.WRIST_Z,-.962f)-.12f*contact+.07f*cut)
                .rotateZ(h*(Mth.lerp(lift,EclipseRenderer.WRIST_ROLL,-.325f)+1.57f*cut+.033f*contact))
                .rotateX(Mth.lerp(lift,EclipseRenderer.WRIST_PITCH,.18f)-.48f*cut-.36f*contact)
                .rotateY(h*(Mth.lerp(lift,EclipseRenderer.WRIST_YAW,-.43f)-.2f*cut+.33f*contact))
                .scale(h*scale,scale,scale);
    }

    private static Matrix4f worldPose(Matrix4f root,float h,float t) {
        var f=Phase.at(t);
        // Lock the handle to the palm, then turn the blade about the grip in body space.
        var palm=Arm.at(t,h).hand(h).transformPosition(new Vector3f(.028f*h,-.124f,.059f));
        return new Matrix4f(root).translate(palm)
                .rotateZ(h*(Mth.lerp(f.raised,-EclipseRenderer.CARRY_ROLL,.15f)+.11f*f.speed))
                .rotateY(h*(1.17f*f.raised-2.62f*f.across+.3f*f.speed))
                .rotateX(Mth.PI+1.06f*f.raised+.66f*f.across-.04f*f.speed)
                .rotateY(h*(Mth.lerp(f.raised,EclipseRenderer.CARRY_YAW,-.29f)+.66f*f.across+.36f*f.speed))
                .scale(h*.060f,.060f,.060f);
    }

    @SubscribeEvent
    public static void first(RenderHandEvent event) {
        if (event.getHand()!=InteractionHand.MAIN_HAND || !event.getItemStack().is(RescueItems.ECLIPSE_SCYTHE)) return;
        var mc=Minecraft.getInstance();
        var p=mc.player;
        if (p==null || mc.getCameraEntity()!=p || p.isScoping() || p.isHandsBusy()) return;
        float t=age(p,event.getPartialTick());
        if (!p.getMainHandItem().is(RescueItems.ECLIPSE_SCYTHE)) return;
        float h=p.getMainArm()==HumanoidArm.RIGHT?1:-1;
        var root=event.getPoseStack().last().pose();
        Matrix4f local;
        if (t<0 || t>=END && p.swinging) {
            // Keep the original non-attack pose including real equip and item-use animation.
            local=new Matrix4f().translation(.56f*h,-.52f-.60f*event.getEquipProgress(),-.72f);
            EclipseRenderer.ordinaryGrip(local,h,event.getSwingProgress());
        } else local=firstPose(new Matrix4f(),h,t);
        Matrix4f blade=new Matrix4f(root).mul(local);
        if (!draw(event.getItemStack(),root,blade,event.getMultiBufferSource(),event.getPackedLight(),
                OverlayTexture.NO_OVERLAY,h,t,true)) return;
        if (!p.isInvisible()) grip(event,h,local.getTranslation(new Vector3f()));
        event.setCanceled(true);
    }

    // Place the actual player's skin on the handle, including the second layer if enabled.
    // Do not run PlayerModel.setupAnim again inside a render pass or change shared limb poses.
    private static void grip(RenderHandEvent event,float h,Vector3f palm) {
        var mc=Minecraft.getInstance();
        var p=mc.player;
        if (!(mc.getEntityRenderDispatcher().getRenderer(p) instanceof PlayerRenderer renderer)) return;
        var model=renderer.getModel();
        var arm=h>0?model.rightArm:model.leftArm;
        var sleeve=h>0?model.rightSleeve:model.leftSleeve;
        var skin=event.getMultiBufferSource().getBuffer(RenderType.entityTranslucent(p.getSkin().texture()));
        var pose=event.getPoseStack();
        var direction=new Vector3f(palm).sub(.48f*h,-.72f,-.04f).normalize();
        pose.pushPose();
        try {
            pose.translate(palm.x,palm.y,palm.z);
            pose.mulPose(new Quaternionf().rotationTo(0,1,0,direction.x,direction.y,direction.z));
            pose.scale(-.61f,.91f,.61f);
            pose.translate(h*.0625f,-.52f,0);
            skinLayer(event,skin,arm);
            if (p.isModelPartShown(h>0?PlayerModelPart.RIGHT_SLEEVE:PlayerModelPart.LEFT_SLEEVE))
                skinLayer(event,skin,sleeve);
        } finally { pose.popPose(); }
    }

    private static void skinLayer(RenderHandEvent event,VertexConsumer skin,ModelPart part) {
        var saved=part.storePose();
        var joint=(LimbBend.Part)(Object)part;
        var bend=joint.styx$joint();
        try {
            joint.styx$joint(null);
            part.loadPose(PartPose.ZERO);
            part.render(event.getPoseStack(),skin,event.getPackedLight(),OverlayTexture.NO_OVERLAY);
        } finally {
            part.loadPose(saved);
            joint.styx$joint(bend);
        }
    }

    static boolean third(Player p,ItemStack stack,Matrix4f hand,MultiBufferSource out,int light,int overlay,float h) {
        float t=age(p,Minecraft.getInstance().getTimer().getGameTimeDeltaPartialTick(false));
        if (t<0 || t>=END) return false;
        // Remove just the current limb's transform. All trail samples then share the same
        // entity scale and camera, even during a pan or a first/third-person switch.
        Matrix4f root=new Matrix4f(hand).mul(Arm.at(t,h).hand(h).invert());
        return draw(stack,root,worldPose(root,h,t),out,light,overlay,h,t,false);
    }

    private static boolean draw(ItemStack stack,Matrix4f root,Matrix4f blade,MultiBufferSource out,int light,int overlay,
                                float h,float t,boolean first) {
        if (!EclipseRenderer.Model.SCYTHE.draw(stack,blade,out,light,overlay,255)) return false;
        if (ReaperLight.ready() && t>LIFT && t<FINISH+3.35f)
            trail(root,out.getBuffer(ReaperLight.EFFECT),h,t,first);
        return true;
    }

    // Inner cutting edge in EclipseScythe.glb coordinates, from the hook toward the ring.
    private static final float[] EDGE={
            -19.7265f,8.62f, -18.50f,10.39f, -17.30f,11.59f, -15.90f,12.72f, -14.39f,13.81f,
            -12.82f,14.70f, -11.15f,15.52f, -9.26f,16.24f, -7.28f,16.79f, -5.47f,17.06f, -3.93f,17.23f
    };

    private static void trail(Matrix4f root,VertexConsumer vc,float h,float t,boolean first) {
        // Re-evaluate a short length of the rigid cutting edge, independent of actual FPS.
        float life=first?2.85f:3.35f;
        float start=Math.max(LIFT,t-life), end=Math.min(t,FINISH);
        if (start>=end) return;
        int steps=first?20:26;
        Matrix4f prev=first?firstPose(root,h,start):worldPose(root,h,start);
        var view=RenderSystem.getModelViewMatrix();
        // The edge itself can be seen exactly end-on. Sweep a narrow luminous core and two
        // finer filaments through three separate points of the actual metal, still depth-tested.
        var eye=new Matrix4f(view).invert().transformPosition(new Vector3f());
        float width=(first?.078f:.185f)*root.getScale(new Vector3f()).x;
        float fade=smooth((t-LIFT)/.63f)*smooth((FINISH+life-t)/1.75f);
        var tip=new ThreadLine(0,width,fade);
        var barb=new ThreadLine(6,width*.54f,fade*.72f);
        var heel=new ThreadLine(14,width*.37f,fade*.55f);
        float old=(t-start)/life;
        for (int i=1;i<=steps;i++) {
            float sample=Mth.lerp((float)i/steps,start,end);
            Matrix4f next=first?firstPose(root,h,sample):worldPose(root,h,sample);
            float since=(t-sample)/life;
            for (int j=0;j<EDGE.length-2;j+=2) {
                edge(vc,prev,j,old);
                edge(vc,next,j,since);
                edge(vc,next,j+2,since);
                edge(vc,prev,j+2,old);
            }
            tip.join(vc,prev,next,eye,old,since);
            barb.join(vc,prev,next,eye,old,since);
            heel.join(vc,prev,next,eye,old,since);
            old=since;
            prev=next;
        }
    }

    private static void edge(VertexConsumer vc,Matrix4f pose,int j,float u) {
        vc.addVertex(pose,EDGE[j],EDGE[j+1],0).setUv(38+u,(float)j/(EDGE.length-2)).setColor(-1);
    }

    private static final class ThreadLine {
        private final Vector3f a=new Vector3f(), b=new Vector3f(), normal=new Vector3f();
        private final Vector3f prev=new Vector3f(), ray=new Vector3f();
        private final int j,rgba;
        private final float radius;

        ThreadLine(int j,float radius,float opacity) {
            this.j=j;
            this.radius=radius;
            this.rgba=((int)(255*opacity)<<24)|0xffffff;
        }

        void join(VertexConsumer v,Matrix4f from,Matrix4f to,Vector3f eye,float u0,float u1) {
            from.transformPosition(a.set(EDGE[j],EDGE[j+1],0));
            to.transformPosition(b.set(EDGE[j],EDGE[j+1],0));
            // Limit the width in model space. Reproject only its cross-section toward the viewer.
            normal.set(b).sub(a).cross(ray.set(eye).sub(a));
            if (normal.lengthSquared()<1.e-12f) return;
            normal.normalize();
            if (prev.lengthSquared()==0) prev.set(normal);
            if (prev.dot(normal)<0) normal.negate();
            point(v,a,prev,u0,-1);
            point(v,b,normal,u1,-1);
            point(v,b,normal,u1,1);
            point(v,a,prev,u0,1);
            prev.set(normal);
        }

        private void point(VertexConsumer v,Vector3f p,Vector3f n,float u,int side) {
            float size=side*radius*(1-.83f*u);
            v.addVertex(p.x+size*n.x,p.y+size*n.y,p.z+size*n.z)
                    .setUv(40+u,side<0?0:1).setColor(rgba);
        }
    }
}
