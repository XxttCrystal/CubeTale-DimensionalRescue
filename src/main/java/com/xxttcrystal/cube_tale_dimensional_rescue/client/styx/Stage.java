package com.xxttcrystal.cube_tale_dimensional_rescue.client.styx;

import java.io.*;
import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.util.Mth;
import java.util.Arrays;
import org.joml.Matrix4f;
import org.joml.Matrix3f;
import org.joml.Vector3f;
import org.joml.Quaternionf;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;

/** Only renders a visual model. The game owns both the projectile and its movement. */
public final class Stage {
    private static final ResourceLocation BASE = id("bow.png");
    static final ResourceLocation GLOW = id("light.png");
    private static ResourceLocation id(String file){return ResourceLocation.fromNamespaceAndPath("cube_tale_dimensional_rescue",file.endsWith(".png") ? "textures/styx/"+file : "styx/"+file);}
    private static Stage instance;
    private static boolean unavailable;
    public static Stage get(){
        if (instance == null && !unavailable) try {
            try (DataInputStream in = new DataInputStream(new BufferedInputStream(
                Minecraft.getInstance().getResourceManager().open(id("stage.bin"))))){
                Stage stage=new Stage(in);
                try (InputStream file=Minecraft.getInstance().getResourceManager().open(BASE);
                     NativeImage image=NativeImage.read(file)) {
                    for(Node node:stage.nodes) if(solid(node))
                        for(Surface surface:node.surfaces) surface.lightMask(image);
                }
                instance=stage;
            }
        } catch (IOException | RuntimeException ex) {
            unavailable=true;
            org.slf4j.LoggerFactory.getLogger("styx").warn("Styx visual data missing, leaving vanilla rendering enabled.",ex);
        }
        return instance;
    }
    public static final class Surface {
        final float[] xyzUVN;
        final int[] colors;
        int[] luminous;
        // Derive the luminous accents once from the authored UVs. The dark limbs
        // still use ordinary world lighting even when the string is fully charged.
        private void lightMask(NativeImage image) {
            luminous = new int[colors.length];
            for(int i=0;i<colors.length;i++){
                int x=Mth.clamp((int)(xyzUVN[i*8+3]*image.getWidth()),0,image.getWidth()-1);
                int y=Mth.clamp((int)(xyzUVN[i*8+4]*image.getHeight()),0,image.getHeight()-1);
                int pixel=image.getPixelRGBA(x,y), r=pixel&255, g=pixel>>8&255, b=pixel>>16&255;
                int cyan=Math.min(b-78,Math.min(b-r-12,g-r-5)*3);
                int amber=Math.min(r-138,Math.min(r-b-32,g-b-14)*2);
                int value=Mth.clamp(Math.max(cyan,amber)*3,0,255);
                if(value>0)luminous[i]=value<<24|0xffffff;
            }
        }
        Surface(DataInputStream in) throws IOException {
            int n=limit(in.readInt(),150000);
            if(n%3!=0)throw new IOException("Triangles expected");
            xyzUVN=floats(in,n*8);
            colors=new int[n];
            for(int i=0;i<n;i++)colors[i]=in.readInt();
        }
    }
    static int limit(int n,int max)throws IOException{if(n<0||n>max)throw new IOException("Bad packet");return n;}
    static float[] floats(DataInputStream in,int n)throws IOException{
        float[] a=new float[n];for(int i=0;i<n;i++)a[i]=in.readFloat();return a;
    }
    private static final class Node{
        final int parent,kind;
        final float[] keys;
        final Surface[] surfaces;
        final Matrix4f transform=new Matrix4f();
        final Quaternionf rot=new Quaternionf(),next=new Quaternionf();
        boolean visible;
        Node(DataInputStream in,int index,int frames)throws IOException{
            parent=in.readInt();kind=in.readInt();
            if(parent>=index||parent< -1)throw new IOException("Invalid hierarchy");
            surfaces=new Surface[limit(in.readInt(),12)];
            int count=in.readInt();if(count!=1 && count!=frames)throw new IOException("Invalid track");
            keys=floats(in,count*10);
            for(int i=0;i<surfaces.length;i++)surfaces[i]=new Surface(in);
        }
        static float mix(float[]a,int i,int j,float t){return a[i]+(a[j]-a[i])*t;}
        void pose(Matrix4f parentMatrix,int index,float f){
            int i=keys.length==10?0:index*10,j=keys.length==10?0:i+10;
            float x=mix(keys,i+7,j+7,f),y=mix(keys,i+8,j+8,f),z=mix(keys,i+9,j+9,f);
            visible=Math.max(x,Math.max(y,z))>.002f;
            if(!visible)return;
            rot.set(keys[i+3],keys[i+4],keys[i+5],keys[i+6]);
            if(i!=j)rot.slerp(next.set(keys[j+3],keys[j+4],keys[j+5],keys[j+6]),f);
            transform.set(parentMatrix).translate(mix(keys,i,j,f),mix(keys,i+1,j+1,f),mix(keys,i+2,j+2,f));
            transform.rotate(rot).scale(x,y,z);
        }
    }
    private static final int CORE=3, HELIX=5, STATIC_SPARK=6, IRIS=7, FLIGHT_VANES=13;
    private final int stillFrame;
    private final float stillFraction;
    private static float reveal(float t,float start,float end) {
        float u=Math.min(1f,Math.max(0f,(t-start)/(end-start)));
        return u*u*(3f-2f*u);
    }
    final int bolt;
    private final Node[] nodes;
    private final float[] times;
    private final Matrix3f normals=new Matrix3f();
    private final Vector3f p=new Vector3f(),n=new Vector3f();
    Stage(DataInputStream in)throws IOException{
        if(in.readInt()!=0x53545958)throw new IOException("Bad model");
        nodes=new Node[limit(in.readInt(),320)];int count=limit(in.readInt(),300);
        bolt=limit(in.readInt(),nodes.length-1);times=floats(in,count);
        int key=Arrays.binarySearch(times,1.50f);
        stillFrame=Math.max(0,Math.min(count-2,key>=0?key:-key-2));
        stillFraction=(1.50f-times[stillFrame])/(times[stillFrame+1]-times[stillFrame]);
        for(int i=0;i<nodes.length;i++)nodes[i]=new Node(in,i,count);
        if(in.read()!=-1)throw new IOException("Trailing bytes");
    }
    float nockAt(float t){return nockPosition(t).x;}
    Vector3f nockPosition(float t){
        t=Math.max(0f,Math.min(1.36f,t));
        int at=Arrays.binarySearch(times,t);
        at=Math.max(0,at>=0?at:-at-2);
        float f=(t-times[at])/(times[at+1]-times[at]);
        float[] track=nodes[bolt].keys;
        int i=at*10;
        return new Vector3f(Node.mix(track,i,i+10,f),Node.mix(track,i+1,i+11,f),Node.mix(track,i+2,i+12,f));
    }
    // Match a partial draw to the identical nock position on the return stroke.
    public float releaseStart(float drawn){
        if(drawn>=1.36f)return 1.84f;
        float[] x=nodes[bolt].keys;
        float target=nockAt(drawn);
        for(int i=Arrays.binarySearch(times,1.84f);times[i]<1.92f;i++){
            float a=x[i*10],b=x[(i+1)*10];
            if(target<=b&&b>a)
                return times[i]+(times[i+1]-times[i])*Math.max(0f,(target-a)/(b-a));
        }
        return 1.92f;
    }

