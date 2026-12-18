package com.xxttcrystal.cube_tale_dimensional_rescue.client.ice;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.xxttcrystal.cube_tale_dimensional_rescue.DimensionalRescue;
import java.io.BufferedInputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.zip.GZIPInputStream;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;

/** V2 + the two V3 shape-key tracks. See design/ice-emoji/silver-ash/pack.py for the wire format. */
final class SilverMesh {
    static final int MIST = 0, PLUMES = 1, SILK = 2, FILAMENT = 3, SHEATH = 4, CORE = 5,
            FACETS = 6, SPARKS = 7, INLAYS = 8;
    private static final int KEYS = 64;
    final Part[] parts = new Part[6];
    final Layer[] layers = new Layer[9];

    SilverMesh(ResourceManager resources) {
        var file = DimensionalRescue.id("models/item/silver_ash.mesh");
        try (var raw = resources.open(file);
             var in = new DataInputStream(new BufferedInputStream(new GZIPInputStream(raw)))) {
            if (in.readInt() != 0x53415633) throw new IOException("Expected SAV3");
            for (int i = 0; i < parts.length; ++i) parts[i] = new Part(in);
            for (int i = 0; i < layers.length; ++i) layers[i] = new Layer(in);
            if (in.read() != -1) throw new IOException("Trailing mesh bytes");
        } catch (IOException e) {
            throw new UncheckedIOException(file.toString(), e);
        }
    }

    private static class Indexed {
        final int count;
        final short[] triangles;
        Indexed(DataInputStream in, int max) throws IOException {
            count = in.readInt();
            int n = in.readInt();
            if (count <= 0 || count > max || n <= 0 || n > 30000 || n % 3 != 0)
                throw new IOException("Invalid triangle list " + count + " / " + n);
            triangles = new short[n];
            for (int i = 0; i < n; ++i) {
                short index = in.readShort();
                if (index < 0 || index >= count) throw new IOException("Vertex outside group");
                triangles[i] = index;
            }
        }
    }

    static final class Part extends Indexed {
        final float[] vertex;
        Part(DataInputStream in) throws IOException {
            super(in, 10000);
            vertex = new float[count * 8];
            for (int i = 0; i < vertex.length; ++i) vertex[i] = in.readFloat();
        }

        void draw(PoseStack.Pose pose, VertexConsumer out, int light, int overlay) {
            var m = pose.pose();
            var n = pose.normal();
            for (int point : triangles) {
                int i = point * 8;
                float x = vertex[i], y = vertex[i+1], z = vertex[i+2];
                float u = vertex[i+5], v = vertex[i+6], w = vertex[i+7];
                out.addVertex(
                        m.m00()*x + m.m10()*y + m.m20()*z + m.m30(),
                        m.m01()*x + m.m11()*y + m.m21()*z + m.m31(),
                        m.m02()*x + m.m12()*y + m.m22()*z + m.m32(),
                        -1, vertex[i+3], vertex[i+4], overlay, light,
                        n.m00()*u + n.m10()*v + n.m20()*w,
                        n.m01()*u + n.m11()*v + n.m21()*w,
                        n.m02()*u + n.m12()*v + n.m22()*w);
            }
        }
    }

    private static final class Track {
        final int[] color;
        final short[] data;
        Track(DataInputStream in, int count) throws IOException {
            color = new int[count];
            for (int i = 0; i < count; ++i) color[i] = in.readInt();
            int stride = count * 3;
            data = new short[stride * KEYS];
            byte[] high = new byte[data.length];
            in.readFully(high);
            for (int i = 0; i < data.length; ++i) {
                int previous = i < stride ? 0 : data[i-stride];
                data[i] = (short) (previous + (high[i] << 8) + in.readUnsignedByte());
            }
        }
    }

    static final class Layer extends Indexed {
        private final Track up, down;
        // Render-thread scratch space. Interpolate and bend each shared vertex only once per draw.
        private final float[] xyz;
        private final int[] tint;

        Layer(DataInputStream in) throws IOException {
            super(in, 3000);
            up = new Track(in, count);
            down = new Track(in, count);
            xyz = new float[count*3];
            tint = new int[count];
        }

        void draw(int layer, Matrix4f pose, VertexConsumer out, float clock, SilverFlow flow, float alpha) {
            // Baked clips start at 0.225s and 1.98s. Align clocks before switching orientation.
            // Only the travelling tongues and detached particles have different paths in the two tracks.
            boolean reversible = layer == PLUMES || layer == FACETS || layer == SPARKS;
            float blend = reversible ? flow.reverse : 0;
            if (blend < .996f) sample(layer, pose, out, up, clock, flow, alpha * (1 - blend));
            if (blend > .004f) sample(layer, pose, out, down, clock - 1.755f * KEYS / 5, flow, alpha * blend);
        }

        private void sample(int layer, Matrix4f pose, VertexConsumer out, Track track, float clock,
                            SilverFlow flow, float alpha) {
            if (alpha <= .004f) return;
            int key = Mth.floor(clock);
            int a = (key & 63) * xyz.length, b = ((key + 1) & 63) * xyz.length;
            int prev = ((key - 1) & 63) * xyz.length, next = ((key + 2) & 63) * xyz.length;
            float f = clock - key;
            boolean cubic = layer != SPARKS && layer != FACETS;
            for (int i = 0; i < xyz.length; ++i) {
                float v = cubic ? Mth.catmullrom(f, track.data[prev+i], track.data[a+i], track.data[b+i], track.data[next+i])
                        : Mth.lerp(f, (float)track.data[a+i], track.data[b+i]);
                xyz[i] = v * (1f / 32);
            }
            for (int i = 0; i < count; ++i) {
                int color = track.color[i];
                float opacity = alpha;
                int j = i*3;
                if (layer == PLUMES || layer == FACETS || layer == SPARKS || layer == MIST) {
                    opacity *= flow.bend(xyz, j, layer);
                }
                tint[i] = color & 0xffffff | (Math.min(255, (int)((color >>> 24) * opacity)) << 24);
            }
            for (int i : triangles) {
                int j = i*3;
                out.addVertex(pose, xyz[j], xyz[j+1], xyz[j+2]).setColor(tint[i]);
            }
        }
    }
}
