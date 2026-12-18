package com.xxttcrystal.cube_tale_dimensional_rescue.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.xxttcrystal.cube_tale_dimensional_rescue.client.LocalCharacterSelection;
import java.util.function.Function;
import net.minecraft.client.Minecraft;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.storage.LevelStorageSource;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(Minecraft.class)
abstract class LocalServerSelectionMixin {
    @WrapOperation(method = "doWorldLoad", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/server/MinecraftServer;spin(Ljava/util/function/Function;)Lnet/minecraft/server/MinecraftServer;"))
    private MinecraftServer rescue$bindChoiceToServer(Function<Thread, MinecraftServer> factory,
            Operation<MinecraftServer> original, LevelStorageSource.LevelStorageAccess storage) {
        var launch = LocalCharacterSelection.takeLaunch(storage.getLevelId());
        if (launch == null) return original.call(factory);
        Function<Thread, MinecraftServer> withChoice = thread -> {
            MinecraftServer server = factory.apply(thread);
            launch.bind(server);
            return server;
        };
        return original.call(withChoice);
    }
}
