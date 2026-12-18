package com.xxttcrystal.cube_tale_dimensional_rescue.client.ice;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.xxttcrystal.cube_tale_dimensional_rescue.DimensionalRescue;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.level.material.FogType;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;

/** The pact is a level-wide squall. It never edits server weather, biomes, blocks or sky access. */
@EventBusSubscriber(modid = DimensionalRescue.MOD_ID, value = Dist.CLIENT)
public final class FrostWeather {
    private static final RenderType SNOW = RenderType.create("winter_pact_snow",
            DefaultVertexFormat.POSITION_COLOR_TEX_LIGHTMAP, VertexFormat.Mode.QUADS, 131072, false, false,
            RenderType.CompositeState.builder()
                    .setShaderState(RenderStateShard.POSITION_COLOR_TEX_LIGHTMAP_SHADER)
                    .setTextureState(new RenderStateShard.TextureStateShard(
                            ResourceLocation.withDefaultNamespace("textures/environment/snow.png"), false, false))
                    .setLightmapState(RenderStateShard.LIGHTMAP).setCullState(RenderStateShard.NO_CULL)
                    .setWriteMaskState(RenderStateShard.COLOR_WRITE)
                    .setTransparencyState(RenderStateShard.TRANSLUCENT_TRANSPARENCY).createCompositeState(false));
    private static ClientLevel scene;
    private static long start;
    private static boolean continuous;
    private static Wind wind;
    private FrostWeather() {}

    static void clear() {
        scene = null;
        if (wind != null) wind.end();
        wind = null;
    }

    static void begin(ClientLevel level) {
        continuous = active(level);
        scene = level;
        start = level.getGameTime();
        if (wind == null || wind.isStopped()) {
            wind = new Wind();
            Minecraft.getInstance().getSoundManager().play(wind);
        }
    }

    public static boolean active(ClientLevel level) {
        if (level == null || scene != level) return false;
        long t = level.getGameTime() - start;
        return t >= 0 && t < 100;
    }

    static double age(ClientLevel level, float partial) { return level.getGameTime() - start + (double)partial; }
    static double power(ClientLevel level, float partial) {
        double t = age(level, partial);
        return (continuous ? 1 : IceMesh.ease((t + 1) / 6)) * (1 - IceMesh.ease((t - 77) / 23));
    }

    @SubscribeEvent public static void fog(ViewportEvent.ComputeFogColor event) {
        var level = Minecraft.getInstance().level;
        if (!active(level) || event.getCamera().getFluidInCamera() != FogType.NONE) return;
        float f = (float)(.54 * power(level, (float)event.getPartialTick()));
        event.setRed(Mth.lerp(f, event.getRed(), .57f));
        event.setGreen(Mth.lerp(f, event.getGreen(), .81f));
        event.setBlue(Mth.lerp(f, event.getBlue(), .98f));
    }

    @SubscribeEvent public static void distance(ViewportEvent.RenderFog event) {
        var level = Minecraft.getInstance().level;
        if (!active(level) || event.getCamera().getFluidInCamera() != FogType.NONE
                || event.getFarPlaneDistance() < 43 || event.getNearPlaneDistance() < 3) return;
        float f = (float)power(level, (float)event.getPartialTick());
        event.setNearPlaneDistance(Mth.lerp(f, event.getNearPlaneDistance(), 3));
        event.setFarPlaneDistance(Mth.lerp(f, event.getFarPlaneDistance(), 42));
        event.setCanceled(true);
    }

    static void draw(ClientLevel level, RenderLevelStageEvent event, MultiBufferSource.BufferSource buffers,
                     float partial) {
        if (event.getCamera().getFluidInCamera() != FogType.NONE) return;
        float t = (float)age(level, partial);
        double strength = power(level, partial);
        if (strength < .012) return;
        var eye = event.getCamera().getPosition();
        var pose = event.getPoseStack().last().pose();
        var out = buffers.getBuffer(SNOW);
        // World-locked snow columns use vanilla's snow sprite and depth buffer, even in dry biomes.
        // Their scroll projects the same gust onto each facing plane, including when the camera turns.
        final int cell = 4;
        int cx = Mth.floor(eye.x / cell), cz = Mth.floor(eye.z / cell);
        int radius = switch (Minecraft.getInstance().options.particles().get()) {
            case ALL -> 8;
            case DECREASED -> 7;
            case MINIMAL -> 5;
        };
        int light = LightTexture.FULL_BRIGHT;
        float drift = .47f*t + 1.67f*Mth.sin(.134f*t) + .64f*Mth.sin(.28f*t);
        for (int i = cx-radius; i <= cx+radius; i++) for (int j = cz-radius; j <= cz+radius; j++) {
            int seed = (int)Mth.getSeed(i, 0, j);
            float x = (float)((i+.5)*cell - eye.x) + ((seed & 15) - 7.5f)*.15f;
            float z = (float)((j+.5)*cell - eye.z) + (((seed>>>4)&15)-7.5f)*.15f;
            float d = Mth.sqrt(x*x + z*z);
            if (d <= .83f || d >= cell*radius) continue;
            float dx = z/d * 2.64f, dz = -x/d * 2.64f;
            float u = ((seed>>>8)&255)/255f - drift * (dx + .37f*dz) * .072f;
            float speed = .13f + ((seed>>>16)&31) * .0045f;
            float v = (float)((eye.y % 256) * -.192) + (seed>>>21)*.004f - speed*t*.192f;
            float a = (float)(strength * IceMesh.ease((d-.85)/2.7) * (1-IceMesh.ease(d/(radius*cell))) * .67);
            if (a < .014f) continue;
            int color = IceMesh.fade(0xffd7f7ff, a);
            out.addVertex(pose,x-dx,-10,z-dz).setColor(color).setUv(u, v+1.92f).setLight(light);
            out.addVertex(pose,x+dx,-10,z+dz).setColor(color).setUv(u+1, v+1.92f).setLight(light);
            out.addVertex(pose,x+dx,15,z+dz).setColor(color).setUv(u+1, v-2.88f).setLight(light);
            out.addVertex(pose,x-dx,15,z-dz).setColor(color).setUv(u, v-2.88f).setLight(light);
        }
        buffers.endBatch(SNOW);
    }

    private static final class Wind extends AbstractTickableSoundInstance {
        Wind() {
            super(SoundEvents.ELYTRA_FLYING, SoundSource.WEATHER, SoundInstance.createUnseededRandom());
            relative = true;
            attenuation = Attenuation.NONE;
            looping = true;
            volume = .035f;
            pitch = .84f;
        }
        @Override public void tick() {
            var level = Minecraft.getInstance().level;
            if (!active(level) || wind != this) { stop(); return; }
            float t = (float)age(level,0);
            volume = (float)power(level,0) * (.37f + .079f*Mth.sin(.17f*t));
            pitch = .85f + .1f*Mth.sin(.15f*t);
        }
        void end() { stop(); }
    }
}
