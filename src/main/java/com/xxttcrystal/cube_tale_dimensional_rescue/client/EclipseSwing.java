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

/** Both palms drive one rigid shaft. Melee and the bell use the same cutting stroke. */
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

    // Model space has +Y down and -Z forward. The forward hand leads, the rear hand
    // pulls the butt across the hip. Rotate the shoulders first, then accelerate the edge.
    private record Arm(float yaw,float x,float y) {
        static Arm at(float t,float h,boolean lead) {
            var v=Phase.at(t);
            float turn=h*(.16f+.38f*v.raised-1.18f*v.across);
            float roll=h*(.08f+.28f*v.raised-1.10f*v.across);
            return lead ? new Arm(turn,-1.14f-.36f*v.raised+.48f*v.across-.04f*v.speed,roll-.23f*h)
                        : new Arm(turn,-.68f-.21f*v.raised+.28f*v.across-.25f*v.speed,roll+.56f*h);
        }
        Matrix4f shoulder(float h) {
            return new Matrix4f().translation(-h*.3125f*Mth.cos(yaw),0,h*.3125f*Mth.sin(yaw))
                    .rotateY(y).rotateX(x);
        }
        Vector3f palm(float h) {
            return shoulder(h).transformPosition(new Vector3f(0,.54f,0));
        }
        Matrix4f hand(float h) {
            return shoulder(h).rotateX(-Mth.HALF_PI).rotateY(Mth.PI).translate(h/16,.125f,-.625f);
        }
    }

    public static void pose(Player p,PlayerModel<?> model,float modelAge) {
        if (!eligible(p)) return;
        float t=age(p,modelAge-p.tickCount);
        boolean right=p.getMainArm()==HumanoidArm.RIGHT;
        float h=right?1:-1;
        Arm a=Arm.at(t,h,true), b=Arm.at(t,h,false);
        var hand=right?model.rightArm:model.leftArm;
        var spare=right?model.leftArm:model.rightArm;
        hand.setRotation(a.x,a.y,0);
        model.body.yRot=a.yaw;
        model.rightArm.x=-5*Mth.cos(a.yaw);
        model.rightArm.z=5*Mth.sin(a.yaw);
        model.leftArm.x=-model.rightArm.x;
        model.leftArm.z=-model.rightArm.z;
        if (p.getOffhandItem().isEmpty()) spare.setRotation(b.x,b.y,0);
        model.rightSleeve.copyFrom(model.rightArm);
        model.leftSleeve.copyFrom(model.leftArm);
        model.jacket.copyFrom(model.body);
    }

    // The shaft is the local Y axis and the inner cutting edge points towards -X.
    // Solve the frame from the two grip points, so both hands stay on the wood at every angle.
    private static Matrix4f shaft(Matrix4f root,Vector3f front,Vector3f rear,float h,float scale,boolean first) {
        var origin=new Vector3f(front).lerp(rear,.48f);
        var y=new Vector3f(front).sub(rear).normalize();
        var x=new Vector3f(y).cross(0,first?1:-1,0).normalize().mul(h);
        var z=new Vector3f(x).cross(y).mul(h);
        return new Matrix4f(root).translate(origin).mul(new Matrix4f().set(
                x.x,x.y,x.z,0, y.x,y.y,y.z,0, z.x,z.y,z.z,0, 0,0,0,1))
                .rotateY((first?.20f:.08f)*h).scale(scale);
    }

    private static Vector3f firstPalm(float h,float t,boolean lead) {
        var f=Phase.at(t);
        float pull=f.raised,cut=f.across,impact=f.speed;
        return lead ? new Vector3f(h*(.252f+.205f*pull-.65f*cut),-.268f+.088f*pull-.133f*cut,
                                       -.875f+.082f*pull-.12f*impact-.054f*cut)
                    : new Vector3f(h*(-.238f+.16f*pull-.115f*cut),-.341f+.066f*pull-.052f*cut,
                                       -.636f-.035f*pull+.063f*cut);
    }

    private static Matrix4f firstPose(Matrix4f root,float h,float t) {
        return shaft(root,firstPalm(h,t,true),firstPalm(h,t,false),h,.048f,true);
    }

    private static Matrix4f worldPose(Matrix4f root,float h,float t) {
        return shaft(root,Arm.at(t,h,true).palm(h),Arm.at(t,h,false).palm(-h),h,.060f,false);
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
        var root=new Matrix4f(event.getPoseStack().last().pose());
        float equip=-.62f*event.getEquipProgress();
        float cast=t<0 ? Mth.sin(event.getSwingProgress()*Mth.PI) : 0;
        // Lower both palms and the sampled blade path as a unit, including left-handed play.
        float raise=equip-.142f+.048f*cast, thrust=-.110f-.15f*cast;
        root.translate(0,raise,thrust);
        if (!draw(event.getItemStack(),root,firstPose(root,h,t),event.getMultiBufferSource(),event.getPackedLight(),
                OverlayTexture.NO_OVERLAY,h,t,true)) return;
        if (!p.isInvisible()) {
            grip(event,h,firstPalm(h,t,true).add(0,raise,thrust));
            if (p.getOffhandItem().isEmpty()) grip(event,-h,firstPalm(h,t,false).add(0,raise,thrust));
        }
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
        if (!eligible(p)) return false;
        // Remove just the current limb's transform. All trail samples then share the same
        // entity scale and camera, even during a pan or a first/third-person switch.
        Matrix4f root=new Matrix4f(hand).mul(Arm.at(t,h,true).hand(h).invert());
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
