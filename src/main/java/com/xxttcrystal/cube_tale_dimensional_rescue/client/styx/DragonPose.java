package com.xxttcrystal.cube_tale_dimensional_rescue.client.styx;

import com.mojang.blaze3d.vertex.PoseStack;
import com.xxttcrystal.cube_tale_dimensional_rescue.white.WhiteMage;
import com.xxttcrystal.cube_tale_dimensional_rescue.white.WhitePassives;
import com.xxttcrystal.cube_tale_magic_lib.client.spell.ClientSpellState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/** Shared archery pose. The spell marker also works with empty hands. */
public final class DragonPose {
    private DragonPose() {}

    public static boolean active(LivingEntity owner) {
        return owner instanceof Player && owner.isAlive()
                && ClientSpellState.marker(owner).map(m -> m.spell() == WhiteMage.ARROW.get()).orElse(false);
    }

    static float age(LivingEntity owner, float partial) {
        return ClientSpellState.marker(owner)
                .map(m -> (float)m.progressAt(owner.level().getGameTime(), partial)).orElse(0f);
    }

    static float ease(float t) {
        t = Mth.clamp(t, 0, 1);
        return t*t*(3-2*t);
    }

    private static void limb(ModelPart part, float t, float x, float y, float z, float pitch, float yaw, float roll) {
        part.setPos(Mth.lerp(t, part.x, x), Mth.lerp(t, part.y, y), Mth.lerp(t, part.z, z));
        part.setRotation(Mth.lerp(t, part.xRot, pitch), Mth.lerp(t, part.yRot, yaw), Mth.lerp(t, part.zRot, roll));
    }

    public static boolean drawing(LivingEntity p) {
        return p instanceof Player && p.isUsingItem() && Styx.marked(p.getUseItem());
    }

    public static void reset(HumanoidModel<?> m) {
        LimbBend.set(m.rightLeg,null);
        LimbBend.set(m.leftLeg,null);
        LimbBend.set(m.rightArm,null);
        LimbBend.set(m.leftArm,null);
    }

    // Express every offset in the archer's aiming frame (model pixels, forward = -Z).
    // Vanilla can rotate the body independently of the head while walking or turning.
    private record Draw(float age,float raise,float pull,float side,float drop,float size,
                        float frame,float yaw,float pitch,boolean giant) {
        static Draw of(LivingEntity p,float partial,float yaw,float pitch,boolean giant) {
            float t=giant?DragonPose.age(p,partial):p.getTicksUsingItem()+partial;
            float raise=ease(t/(giant?10:5)), pull=ease(t/(giant?50:20));
            float side=p.getMainArm()==HumanoidArm.RIGHT ? 1 : -1;
            if(!giant && p.getUsedItemHand()==InteractionHand.OFF_HAND)side=-side;
            float drop=giant && p.onGround() && !p.isPassenger()?4f:p.isCrouching()?2.6f:0;
            // A larger bow reaches the cheek sooner along the supplied draw animation.
            float frame=.12f+(giant?.58f:1.24f)*Math.min(1,t/(giant?50:20));
            return new Draw(t,raise,pull,side,drop,giant?.68f+.34f*raise:.648f,frame,yaw,pitch,giant);
        }

        BowRig rig(Stage model) {
            return new BowRig(side,yaw,pitch,drop*raise,raise,pull,giant,size,model.nockPosition(frame));
        }
        Vector3f at(float x,float y,float z) {
            return new Vector3f(x,y,z).rotateY(yaw);
        }
    }

    /** Two-segment arm for other weapons with a fixed palm contact, in model pixels. */
    public static void reach(ModelPart part, Vector3f shoulder, Vector3f contact, float side, float length) {
        arm(part, BowRig.arm(new Vector3f(shoulder).add(0,-1.85f,.35f),
                new Vector3f(contact).add(0,-1.85f,.35f), new Vector3f(-side,.95f,.2f), length, 0, 0));
    }

    private static void arm(ModelPart part,BowRig.Arm arm) {
        var p=arm.shoulder();
        var r=arm.rotation();
        part.setPos(p.x,p.y,p.z);
        part.setRotation(r.x,r.y,r.z);
        LimbBend.set(part,new LimbBend(arm.pivot(),arm.bend()));
    }

    public static void pose(HumanoidModel<?> m,LivingEntity p,float partial) {
        boolean giant=active(p);
        Draw d=Draw.of(p,partial,m.head.yRot,m.head.xRot,giant);
        Stage model=Stage.get();
        if(model==null)return;
        float yaw=d.yaw, sign=d.side, low=d.drop, t=d.raise;
        BowRig rig=d.rig(model);
        float angle=rig.turn-yaw;
        Vector3f center=d.at(0,low,-.35f);
        limb(m.body,t,center.x,center.y,center.z,-.035f,rig.turn,0);
        Vector3f face=d.at(0,low-.25f,-.55f);
        limb(m.head,t,face.x,face.y,face.z,d.pitch,yaw,0);
        m.hat.copyFrom(m.head);
        boolean left=sign>0;
        if(!p.isPassenger() && p.onGround()){
            ModelPart front=left?m.leftLeg:m.rightLeg, back=left?m.rightLeg:m.leftLeg;
            float hip=giant?.36f:angle*sign*.62f;
            Vector3f lead=d.at(sign*1.9f*Mth.cos(hip),12+low,-1.9f*Mth.sin(hip));
            Vector3f rear=d.at(-sign*1.9f*Mth.cos(hip),12+low,1.9f*Mth.sin(hip));
            if(giant){
                // The rear knee is planted 2 px above the floor, with the shin lying back.
                // The forward foot stays close to the sight line, on the grip side.
                limb(front,t,lead.x,lead.y,lead.z,-1.16f,yaw-.19f*sign,0);
                limb(back,t,rear.x,rear.y,rear.z,-.10f,yaw-.15f*sign,0);
                LimbBend.set(front,new LimbBend(6,.34f*t));
                LimbBend.set(back,new LimbBend(6,(Mth.HALF_PI+.10f)*t));
            }else if(!p.isCrouching()){
                limb(front,t,lead.x,lead.y,lead.z,front.xRot*.65f-.12f,yaw+.14f*sign,-.09f*sign);
                limb(back,t,rear.x,rear.y,rear.z,back.xRot*.65f+.12f,yaw+.58f*sign,.09f*sign);
            }
        }
        arm(left?m.leftArm:m.rightArm,rig.push);
        arm(left?m.rightArm:m.leftArm,rig.draw);
    }

    public static boolean hands(LivingEntity p,PoseStack stack,MultiBufferSource buffers,int light,
                                float partial,float yaw,float pitch) {
        boolean giant=active(p);
        if(!giant && !drawing(p))return false;
        Stage model=Stage.get();
        if(model==null || WhitePassives.hidden(Minecraft.getInstance().player,p))return true;
        Draw d=Draw.of(p,partial,yaw*Mth.DEG_TO_RAD,pitch*Mth.DEG_TO_RAD,giant);
        Matrix4f mat=new Matrix4f(stack.last().pose()).scale(1/16f).mul(d.rig(model).bow);
        model.held(mat,buffers,light,d.frame,true,false,giant,giant?d.age:Styx.spin(p,partial));
        return true;
    }
}
