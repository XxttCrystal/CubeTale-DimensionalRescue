package com.xxttcrystal.cube_tale_dimensional_rescue.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.mojang.serialization.Lifecycle;
import com.xxttcrystal.cube_tale_dimensional_rescue.client.LocalCharacterSelection;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.worldselection.CreateWorldScreen;
import net.minecraft.core.LayeredRegistryAccess;
import net.minecraft.server.RegistryLayer;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.storage.PrimaryLevelData;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

@Mixin(CreateWorldScreen.class)
abstract class CreateWorldSelectionMixin {
    @Shadow private LevelSettings createLevelSettings(boolean debug) { throw new AssertionError(); }

    @WrapMethod(method = "createNewWorld")
    private void rescue$selectBeforeCreatingWorld(PrimaryLevelData.SpecialWorldProperty property,
            LayeredRegistryAccess<RegistryLayer> registries, Lifecycle lifecycle, Operation<Void> original) {
        CreateWorldScreen screen = (CreateWorldScreen) (Object) this;
        Runnable create = () -> original.call(property, registries, lifecycle);
        String id = screen.getUiState().getTargetFolder();
        if (!LocalCharacterSelection.fresh(id, createLevelSettings(property == PrimaryLevelData.SpecialWorldProperty.DEBUG),
                () -> LocalCharacterSelection.resumeCreation(id, create), () -> Minecraft.getInstance().setScreen((Screen) screen))) {
            create.run();
        }
    }
}
