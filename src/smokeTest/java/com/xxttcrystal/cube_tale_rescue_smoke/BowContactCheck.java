package com.xxttcrystal.cube_tale_rescue_smoke;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.xxttcrystal.cube_tale_dimensional_rescue.client.styx.DragonPose;
import com.xxttcrystal.cube_tale_dimensional_rescue.client.styx.Stage;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.player.Player;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/** Inspect vertices after ModelPart.compile and the actual held stage, not the solver's targets. */
final class BowContactCheck implements VertexConsumer {
    private final Vector3f point=new Vector3f();
    private int count;
    private float depth;
    private Vector3f hand(ModelPart part,float inset) {
        count=0;
        depth=inset;
        point.zero();
        part.render(new PoseStack(),this,0,0);
        if(count!=40)throw new AssertionError("Expected a bent vanilla arm, got "+count+" vertices");
        return new Vector3f(point).mul(.25f);
    }

    @Override public void addVertex(float x,float y,float z,int tint,float u,float v,int overlay,int light,
                                    float nx,float ny,float nz) {
        // The second face of the vanilla arm cube is the distal cap. Convert to model px.
        if(count>=4 && count<8)point.add(x*16-nx*depth,y*16-ny*depth,z*16-nz*depth);
        count++;
    }
    // RuneMesh writes its decorations using chained calls, not the arm vertex format.
    @Override public VertexConsumer addVertex(float x,float y,float z){return this;}
    @Override public VertexConsumer setUv(float u,float v){return this;}
    @Override public VertexConsumer setUv1(int u,int v){return this;}
    @Override public VertexConsumer setUv2(int u,int v){return this;}
    @Override public VertexConsumer setColor(int r,int g,int b,int a){return this;}
    @Override public VertexConsumer setNormal(float x,float y,float z){return this;}

    private static Object read(Object owner,String field) throws ReflectiveOperationException {
        var f=owner.getClass().getDeclaredField(field);
        f.setAccessible(true);
        return f.get(owner);
    }

    String measure(Player p,int tick) throws ReflectiveOperationException {
        var stage=Stage.get();
        Object[] nodes=(Object[])read(stage,"nodes");
        int bolt=(int)read(stage,"bolt");
        float nock=0,palm=0;
        for(float[] angles:new float[][]{{0,0},{-72,32},{67,-44}}) {
            float yaw=angles[0], pitch=angles[1];
            if(!DragonPose.hands(p,new PoseStack(),type->this,0,.5f,yaw,pitch))
                throw new AssertionError("Bow was not drawn");
            var grip=((Matrix4f)read(nodes[13],"transform")).transformPosition(-.34f,-1.16f,0,new Vector3f()).mul(16);
            var tail=((Matrix4f)read(nodes[bolt],"transform")).getTranslation(new Vector3f()).mul(16);
            for(int string:new int[]{6,7}) {
                var end=((Matrix4f)read(nodes[string],"transform")).getTranslation(new Vector3f()).mul(16);
                if(end.distance(tail)>.001f)throw new AssertionError("String detached from arrow");
            }
            for(boolean slim:new boolean[]{false,true}) {
                var m=new PlayerModel<>(PlayerModel.createMesh(CubeDeformation.NONE,slim).getRoot().bake(64,64),slim);
                m.head.setRotation((float)Math.toRadians(pitch),(float)Math.toRadians(yaw),0);
                DragonPose.pose(m,p,.5f);
                boolean right=p.getMainArm()==HumanoidArm.RIGHT;
                palm=Math.max(palm,hand(right?m.leftArm:m.rightArm,1.65f).distance(grip));
                nock=Math.max(nock,hand(right?m.rightArm:m.leftArm,0).distance(tail));
            }
        }
        if(!(palm<.02f && nock<.02f))throw new AssertionError("Grip "+palm+" nock "+nock+" at "+tick);
        return "bow contacts "+tick+" classic/slim, three views, max px: palm "+palm+" nock "+nock;
    }
}
