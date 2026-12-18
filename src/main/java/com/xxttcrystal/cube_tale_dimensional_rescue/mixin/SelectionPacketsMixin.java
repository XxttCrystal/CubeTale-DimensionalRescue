package com.xxttcrystal.cube_tale_dimensional_rescue.mixin;

import com.xxttcrystal.cube_tale_dimensional_rescue.character.CharacterSelection;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ServerGamePacketListenerImpl.class)
abstract class SelectionPacketsMixin {
    @Shadow public abstract ServerPlayer getPlayer();

    @Inject(method = {"handleMovePlayer", "handleMoveVehicle", "handlePlayerInput", "handlePlayerAction",
            "handleUseItem", "handleUseItemOn", "handleInteract", "handlePlayerCommand", "handlePickItem", "handleAnimate",
            "handleContainerClick", "handleContainerButtonClick", "handleContainerSlotStateChanged", "handlePlaceRecipe",
            "handleSetCreativeModeSlot", "handleSetCarriedItem"}, at = @At("HEAD"), cancellable = true)
    private void rescue$restrictSelectionInput(CallbackInfo callback) {
        ServerPlayer player = getPlayer();
        if (player.server.isSameThread() && CharacterSelection.locked(player)) callback.cancel();
    }
}
