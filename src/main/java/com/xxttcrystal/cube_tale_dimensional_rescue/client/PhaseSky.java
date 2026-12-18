package com.xxttcrystal.cube_tale_dimensional_rescue.client;

import com.xxttcrystal.cube_tale_dimensional_rescue.DimensionalRescue;
import com.xxttcrystal.cube_tale_dimensional_rescue.worldgen.SkyLayout;
import com.xxttcrystal.cube_tale_dimensional_rescue.worldgen.SkyLayout.Phase;
import com.xxttcrystal.cube_tale_dimensional_rescue.worldgen.SkyStatus;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.*;
import java.io.IOException;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.client.renderer.blockentity.TheEndPortalRenderer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.material.FogType;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterShadersEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;
import org.joml.Matrix4f;

@EventBusSubscriber(modid=DimensionalRescue.MOD_ID,value=Dist.CLIENT)
public final class PhaseSky {
    private static ShaderInstance portal;
    private static final Vec3 ICE = Vec3.fromRGB24(0x519df5);
    private static final Vec3 FIRE = Vec3.fromRGB24(0xb52821);
    private static final Vec3 STRANGE = Vec3.fromRGB24(0x231035);

    public static boolean active() {
        var mc = Minecraft.getInstance();
        return mc.level!=null && mc.level.dimension()==Level.OVERWORLD && mc.getConnection()!=null
                && SkyStatus.active(mc.getConnection().getConnection());
    }

    public static Phase phase() {
        return active() ? SkyLayout.at(Minecraft.getInstance().gameRenderer.getMainCamera().getBlockPosition()) : Phase.HOME;
    }

    public static Vec3 color(Vec3 vanilla) {
        return switch (phase()) {
            case ICE -> ICE;
            case FIRE -> FIRE;
            case STRANGE -> STRANGE;
            default -> vanilla;
        };
    }

    @SubscribeEvent public static void fog(ViewportEvent.ComputeFogColor event) {
        if (event.getCamera().getFluidInCamera()!=FogType.NONE) return;
        var color = color(null);
        if (color==null) return;
        event.setRed((float)color.x);
        event.setGreen((float)color.y);
        event.setBlue((float)color.z);
    }

    @SubscribeEvent public static void setup(RegisterShadersEvent event) throws IOException {
        event.registerShader(new ShaderInstance(event.getResourceProvider(),DimensionalRescue.id("phase_sky"),
                DefaultVertexFormat.POSITION),shader -> portal=shader);
    }

    public static void draw(Matrix4f view, Matrix4f projection, float partial) {
        if (portal==null || phase()!=Phase.STRANGE) return;
        var previous = RenderSystem.getShader();
        int sky = RenderSystem.getShaderTexture(0), stars = RenderSystem.getShaderTexture(1);
        try {
            RenderSystem.setShaderTexture(0,TheEndPortalRenderer.END_SKY_LOCATION);
            RenderSystem.setShaderTexture(1,TheEndPortalRenderer.END_PORTAL_LOCATION);
            RenderSystem.setShader(() -> portal);
            portal.safeGetUniform("InvViewProjection").set(new Matrix4f(projection).mul(view).invert());
            portal.safeGetUniform("Clock").set((Minecraft.getInstance().level.getGameTime()%24000+partial)/24000f);
            var buf = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS,DefaultVertexFormat.POSITION);
            buf.addVertex(-1,-1,0);
            buf.addVertex(1,-1,0);
            buf.addVertex(1,1,0);
            buf.addVertex(-1,1,0);
            BufferUploader.drawWithShader(buf.buildOrThrow());
        } finally {
            RenderSystem.setShaderTexture(0,sky);
            RenderSystem.setShaderTexture(1,stars);
            RenderSystem.setShader(() -> previous);
        }
    }
}
