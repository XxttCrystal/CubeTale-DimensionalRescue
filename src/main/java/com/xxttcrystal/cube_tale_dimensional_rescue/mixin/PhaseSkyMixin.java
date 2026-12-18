package com.xxttcrystal.cube_tale_dimensional_rescue.mixin;

import com.xxttcrystal.cube_tale_dimensional_rescue.client.PhaseSky;
import com.xxttcrystal.cube_tale_dimensional_rescue.worldgen.SkyLayout.Phase;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.vertex.MeshData;
import net.minecraft.client.Camera;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LevelRenderer.class)
abstract class PhaseSkyMixin {
    @Inject(method="renderClouds",at=@At("HEAD"),cancellable=true)
    private void rescue$noClouds(CallbackInfo ci) {
        if (PhaseSky.active()) ci.cancel();
    }

    @ModifyExpressionValue(method="renderSky",at=@At(value="INVOKE",
            target="Lnet/minecraft/client/multiplayer/ClientLevel;getSkyColor(Lnet/minecraft/world/phys/Vec3;F)Lnet/minecraft/world/phys/Vec3;"))
    private Vec3 rescue$palette(Vec3 original) { return PhaseSky.color(original); }

    @ModifyExpressionValue(method="renderSky",at=@At(value="INVOKE",
            target="Lnet/minecraft/client/renderer/DimensionSpecialEffects;getSunriseColor(FF)[F"))
    private float[] rescue$dawn(float[] original) { return PhaseSky.color(null)==null ? original : null; }

    @Inject(method="renderSky",at=@At(value="INVOKE",target="Lcom/mojang/blaze3d/systems/RenderSystem;enableBlend()V",ordinal=0))
    private void rescue$portal(Matrix4f view, Matrix4f projection, float partial, Camera camera, boolean foggy,
                               Runnable fog, CallbackInfo ci) {
        PhaseSky.draw(view,projection,partial);
    }

    // The three meshes are the sunrise fan, sun and moon.
    @WrapOperation(method="renderSky",at=@At(value="INVOKE",ordinal=1,
            target="Lcom/mojang/blaze3d/vertex/BufferUploader;drawWithShader(Lcom/mojang/blaze3d/vertex/MeshData;)V"))
    private void rescue$sun(MeshData mesh, Operation<Void> draw) {
        rescue$celestial(mesh,draw);
    }

    @WrapOperation(method="renderSky",at=@At(value="INVOKE",ordinal=2,
            target="Lcom/mojang/blaze3d/vertex/BufferUploader;drawWithShader(Lcom/mojang/blaze3d/vertex/MeshData;)V"))
    private void rescue$moon(MeshData mesh, Operation<Void> draw) {
        rescue$celestial(mesh,draw);
    }

    @org.spongepowered.asm.mixin.Unique
    private static void rescue$celestial(MeshData mesh, Operation<Void> draw) {
        Phase phase = PhaseSky.phase();
        if (phase==Phase.FIRE || phase==Phase.STRANGE) mesh.close();
        else draw.call(mesh);
    }

    @ModifyExpressionValue(method="renderSky",at=@At(value="INVOKE",
            target="Lnet/minecraft/client/multiplayer/ClientLevel;getStarBrightness(F)F"))
    private float rescue$stars(float brightness) {
        return PhaseSky.active() ? .85f : brightness;
    }

    @ModifyExpressionValue(method="renderSky",at=@At(value="INVOKE",
            target="Lnet/minecraft/client/multiplayer/ClientLevel;getRainLevel(F)F"))
    private float rescue$starVisibility(float rain) {
        return PhaseSky.active() ? 0f : rain;
    }

    @org.spongepowered.asm.mixin.injection.ModifyArg(method="renderSky",index=3,at=@At(value="INVOKE",ordinal=2,
            target="Lcom/mojang/blaze3d/systems/RenderSystem;setShaderColor(FFFF)V"))
    private float rescue$weather(float alpha) {
        return PhaseSky.active() ? 1f-net.minecraft.client.Minecraft.getInstance().level.getRainLevel(1f) : alpha;
    }
}
