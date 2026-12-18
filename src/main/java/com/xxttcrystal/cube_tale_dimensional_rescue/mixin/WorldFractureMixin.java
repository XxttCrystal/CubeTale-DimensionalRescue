package com.xxttcrystal.cube_tale_dimensional_rescue.mixin;

import com.xxttcrystal.cube_tale_dimensional_rescue.client.menu.WorldFracture;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.LevelLoadingScreen;
import net.minecraft.server.level.progress.StoringChunkProgressListener;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LevelLoadingScreen.class)
abstract class WorldFractureMixin {
    @Shadow @Final private StoringChunkProgressListener progressListener;

    // Leave the vanilla narration and server progress listener intact.
    @Inject(method="render",at=@At(value="INVOKE",
            target="Lnet/minecraft/client/gui/screens/LevelLoadingScreen;renderChunks(Lnet/minecraft/client/gui/GuiGraphics;Lnet/minecraft/server/level/progress/StoringChunkProgressListener;IIII)V"),
            cancellable=true)
    private void rescue$fracture(GuiGraphics gui,int x,int y,float delta,CallbackInfo ci) {
        WorldFracture.loading(gui,progressListener.getProgress());
        ci.cancel();
    }
}
