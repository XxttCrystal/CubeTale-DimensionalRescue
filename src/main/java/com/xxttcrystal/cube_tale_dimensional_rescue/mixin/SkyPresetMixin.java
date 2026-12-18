package com.xxttcrystal.cube_tale_dimensional_rescue.mixin;

import com.xxttcrystal.cube_tale_dimensional_rescue.worldgen.SkyWorld;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import java.nio.file.Path;
import java.util.Optional;
import java.util.OptionalLong;
import net.minecraft.client.gui.screens.worldselection.WorldCreationContext;
import net.minecraft.client.gui.screens.worldselection.WorldCreationUiState;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.levelgen.presets.WorldPreset;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(WorldCreationUiState.class)
abstract class SkyPresetMixin {
    @Inject(method="<init>",at=@At("RETURN"))
    private void rescue$defaultSky(Path folder, WorldCreationContext context, Optional<ResourceKey<WorldPreset>> selected,
                                   OptionalLong seed, CallbackInfo ci) {
        if (seed.isPresent() || !selected.filter(WorldPresets.NORMAL::equals).isPresent()) return;
        WorldCreationUiState ui = (WorldCreationUiState)(Object)this;
        context.worldgenLoadContext().registryOrThrow(Registries.WORLD_PRESET).getHolder(SkyWorld.PRESET).ifPresent(preset -> {
            ui.setWorldType(new WorldCreationUiState.WorldTypeEntry(preset));
            ui.setName(net.minecraft.network.chat.Component.translatable(SkyWorld.PRESET.location().toLanguageKey("generator")).getString());
        });
    }
}
