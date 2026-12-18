package com.xxttcrystal.cube_tale_dimensional_rescue.client.styx;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.model.geom.ModelPart;
import org.joml.Vector3f;

/** Only the marked limbs are split. Vanilla supplies the current skin, UVs, inflation and tint. */
public record LimbBend(float pivot,float radians) {
    public interface Part {
        void styx$joint(LimbBend joint);
        LimbBend styx$joint();
    }

    static void set(ModelPart part, LimbBend bend) {
        ((Part)(Object)part).styx$joint(bend);
    }

    public void draw(java.util.List<ModelPart.Cube> cubes,PoseStack.Pose transform,VertexConsumer out,
                     int light,int overlay,int tint) {
        var mesh=new Split(transform,out,pivot/16f,radians);
        for(var cube:cubes) {
            // The shoulder pivot is offset from the palm by 1 px (classic) or .5 px (slim).
            // The same correction applies to the outer layer. Leg cubes are already centred.
            mesh.center=(cube.minX+cube.maxX)/32f;
            cube.compile(Split.LOCAL,mesh,light,overlay,tint);
        }
    }

    /** Split each longitudinal face once, retaining the original four corners and shared
     * UV seam. The bisector gives both halves exactly the same joint even on jacket layers. */
    private static final class Split implements VertexConsumer {
        private static final PoseStack.Pose LOCAL=new PoseStack().last();
        final PoseStack.Pose transform;
        final VertexConsumer out;
        final float pivot,s,c,slope;
        final float[] x=new float[4],y=new float[4],z=new float[4],u=new float[4],v=new float[4];
        final Vector3f pos=new Vector3f(),normal=new Vector3f();
        int count;
        float center;

        Split(PoseStack.Pose transform,VertexConsumer out,float pivot,float angle) {
            this.transform=transform;
            this.out=out;
            this.pivot=pivot;
            s=(float)Math.sin(angle);
            c=(float)Math.cos(angle);
            slope=(float)Math.tan(angle*.5);
        }

        @Override public void addVertex(float px,float py,float pz,int tint,float tu,float tv,
                                        int overlay,int light,float nx,float ny,float nz) {
            x[count]=px; y[count]=py; z[count]=pz;
            u[count]=tu; v[count]=tv;
            if(++count<4)return;
            count=0;
            for(int half=0;half<2;half++){
                boolean lower=half==1;
                boolean any=false;
                for(int i=0;i<4;i++) if((y[i]>pivot)==lower)any=true;
                if(!any)continue;
                transform.transformNormal(nx,lower?ny*c-nz*s:ny,lower?ny*s+nz*c:nz,normal);
                for(int i=0;i<4;i++){
                    float a=y[i],b=z[i],r=u[i],t=v[i];
                    if((a>pivot)!=lower) {
                        int j=(i+1)&3;
                        if(y[j]==a)j=(i+3)&3;
                        float f=(pivot-a)/(y[j]-a);
                        r+=(u[j]-r)*f;
                        t+=(v[j]-t)*f;
                        // Shorten the mitre on tight folds so it never crosses either end cap.
                        float dy=Math.max(-pivot*.88f,Math.min(pivot*.88f,b*slope));
                        a=pivot-dy;
                        if(slope>1e-5f)b=dy/slope;
                    } else if(lower) {
                        float dy=a-pivot;
                        a=pivot+dy*c-b*s;
                        b=dy*s+b*c;
                    }
                    transform.pose().transformPosition(x[i]-center,a,b,pos);
                    out.addVertex(pos.x,pos.y,pos.z,tint,r,t,overlay,light,normal.x,normal.y,normal.z);
                }
            }
        }

        // ModelPart.Cube.compile uses only the complete-vertex method on 1.21.1.
        @Override public VertexConsumer addVertex(float x,float y,float z){throw new UnsupportedOperationException();}
        @Override public VertexConsumer setUv(float u,float v){throw new UnsupportedOperationException();}
        @Override public VertexConsumer setUv1(int u,int v){throw new UnsupportedOperationException();}
        @Override public VertexConsumer setUv2(int u,int v){throw new UnsupportedOperationException();}
        @Override public VertexConsumer setColor(int r,int g,int b,int a){throw new UnsupportedOperationException();}
        @Override public VertexConsumer setNormal(float x,float y,float z){throw new UnsupportedOperationException();}
    }
}
