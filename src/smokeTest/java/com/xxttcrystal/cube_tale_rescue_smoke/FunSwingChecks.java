package com.xxttcrystal.cube_tale_rescue_smoke;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.xxttcrystal.cube_tale_dimensional_rescue.DimensionalRescue;
import com.xxttcrystal.cube_tale_dimensional_rescue.fun.ReaperCue;
import com.xxttcrystal.cube_tale_dimensional_rescue.client.FangKnife;
import com.xxttcrystal.cube_tale_dimensional_rescue.item.RescueItems;
import net.minecraft.world.item.ItemDisplayContext;
import java.util.function.BiConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.NeoForgeRenderTypes;

/** Sample the actual posed mesh. Measure the hook independently of the low crystal. */
final class FunSwingChecks {
    private static final class Capture implements VertexConsumer {
        int count,alpha=-1,red=-1;
        float y,low=Float.POSITIVE_INFINITY;
        float floor=Float.POSITIVE_INFINITY;
        @Override public VertexConsumer addVertex(float x,float y,float z) {
            this.y=y;
            floor=Math.min(floor,y);
            count++;
            return this;
        }
        @Override public VertexConsumer setColor(int r,int g,int b,int a) { red=r;alpha=a;return this; }
        @Override public VertexConsumer setUv(float u,float v) {
            // This UV belongs only to the outermost tip in EclipseScythe 1.0.0.
            if (Math.abs(u-.015976563f)<1.e-6 && Math.abs(v-.01953125f)<1.e-6)
                low=Math.min(low,y);
            return this;
        }
        @Override public VertexConsumer setUv1(int u,int v) {return this;}
        @Override public VertexConsumer setUv2(int u,int v) {return this;}
        @Override public VertexConsumer setNormal(float x,float y,float z) {return this;}
    }

    static void verify(Class<?> swing,Minecraft mc,BiConsumer<Boolean,String> check) throws Exception {
        var capture=swing.getDeclaredMethod("capture",ClientLevel.class,ReaperCue.class,int.class);
        var render=swing.getDeclaredMethod("render",PoseStack.class,MultiBufferSource.class,Vec3.class,double.class);
        capture.setAccessible(true);
        render.setAccessible(true);
        var blade=DimensionalRescue.id("textures/eclipse/scythe.png");
        var glow=RenderType.eyes(DimensionalRescue.id("textures/entity/reaper_eyes.png"));
        var opaque=RenderType.entityCutoutNoCull(blade);
        var fading=NeoForgeRenderTypes.getItemLayeredTranslucent(blade);
        var camera=new Vec3(0,0,-6);
        var stack=new PoseStack();
        var fang=new Capture();
        check.accept(FangKnife.render(RescueItems.FANG_KNIFE.toStack(),ItemDisplayContext.THIRD_PERSON_RIGHT_HAND,
                false,stack,type->fang,0,0) && fang.alpha==255 && fang.count==4404*4 && stack.clear(),
                "shared mesh still emits the full opaque Fang knife");
        for (int height:new int[]{0,-4,4}) {
            var target=new Vec3(0,height,5);
            var event=new ReaperCue(mc.level.dimension().location(),-8,ReaperCue.Kind.REAP,target.scale(2),target,0);
            Object pose=capture.invoke(null,mc.level,event,-1);
            float floor=Float.POSITIVE_INFINITY,highest=Float.NEGATIVE_INFINITY,lowest=Float.POSITIVE_INFINITY;
            boolean fade=true;
            for (int i=0;i<=56;i++) {
                var hook=new Capture();
                var skin=new Capture();
                var eyes=new Capture();
                MultiBufferSource buffers=type->type==glow ? eyes : type==opaque || type==fading ? hook : skin;
                render.invoke(pose,stack,buffers,camera,i*.5);
                if (i==56) {
                    fade &= skin.count+eyes.count+hook.count==0;
                    continue;
                }
                floor=Math.min(floor,hook.floor);
                if (i<=28) {
                    highest=Math.max(highest,hook.low);
                    lowest=Math.min(lowest,hook.low);
                }
                fade &= hook.count==3044*4 && skin.count>0 && eyes.count>0 && Float.isFinite(hook.low)
                        && hook.alpha==skin.alpha && eyes.red==skin.alpha && stack.clear();
                if (i==42) fade &= skin.alpha==128;
                if (i==52) fade &= skin.alpha>0 && skin.alpha<25;
            }
            check.accept(floor>.01,"full Eclipse mesh including tail clears ground at dy "+height+" : "+floor);
            check.accept(lowest>.02 && highest>lowest+1.3f,"hook clearance and vertical sweep at dy "+height+" : "+lowest+" to "+highest);
            check.accept(fade,"robe, eye light and weapon fade together through the last frames at dy "+height);
        }
    }
}