    private static boolean solid(Node node) {
        return node.kind==0 || node.kind==2 || node.kind==FLIGHT_VANES;
    }

    void held(Matrix4f matrix, MultiBufferSource buffers, int light, float time, boolean using,
              boolean firstPerson, boolean dragon, float age) {
        draw(matrix,buffers,light,time,false,using,firstPerson,dragon,age,1,0);
    }

    void arrow(Matrix4f matrix, MultiBufferSource buffers, int light, float age,
               boolean dragon, float glow, float ash) {
        draw(matrix,buffers,light,2.02f,true,false,false,dragon,age,glow,ash);
    }

    private void draw(Matrix4f view,MultiBufferSource target,int light,float time,boolean projectile,
                      boolean itemArrow,boolean inHand,boolean dragon,float age,float glow,float ash) {
        int at=Arrays.binarySearch(times,time);
        at=Math.max(0,Math.min(times.length-2,at>=0?at:-at-2));
        float f=Mth.clamp((time-times[at])/(times[at+1]-times[at]),0,1);
        for(int i=0;i<nodes.length;i++){
            Node node=nodes[i];
            node.visible=false;
            // The static iris and braid are replaced by live geometry on this same axis.
            if(node.kind==IRIS || node.kind==HELIX || node.kind==STATIC_SPARK)continue;
            if(!projectile&&node.kind==FLIGHT_VANES)continue;
            if(inHand && (node.kind==8 || node.kind==9))continue;
            if(projectile){
                if(i==bolt){node.transform.set(view);node.visible=true;continue;}
                if(node.parent!=bolt || (glow<=0 && !solid(node)))continue;
            }else if(i==bolt&&!itemArrow)continue;
            if(node.parent>=0&&!nodes[node.parent].visible)continue;
            Matrix4f parent=node.parent<0?view:nodes[node.parent].transform;
            if(itemArrow && node.parent==bolt && node.kind==CORE)
                node.pose(parent,stillFrame,stillFraction);
            else node.pose(parent,at,f);
        }

        float charge=projectile?1:dragon ? reveal(age,0,50):reveal(time,.12f,1.34f);
        for(int pass=0;pass<3;pass++){
            boolean mask=pass==1, fx=pass==2;
            if(mask && glow<=0)continue;
            VertexConsumer vc=null;
            for(Node node:nodes){
                if(!node.visible || node.surfaces.length==0 || solid(node)==fx)continue;
                float opacity=mask ? (.48f+.52f*charge)*glow : fx ? glow*(dragon?.98f:.78f) : 1;
                if(fx && itemArrow && node.kind==CORE)opacity*=charge;
                if(opacity<=0f)continue;
                if(vc==null)vc=target.getBuffer(fx?RuneMesh.LIGHT:mask?RenderType.entityTranslucentEmissive(BASE,false)
                        :RenderType.entityCutoutNoCull(BASE));
                if(!fx && !mask)node.transform.normal(normals);
                for(Surface surface:node.surfaces)emit(vc,surface,node.transform,fx||mask?0xf000f0:light,
                        fx,mask,opacity,ash);
            }
        }
        if(!nodes[bolt].visible || (!projectile && !itemArrow))return;
        RuneMesh mesh=new RuneMesh(nodes[bolt].transform,target);
        mesh.braid(age,glow*charge,dragon,projectile ? ((dragon?1.52:1.18)*(.32+.68*glow)) : (dragon?3.6:2.1));
        if(itemArrow) {
            float growth=Mth.clamp(age/100f,0,1);
            float radius=dragon ? (inHand?8f:10f)+growth*(inHand?4.6f:7f) : 10.4f;
            float opacity=dragon ? reveal(age,1,16) : reveal(time,.86f,1.34f);
            mesh.seal(35.4,dragon?3.6:2.1,radius*(.65+.35*charge),age,opacity,dragon,false);
        }
    }
    private static int tint(int rgba,float opacity){
        if(opacity>=1f)return rgba;
        return (rgba&0xffffff)|(Math.round((rgba>>>24)*opacity)<<24);
    }
    private void emit(VertexConsumer vc,Surface s,Matrix4f matrix,int light,boolean glow,boolean mask,float opacity,float ash){
        float[] data=s.xyzUVN;
        for(int t=0;t<s.colors.length;t+=3){
            if(mask && (s.luminous[t]|s.luminous[t+1]|s.luminous[t+2])==0)continue;
            // Clip the long shaft faces at the moving burn front as their tail ends disappear.
            float front=Float.NEGATIVE_INFINITY;
            if(ash>0){
                front=ash*39-1+(((t*31)%29)-14)*.025f;
                if(Math.max(data[t*8],Math.max(data[t*8+8],data[t*8+16])) < front)continue;
            }
            if(glow||mask)n.set(0,0,1);
            else {int start=t*8;n.set(data[start+5],data[start+6],data[start+7]).mul(normals).normalize();}
            for(int k=0;k<4;k++){
                int v=t+Math.min(k,2),o=v*8;
                if(k!=3)p.set(Math.max(data[o],front),data[o+1],data[o+2]).mulPosition(matrix);
                vc.addVertex(p.x,p.y,p.z,tint(mask?s.luminous[v]:s.colors[v],opacity),data[o+3],data[o+4],OverlayTexture.NO_OVERLAY,light,n.x,n.y,n.z);
            }
        }
    }
}
