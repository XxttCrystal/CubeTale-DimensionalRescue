package com.xxttcrystal.cube_tale_dimensional_rescue.mixin.styx;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.xxttcrystal.cube_tale_dimensional_rescue.client.styx.LimbBend;
import java.util.List;
import net.minecraft.client.model.geom.ModelPart;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ModelPart.class)
abstract class LimbMixin implements LimbBend.Part {
    @Shadow @Final private List<ModelPart.Cube> cubes;
    @Unique private LimbBend styx$bend;
    @Override public void styx$joint(LimbBend value){styx$bend=value;}
    @Override public LimbBend styx$joint(){return styx$bend;}

    // Sleeves, trousers, vanilla armor and trims inherit the same joint.
    @Inject(method="copyFrom",at=@At("TAIL"))
    private void styx$copy(ModelPart source,CallbackInfo ci){
        styx$bend=((LimbBend.Part)(Object)source).styx$joint();
    }

    @Inject(method="compile",at=@At("HEAD"),cancellable=true)
    private void styx$draw(PoseStack.Pose pose,VertexConsumer out,int light,int overlay,int tint,CallbackInfo ci){
        if(styx$bend==null)return;
        styx$bend.draw(cubes,pose,out,light,overlay,tint);
        ci.cancel();
    }
}
