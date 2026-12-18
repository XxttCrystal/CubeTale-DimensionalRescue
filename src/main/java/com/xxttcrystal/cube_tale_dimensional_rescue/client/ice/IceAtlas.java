package com.xxttcrystal.cube_tale_dimensional_rescue.client.ice;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.texture.OverlayTexture;

/** Rectangular atlas regions. One model unit and one UV unit are both one sixteenth of a block. */
final class IceAtlas {
    private final PoseStack poses;
    private final VertexConsumer vertices;
    private final int size;
    private final int light;
    private final int overlay;

    IceAtlas(PoseStack poses, VertexConsumer vertices, int size, int light) {
        this(poses, vertices, size, light, OverlayTexture.NO_OVERLAY);
    }

    IceAtlas(PoseStack poses, VertexConsumer vertices, int size, int light, int overlay) {
        this.poses = poses;
        this.vertices = vertices;
        this.size = size;
        this.light = light;
        this.overlay = overlay;
    }

    private void vertex(float x, float y, float z, float u, float v, float nx, float ny, float nz, int color) {
        var pose = poses.last();
        vertices.addVertex(pose.pose(), x, y, z).setColor(color)
                .setUv(u/size, v/size).setOverlay(overlay).setLight(light)
                .setNormal(pose, nx, ny, nz);
    }

    /** Front looks north (-Z). Use the same atlas swatch on opposite faces unless overridden. */
    void block(float x, float y, float z, int width, int height, int depth,
               int frontU, int frontV, int sideU, int sideV, int capU, int capV) {
        block(x,y,z,width,height,depth,frontU,frontV,sideU,sideV,capU,capV,frontU,frontV);
    }

    void block(float x, float y, float z, int width, int height, int depth,
               int frontU, int frontV, int sideU, int sideV, int capU, int capV, int backU, int backV) {
        float X=x+width, Y=y+height, Z=z+depth;
        face(x,y,z,width,height,frontU,frontV,-1,0xffffffff);
        face(x,y,Z,width,height,backU,backV,1,0xffd6ecff);
        for (int normal : new int[]{-1,1}) {
            float d = normal==-1?x:X;
            float a = normal==-1?Z:z, b=normal==-1?z:Z;
            int color = normal==-1?0xffe3f6ff:0xffc6e4ff;
            vertex(d,Y,a,sideU,sideV,normal,0,0,color);
            vertex(d,Y,b,sideU+depth,sideV,normal,0,0,color);
            vertex(d,y,b,sideU+depth,sideV+height,normal,0,0,color);
            vertex(d,y,a,sideU,sideV+height,normal,0,0,color);
            float h = normal==-1?y:Y;
            int cap = normal==-1?0xff97b4e0:0xffffffff;
            vertex(x,h,a,capU,capV,0,normal,0,cap);
            vertex(x,h,b,capU,capV+depth,0,normal,0,cap);
            vertex(X,h,b,capU+width,capV+depth,0,normal,0,cap);
            vertex(X,h,a,capU+width,capV,0,normal,0,cap);
        }
    }

    void face(float x, float y, float z, int w, int h, int u, int v, int normal, int color) {
        float l=normal==-1?x+w:x, r=normal==-1?x:x+w;
        vertex(l,y+h,z,u,v,0,0,normal,color);
        vertex(r,y+h,z,u+w,v,0,0,normal,color);
        vertex(r,y,z,u+w,v+h,0,0,normal,color);
        vertex(l,y,z,u,v+h,0,0,normal,color);
    }

    void floor(float radius, float y, int color) {
        vertex(-radius,y,-radius,0,0,0,1,0,color);
        vertex(-radius,y,radius,0,size,0,1,0,color);
        vertex(radius,y,radius,size,size,0,1,0,color);
        vertex(radius,y,-radius,size,0,0,1,0,color);
    }
}
