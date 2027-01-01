package com.xxttcrystal.cube_tale_dimensional_rescue.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.Model;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.util.FastColor;
import net.neoforged.neoforge.client.model.pipeline.VertexConsumerWrapper;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/** A render-local marker. Never switch a shared renderer's visibility flags or mutate its cubes. */
public final class GhostBody extends VertexConsumerWrapper {
    private final HumanoidModel<?> body;

    private GhostBody(VertexConsumer out,HumanoidModel<?> body) {
        super(out);
        this.body=body;
    }

    public static VertexConsumer mask(Model model,VertexConsumer out) {
        return model instanceof HumanoidModel<?> h ? new GhostBody(out,h) : out;
    }

    static GhostBody firstPerson(VertexConsumer out) { return new GhostBody(out,null); }

    public boolean draw(ModelPart part,PoseStack pose,int light,int overlay,int color) {
        boolean arm=body==null;
        boolean waist=false;
        if (body!=null) {
            if (part==body.leftLeg || part==body.rightLeg) return true;
            waist=part==body.body;
            arm=part==body.leftArm || part==body.rightArm;
            if (body instanceof PlayerModel<?> p) {
                if (part==p.leftPants || part==p.rightPants) return true;
                waist|=part==p.jacket;
                arm|=part==p.leftSleeve || part==p.rightSleeve;
            }
        }
        if (!waist && !arm) return false;
        if (!part.visible) return true;
        // Child cubes of fitted armor have their own pivots. Sample all of them in the parent's frame.
        pose.pushPose();
        part.translateAndRotate(pose);
        var inverse=new Matrix4f(pose.last().pose()).invert();
        pose.popPose();
        part.render(pose,new Fray(parent,inverse,arm),light,overlay,color);
        return true;
    }

    /** Clip the bottom of each animated part in roughly one-texel cells. The mask is stable in
     * limb space so a camera pan or a swing cannot make holes crawl along the skin. */
    private static final class Fray extends VertexConsumerWrapper {
        private final Matrix4f local;
        private final boolean arm;
        private final Vector3f[] points={new Vector3f(),new Vector3f(),new Vector3f(),new Vector3f()};
        private final float[] u=new float[4],v=new float[4];
        private final Vector3f sample=new Vector3f();
        private int index;

        Fray(VertexConsumer out,Matrix4f local,boolean arm) {
            super(out);
            this.local=local;
            this.arm=arm;
        }

        @Override public void addVertex(float x,float y,float z,int color,float s,float t,int overlay,
                                        int light,float nx,float ny,float nz) {
            points[index].set(x,y,z);
            u[index]=s;
            v[index]=t;
            if (++index<4) return;
            index=0;
            float bottom=Float.NEGATIVE_INFINITY;
            for (var point:points) bottom=Math.max(bottom,local.transformPosition(point,sample).y*16);
            if (bottom<=(arm?3:5)) {
                for (int i=0;i<4;i++) {
                    var p=points[i];
                    parent.addVertex(p.x,p.y,p.z,color,u[i],v[i],overlay,light,nx,ny,nz);
                }
                return;
            }
            int w=cells(1),h=cells(3);
            for (int j=0;j<h;j++) for (int i=0;i<w;i++) {
                position((i+.5f)/w,(j+.5f)/h);
                local.transformPosition(sample).mul(16);
                int piece=fragment(sample,color,arm);
                if (piece==0) continue;
                for (int k=0;k<4;k++) {
                    float a=(i+((k==1 || k==2)?1f:0f))/w;
                    float b=(j+(k>=2?1f:0f))/h;
                    position(a,b);
                    parent.addVertex(sample.x,sample.y,sample.z,piece,uv(u,a,b),uv(v,a,b),overlay,light,nx,ny,nz);
                }
            }
        }

        private int cells(int end) {
            points[end].sub(points[0],sample);
            return Math.clamp(Math.round(local.transformDirection(sample).length()*16),1,24);
        }

        private void position(float a,float b) {
            var p=points[0];
            sample.set(p).mul(1-a-b).fma(a,points[1]).fma(b,points[3]);
        }

        private static float uv(float[] t,float a,float b) {
            return t[0]+a*(t[1]-t[0])+b*(t[3]-t[0]);
        }

        private static int fragment(Vector3f p,int color,boolean arm) {
            float depth=arm ? p.y+2 : p.y;
            if (depth<5) return color;
            if (!arm && depth>=12) return 0;
            int x=(int)Math.floor(p.x),y=(int)Math.floor(depth),z=(int)Math.floor(p.z);
            // Neighbouring pieces share a ragged column edge. Leave more material by the grip.
            float edge=hash(x,0,z)*2.5f + (arm?8.4f:6.1f);
            float loss=Math.clamp((depth-edge+2)*.2f,0,1)*(arm?.52f:1f);
            float noise=hash(x,y,z);
            if (noise<loss) return 0;
            if (loss<.03f) return color;
            int alpha=Math.round((color>>>24)*(1-.65f*loss));
            int rim=noise-loss<.15f ? 0x86e7d9 : color;
            return FastColor.ARGB32.color(alpha,rim);
        }

        private static float hash(int x,int y,int z) {
            int h=x*73428767 ^ y*912931 ^ z*438289 ^ 0x5a36;
            h=(h ^ (h>>>16))*0x45d9f3b;
            return ((h ^ (h>>>16)) & 255)/256f;
        }
    }
}
