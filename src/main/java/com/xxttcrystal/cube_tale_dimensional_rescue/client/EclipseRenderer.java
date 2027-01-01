package com.xxttcrystal.cube_tale_dimensional_rescue.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.xxttcrystal.cube_tale_dimensional_rescue.item.RescueItems;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/** EclipseScythe 1.0.0 hand and display poses, scoped to the registered starter. */
public final class EclipseRenderer {
    private static final float HAND=.060f, DROP=.041f;
    private static final float LOW=14.63248f, MID=4.9453f;
    private static final Map<ItemEntity,Float> HEADINGS=new WeakHashMap<>();

    private EclipseRenderer() {}

    private static boolean matches(ItemStack item) {
        return item.is(RescueItems.ECLIPSE_SCYTHE);
    }

    public static float armAngle(Player player, HumanoidArm arm) {
        if (player.isFallFlying() || player.isSwimming() || player.isSleeping() || player.isAutoSpinAttack()) return 0;
        ItemStack item = player.getMainArm() == arm ? player.getMainHandItem() : player.getOffhandItem();
        return matches(item) ? .641f : 0;
    }

    static final class Model {
        static final WeaponMesh SCYTHE = new WeaponMesh("eclipse/scythe");
    }

    // ReaperModel already supplies a palm-centred pose. Don't apply the player's wrist offset twice.
    static boolean mirror(ItemStack item, PoseStack pose, MultiBufferSource out, int light, int alpha, float breathe) {
        if (!matches(item)) return false;
        var grip = new Matrix4f(pose.last().pose()).rotateY(-.23f + .036f*breathe).scale(HAND, -HAND, -HAND);
        return Model.SCYTHE.draw(item, grip, out, light, OverlayTexture.NO_OVERLAY, alpha);
    }

    public static boolean drop(ItemEntity entity, PoseStack stack, MultiBufferSource out, int light) {
        if (!matches(entity.getItem())) return false;
        // Keep one heading per live item, including when the camera moves.
        float yaw = HEADINGS.computeIfAbsent(entity,
                e -> -Minecraft.getInstance().gameRenderer.getMainCamera().getYRot()*Mth.DEG_TO_RAD);
        Matrix4f m=new Matrix4f(stack.last().pose()).rotateY(yaw)
            .translate(0,.022f,0).scale(DROP).translate(0,LOW,0);
        return Model.SCYTHE.draw(entity.getItem(),m,out,light,OverlayTexture.NO_OVERLAY,255);
    }

    private static void first(Matrix4f m, float h) {
        // Keep the vanilla equip/bob transform but pivot the longer shaft through the cutting stroke.
        Minecraft mc=Minecraft.getInstance();
        Player p=mc.player;
        float t=0;
        if (p!=null) {
            boolean offhand=p.swingingArm==InteractionHand.OFF_HAND;
            boolean leftArm=(p.getMainArm()==HumanoidArm.LEFT)!=offhand;
            if ((h<0)==leftArm)
                t=Mth.clamp(p.getAttackAnim(mc.getTimer().getGameTimeDeltaPartialTick(false)),0,1);
        }
        float u=Mth.sqrt(t)*Mth.PI, swing=Mth.sin(u);
        if (t>0) {
            // Inverse of the vanilla sword rotation and dynamic offset only.
            m.rotateY(h*(Mth.PI/4)).rotateX(swing*80*Mth.DEG_TO_RAD)
             .rotateZ(h*swing*20*Mth.DEG_TO_RAD).rotateY(h*(20*Mth.sin(t*t*Mth.PI)-45)*Mth.DEG_TO_RAD)
             .translate(h*.4f*swing,-.2f*Mth.sin(2*u),.2f*Mth.sin(t*Mth.PI));
        }
        ordinaryGrip(m,h,t);
    }

    // The idle wrist and the beginning/end of each attack share a palm and orientation.
    static final float WRIST_X=.462f, WRIST_Y=-.556f, WRIST_Z=-.886f;
    static final float WRIST_ROLL=-.177f, WRIST_PITCH=.065f, WRIST_YAW=-.954f;
    static final float GRIP_SCALE=.0286f;
    static final float CARRY_ROLL=.35f, CARRY_YAW=.61f;

    static void ordinaryGrip(Matrix4f m,float h,float t) {
        float swing=Mth.sin(Mth.sqrt(t)*Mth.PI);
        float cut=Mth.sin(Mth.PI*Mth.sqrt(t)*(.72f+.28f*t));
        float load=t<.24f?Mth.sin(Mth.PI*t/.24f):0;
        float sweep=cut*cut;
        m.translate(h*(WRIST_X-.56f-.23f*sweep+.1f*load),WRIST_Y+.52f+.092f*swing+.075f*load,WRIST_Z+.72f-.09f*sweep)
         .rotateZ(h*(WRIST_ROLL+.745f*sweep-.38f*load)).rotateX(WRIST_PITCH-.68f*sweep+.17f*load)
         .rotateY(h*(WRIST_YAW-.035f*sweep)).scale(GRIP_SCALE*h,GRIP_SCALE,GRIP_SCALE);
    }

    public static boolean render(ItemStack item, ItemDisplayContext context, boolean left, PoseStack stack,
                                 MultiBufferSource out, int light, int overlay, LivingEntity wearer) {
        if (!matches(item) || context == ItemDisplayContext.GUI || context == ItemDisplayContext.NONE) return false;
        Matrix4f m=new Matrix4f(stack.last().pose());
        float h=left?-1f:1f;
        switch (context) {
            case FIRST_PERSON_LEFT_HAND, FIRST_PERSON_RIGHT_HAND -> first(m,h);
            case THIRD_PERSON_LEFT_HAND,THIRD_PERSON_RIGHT_HAND -> {
                boolean portrait=m.getScale(new Vector3f()).x>5 && Minecraft.getInstance().screen
                        instanceof net.minecraft.client.gui.screens.inventory.AbstractContainerScreen<?>;
                if (!portrait && wearer instanceof Player player && player.getMainArm()==(left?HumanoidArm.LEFT:HumanoidArm.RIGHT)
                        && EclipseSwing.third(player,item,m,out,light,overlay,h)) return true;
                float pitch=1.2566371f,roll=portrait?.05f:CARRY_ROLL;
                if (wearer instanceof Player p) {
                    float age=p.tickCount+Minecraft.getInstance().getTimer().getGameTimeDeltaPartialTick(false);
                    pitch+=h*.05f*Mth.sin(age*.067f);
                    roll+=.05f*Mth.cos(age*.09f)+armAngle(p,left?HumanoidArm.LEFT:HumanoidArm.RIGHT);
                }
                float size=portrait?.046f:HAND;
                m.translate(h*(portrait?-.024f:.028f),-.124f,.059f).rotateX(pitch).rotateZ(-roll*h)
                 .rotateY((portrait?-.65f:Mth.PI+CARRY_YAW)*h).scale(size*h,size,size);
                if (portrait) m.translate(0,5.5f,0);
            }
            case GROUND -> m.scale(DROP).translate(0,-MID,0);
            case FIXED -> m.scale(.0225f).translate(6,-MID,0);
            default -> { return false; }
        }
        return Model.SCYTHE.draw(item,m,out,light,overlay,255);
    }
}
