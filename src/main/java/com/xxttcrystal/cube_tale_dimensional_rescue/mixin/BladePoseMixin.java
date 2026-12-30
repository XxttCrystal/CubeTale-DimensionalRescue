package com.xxttcrystal.cube_tale_dimensional_rescue.mixin;

import com.xxttcrystal.cube_tale_dimensional_rescue.client.BladeScene;
import com.xxttcrystal.cube_tale_dimensional_rescue.client.ice.IceScenes;
import com.xxttcrystal.cube_tale_dimensional_rescue.client.styx.DragonPose;
import com.xxttcrystal.cube_tale_dimensional_rescue.client.bingtang.MedicalRenderer;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(HumanoidModel.class)
abstract class BladePoseMixin {
    @Unique private PartPose[] rescue$saved;
    @Unique private ModelPart[] rescue$parts(){var model=(HumanoidModel<?>)(Object)this;return new ModelPart[]{model.head,model.hat,model.body,model.rightArm,model.leftArm,model.rightLeg,model.leftLeg};}
    @Inject(method="setupAnim(Lnet/minecraft/world/entity/LivingEntity;FFFFF)V",at=@At("HEAD"))
    private void rescue$restore(LivingEntity entity,float walk,float speed,float age,float yaw,float pitch,CallbackInfo ci){
        if(rescue$saved==null)return;
        DragonPose.reset((HumanoidModel<?>)(Object)this);
        var parts=rescue$parts();for(int i=0;i<parts.length;i++)parts[i].loadPose(rescue$saved[i]);rescue$saved=null;
    }
    @Inject(method="setupAnim(Lnet/minecraft/world/entity/LivingEntity;FFFFF)V",at=@At("TAIL"))
    private void rescue$blades(LivingEntity entity,float walk,float speed,float age,float yaw,float pitch,CallbackInfo ci){
        boolean ice = IceScenes.posing(entity);
        boolean dragon = DragonPose.active(entity);
        boolean blades=BladeScene.posing(entity);
        boolean medic = MedicalRenderer.held(entity);
        if (!medic && !dragon && !ice && !blades && !DragonPose.drawing(entity)) return;
        var parts = rescue$parts();
        rescue$saved = new PartPose[parts.length];
        for (int i = 0; i < parts.length; i++) rescue$saved[i] = parts[i].storePose();
        if (dragon) DragonPose.pose((HumanoidModel<?>)(Object)this, entity, age - entity.tickCount);
        else if (ice) IceScenes.pose((HumanoidModel<?>)(Object)this, entity, age - entity.tickCount);
        else if (blades) BladeScene.pose((HumanoidModel<?>)(Object)this, entity, age - entity.tickCount);
        else if (medic) MedicalRenderer.pose((HumanoidModel<?>)(Object)this, entity, age - entity.tickCount);
        else DragonPose.pose((HumanoidModel<?>)(Object)this, entity, age - entity.tickCount);
    }
}
