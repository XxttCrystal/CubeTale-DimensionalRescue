package com.xxttcrystal.cube_tale_dimensional_rescue.client.ice;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.xxttcrystal.cube_tale_dimensional_rescue.DimensionalRescue;
import static com.xxttcrystal.cube_tale_dimensional_rescue.client.ice.IceMesh.*;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RegisterShadersEvent;
import org.joml.Matrix4f;

/** Nearest-filtered sprite planes. The chain samples the two strips of the 1.21.1 chain block model. */
public final class FrostSprites {
    private static ShaderInstance shader;
    private static final RenderType CHAIN = type(ResourceLocation.withDefaultNamespace("textures/block/chain.png"));
    private static final RenderType WARD = type(DimensionalRescue.id("textures/ice/ward.png"));
    private static final RenderType SEAL = type(DimensionalRescue.id("textures/ice/seal.png"));
    private static final RenderType FIELD = type(DimensionalRescue.id("textures/ice/field.png"));

    private record Stamp(RenderType type, Vec3 at, Vec3 width, Vec3 height, int color) {}
    private record Tether(Vec3 origin, Vec3 end, int color) {}
    private final List<Stamp> stamps = new ArrayList<>();
    private final List<Tether> chains = new ArrayList<>();
    private final Matrix4f pose;
    private final Vec3 eye;

    private static RenderType type(ResourceLocation texture) {
        return RenderType.create("rescue_frost_" + texture.getPath(), DefaultVertexFormat.POSITION_TEX_COLOR,
                VertexFormat.Mode.QUADS, 8192, false, true, RenderType.CompositeState.builder()
                        .setTextureState(new RenderStateShard.TextureStateShard(texture,false,false))
                        .setShaderState(new RenderStateShard.ShaderStateShard(() -> shader))
                        .setTransparencyState(RenderStateShard.TRANSLUCENT_TRANSPARENCY)
                        .setCullState(RenderStateShard.NO_CULL).setWriteMaskState(RenderStateShard.COLOR_WRITE)
                        .createCompositeState(false));
    }

    static void register(RegisterShadersEvent event) throws IOException {
        event.registerShader(new ShaderInstance(event.getResourceProvider(), DimensionalRescue.id("frost_motif"),
                DefaultVertexFormat.POSITION_TEX_COLOR), loaded -> shader = loaded);
    }

    static boolean ready() { return shader != null; }

    public FrostSprites(Matrix4f pose, Vec3 eye, double time) {
        this.pose = pose;
        this.eye = eye;
        shader.safeGetUniform("FrostTime").set((float) (time / 20));
    }

    void mark(Vec3 p, Vec3 a, Vec3 b, int color) {
        double size = a.length();
        if (size < .025 || (color >>> 24) < 3) return;
        stamps.add(new Stamp(size > 3.6 ? FIELD : size > 1.26 ? SEAL : WARD, p, a, b, color));
    }

    public void chain(Vec3 origin, Vec3 end, int color) { chains.add(new Tether(origin, end, color)); }

    public void draw(MultiBufferSource.BufferSource source) {
        for (var type : List.of(WARD, SEAL, FIELD)) {
            VertexConsumer v = null;
            for (var s : stamps) {
                if (s.type != type) continue;
                if (v == null) v = source.getBuffer(type);
                Vec3 u = s.width.add(s.height), w = s.width.subtract(s.height);
                vertex(v, s.at.subtract(u), 0,0,s.color);
                vertex(v, s.at.add(w), 1,0,s.color);
                vertex(v, s.at.add(u), 1,1,s.color);
                vertex(v, s.at.subtract(w), 0,1,s.color);
            }
            if (v != null) source.endBatch(type);
        }
        if (!chains.isEmpty()) {
            var vertices = source.getBuffer(CHAIN);
            for (var chain : chains) links(vertices,chain);
            source.endBatch(CHAIN);
        }
    }

    private void links(VertexConsumer v, Tether chain) {
        Vec3 delta = chain.end.subtract(chain.origin);
        double length = delta.length();
        if (length < .015) return;
        Vec3 dir = delta.normalize();
        Vec3 u = dir.cross(Math.abs(dir.y) > .98 ? EAST : UP).normalize();
        Vec3 w = dir.cross(u);
        // Two crossed quads at +/-45 degrees, 3 px wide. Clip the last tile instead of rescaling it.
        Vec3 first = u.add(w).normalize().scale(1.5/16);
        Vec3 other = u.subtract(w).normalize().scale(1.5/16);
        for (int block = 0; block < length; block++) {
            double amount = Math.min(1, length-block);
            Vec3 near = chain.origin.add(dir.scale(block));
            Vec3 far = near.add(dir.scale(amount));
            strip(v,near,far,first,0,amount,chain.color);
            strip(v,near,far,other,3,amount,chain.color);
        }
    }

    private void strip(VertexConsumer v, Vec3 near, Vec3 far, Vec3 offset, int start, double length, int color) {
        double u = 2 + start/16.;
        vertex(v,near.subtract(offset),u,0,color);
        vertex(v,near.add(offset),u+3/16.,0,color);
        vertex(v,far.add(offset),u+3/16.,length,color);
        vertex(v,far.subtract(offset),u,length,color);
    }

    private void vertex(VertexConsumer v, Vec3 p, double u, double w, int color) {
        v.addVertex(pose, (float) (p.x-eye.x), (float) (p.y-eye.y), (float) (p.z-eye.z))
                .setUv((float)u,(float)w).setColor(color);
    }
}
