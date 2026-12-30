package com.xxttcrystal.cube_tale_dimensional_rescue.client.bingtang;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.xxttcrystal.cube_tale_dimensional_rescue.DimensionalRescue;
import java.io.BufferedInputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.zip.GZIPInputStream;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.server.packs.resources.ResourceManager;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

final class MedicalMesh {
    private record Key(float t, Quaternionf q) {}
    private record Group(Vector3f pivot, Key[] keys, float[] vertices) {
        Matrix4f transform(Matrix4f parent, float time) {
            var m = new Matrix4f(parent).translate(pivot);
            if (keys.length == 0) return m;
            int i = 1;
            while (i < keys.length && keys[i].t < time) i++;
            if (i == keys.length) return m.rotate(keys[i-1].q);
            Key a = keys[i-1], b = keys[i];
            return m.rotate(a.q.slerp(b.q, (time-a.t)/(b.t-a.t), new Quaternionf()));
        }
    }

    private final Group[] groups;
    private final RenderType layer;

    MedicalMesh(ResourceManager resources, String name) {
        layer = RenderType.create(name, DefaultVertexFormat.NEW_ENTITY, VertexFormat.Mode.TRIANGLES,
                1048576, false, false, RenderType.CompositeState.builder()
                .setShaderState(RenderStateShard.RENDERTYPE_ENTITY_CUTOUT_NO_CULL_SHADER)
                .setTextureState(new RenderStateShard.TextureStateShard(
                        DimensionalRescue.id("textures/bingtang/" + name + ".png"),false,false))
                .setCullState(RenderStateShard.NO_CULL).setLightmapState(RenderStateShard.LIGHTMAP)
                .setOverlayState(RenderStateShard.OVERLAY).createCompositeState(false));
        try (var in = new DataInputStream(new BufferedInputStream(new GZIPInputStream(resources.open(
                DimensionalRescue.id("models/item/" + name + ".mesh.gz")))))) {
            groups = new Group[count(in, 32)];
            for (int i = 0; i < groups.length; i++) {
                var pivot = new Vector3f(in.readFloat(),in.readFloat(),in.readFloat());
                var keys = new Key[count(in, 256)];
                for (int j=0;j<keys.length;j++)
                    keys[j] = new Key(in.readFloat(),new Quaternionf(in.readFloat(),in.readFloat(),in.readFloat(),in.readFloat()));
                float[] v = new float[8*count(in, 65536)];
                for (int j=0;j<v.length;j++) v[j] = in.readFloat();
                groups[i] = new Group(pivot,keys,v);
            }
        } catch (IOException ex) { throw new UncheckedIOException(ex); }
    }

    private static int count(DataInputStream in, int limit) throws IOException {
        int n=in.readInt();
        if (n<0 || n>limit) throw new IOException("Invalid medical mesh count " + n);
        return n;
    }

    void draw(Matrix4f root, MultiBufferSource buffers, int light, float time) {
        var out = buffers.getBuffer(layer);
        for (var g : groups) {
            Matrix4f m = g.transform(root,time);
            var normal = new Matrix3f(m).scale(1f / m.getScale(new Vector3f()).x);
            var v = g.vertices;
            var pos = new Vector3f();
            var n = new Vector3f();
            for (int j=0;j<v.length;j+=8) {
                m.transformPosition(v[j],v[j+1],v[j+2],pos);
                normal.transform(v[j+5],v[j+6],v[j+7],n);
                out.addVertex(pos.x,pos.y,pos.z,-1,v[j+3],v[j+4],OverlayTexture.NO_OVERLAY,light,n.x,n.y,n.z);
            }
        }
    }
}
