package com.xxttcrystal.cube_tale_dimensional_rescue.mixin;

import com.xxttcrystal.cube_tale_dimensional_rescue.client.LocalCharacterSelection;
import java.util.function.Function;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.worldselection.WorldOpenFlows;
import net.minecraft.core.RegistryAccess;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.levelgen.WorldDimensions;
import net.minecraft.world.level.levelgen.WorldOptions;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(WorldOpenFlows.class)
abstract class LocalWorldOpenMixin {
    @Inject(method = "createFreshLevel", at = @At("HEAD"), cancellable = true)
    private void rescue$selectBeforeFreshLevel(String id, LevelSettings settings, WorldOptions options,
            Function<RegistryAccess, WorldDimensions> dimensions, Screen previous, CallbackInfo ci) {
        WorldOpenFlows flows = (WorldOpenFlows) (Object) this;
        if (LocalCharacterSelection.fresh(id, settings, () -> flows.createFreshLevel(id, settings, options, dimensions, previous),
                () -> Minecraft.getInstance().setScreen(previous))) ci.cancel();
    }

    @Inject(method = "openWorld", at = @At("HEAD"), cancellable = true)
    private void rescue$selectBeforeOpen(String id, Runnable back, CallbackInfo ci) {
        WorldOpenFlows flows = (WorldOpenFlows) (Object) this;
        if (LocalCharacterSelection.existing(id, () -> flows.openWorld(id, back), back)) ci.cancel();
    }
}
