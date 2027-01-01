package com.xxttcrystal.cube_tale_dimensional_rescue.client;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.xxttcrystal.cube_tale_dimensional_rescue.DimensionalRescue;
import java.io.IOException;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterShadersEvent;
import org.joml.Matrix4f;

import static java.lang.Math.*;

/** One depth-tested batch for the scene. The projectile uses the same material in its local frame. */
@EventBusSubscriber(modid = DimensionalRescue.MOD_ID, value = Dist.CLIENT)
public final class ReaperLight {
    // Each two-unit interval on U selects one surface in reaper_light.fsh. V runs across the surface.
    static final int FLAT = 0, THREAD = 1, GLINT = 2, PULSE = 3, PINION = 5, BELL = 6,
            BLADE = 7, CUT = 8, HALO = 9, WAKE = 10, VEIL = 11, DIAL = 12, VORTEX = 13, SEAL = 14,
            AFTER = 15, SIGIL = 16, FACET = 17, CROSSING = 18, NIGHT = 21, WRAITH = 22, SHRED = 23;
    private static ShaderInstance program;
    static final RenderType EFFECT = RenderType.create("rescue_reaper_light",
            DefaultVertexFormat.POSITION_TEX_COLOR, VertexFormat.Mode.QUADS, 262144, false, false,
            RenderType.CompositeState.builder()
                    .setShaderState(new RenderStateShard.ShaderStateShard(() -> program))
                    .setTextureState(new RenderStateShard.TextureStateShard(
                            DimensionalRescue.id("textures/entity/reaper_sigil.png"),false,false))
                    .setTransparencyState(RenderStateShard.TRANSLUCENT_TRANSPARENCY)
                    .setCullState(RenderStateShard.NO_CULL)
                    .setWriteMaskState(RenderStateShard.COLOR_WRITE)
                    .createCompositeState(false));

    @SubscribeEvent public static void register(RegisterShadersEvent event) throws IOException {
        event.registerShader(new ShaderInstance(event.getResourceProvider(),
                DimensionalRescue.id("reaper_light"), DefaultVertexFormat.POSITION_TEX_COLOR), shader -> program = shader);
    }

    private final VertexConsumer vertices;
    private final Matrix4f matrix;
    private final Vec3 eye;

    static boolean ready() { return program != null; }

    ReaperLight(VertexConsumer vertices, Matrix4f matrix, Vec3 eye, double time) {
        this.vertices = vertices;
        this.matrix = matrix;
        this.eye = eye;
        // All frequencies in the fragment shader are whole multiples of one cycle per 1200 ticks.
        program.safeGetUniform("SoulTime").set((float) (time % 1200 * TAU / 1200));
    }

    void vertex(Vec3 p, int type, double u, double v, int rgb, double alpha) {
        vertices.addVertex(matrix, (float)(p.x-eye.x), (float)(p.y-eye.y), (float)(p.z-eye.z))
                .setUv((float)(type*2+u), (float)v).setColor(((int)(255*clamp(alpha,0,1)) << 24) | rgb);
    }

    void strip(Vec3 a, Vec3 b, Vec3 c, Vec3 d, int type, double u, double v, int rgb, double opacity) {
        if (opacity < .004) return;
        vertex(a,type,u,0,rgb,opacity);
        vertex(b,type,v,0,rgb,opacity);
        vertex(c,type,v,1,rgb,opacity);
        vertex(d,type,u,1,rgb,opacity);
    }

    void quad(Vec3 a, Vec3 b, Vec3 c, Vec3 d, int rgb, double opacity) {
        strip(a,b,c,d,FLAT,0,1,rgb,opacity);
    }

    void plane(Vec3 at, Vec3 dx, Vec3 dy, int type, int tint, double alpha) {
        Vec3 sum=dx.add(dy), diff=dx.subtract(dy);
        strip(at.subtract(sum),at.add(diff),at.add(sum),at.subtract(diff),type,0,1,tint,alpha);
    }

    // Width is measured in world units. Keep both edges joined even where a path changes direction.
    Vec3 edge(Vec3 p, Vec3 tangent, double width) {
        return p.subtract(eye).cross(tangent).normalize().scale(width*1.85);
    }

    void line(Vec3 a, Vec3 b, double width, int rgb, double alpha) {
        if (width<=0 || alpha<.004) return;
        Vec3 side=edge(a,b.subtract(a),width*.27);
        quad(a.subtract(side),b.subtract(side),b.add(side),a.add(side),rgb,alpha);
    }

    void gleaming(Vec3 a, Vec3 b, double width, int color, double alpha) {
        if (width<=0 || alpha<.004) return;
        Vec3 side=edge(a,b.subtract(a),width);
        strip(a.subtract(side),b.subtract(side),b.add(side),a.add(side),THREAD,0,1,color,alpha);
    }
}
