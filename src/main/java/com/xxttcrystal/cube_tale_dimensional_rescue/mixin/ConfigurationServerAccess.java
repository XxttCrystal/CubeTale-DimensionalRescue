package com.xxttcrystal.cube_tale_dimensional_rescue.mixin;

import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerCommonPacketListenerImpl;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(ServerCommonPacketListenerImpl.class)
public interface ConfigurationServerAccess {
    @Accessor("server") MinecraftServer rescue$getServer();
}
