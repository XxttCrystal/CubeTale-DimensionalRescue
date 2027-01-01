package com.xxttcrystal.cube_tale_dimensional_rescue.mixin;

import java.util.Optional;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

/** Retain the actual atlas or custom item texture when switching from cutout to blending. */
@Mixin(targets="net.minecraft.client.renderer.RenderType$CompositeRenderType")
public interface GhostLayerAccess {
    @Accessor("state") RenderType.CompositeState rescue$handState();

    @Mixin(RenderType.CompositeState.class)
    interface State {
        @Accessor("textureState") RenderStateShard.EmptyTextureStateShard rescue$handTexture();
    }

    @Mixin(RenderStateShard.EmptyTextureStateShard.class)
    interface Texture {
        @Invoker("cutoutTexture") Optional<ResourceLocation> rescue$handLocation();
    }
}
