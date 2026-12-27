package com.xxttcrystal.cube_tale_dimensional_rescue.mixin.one36;

import com.xxttcrystal.cube_tale_dimensional_rescue.one36.TenthSlot;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import java.util.function.Predicate;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Player.class)
abstract class ExtraPlayerMixin {
    @Inject(method = "getItemBySlot", at = @At("HEAD"), cancellable = true)
    private void one36$read(EquipmentSlot slot, CallbackInfoReturnable<ItemStack> ci) {
        if (slot != EquipmentSlot.OFFHAND) return;
        Player p = (Player)(Object)this;
        if (TenthSlot.projected(p)) ci.setReturnValue(TenthSlot.stack(p));
    }

    @Inject(method = "setItemSlot", at = @At("HEAD"), cancellable = true)
    private void one36$write(EquipmentSlot slot, ItemStack stack, CallbackInfo ci) {
        if (slot != EquipmentSlot.OFFHAND) return;
        Player p = (Player)(Object)this;
        if (!TenthSlot.projected(p)) return;
        TenthSlot.set(p, stack);
        ci.cancel();
    }

    // Crossbows support rockets only as held ammunition. The physical offhand keeps its
    // normal priority over the main hand and loose arrows, even while a third bow is in use.
    @WrapOperation(method = "getProjectile", at = @At(value = "INVOKE", target =
            "Lnet/minecraft/world/item/ProjectileWeaponItem;getHeldProjectile(Lnet/minecraft/world/entity/LivingEntity;Ljava/util/function/Predicate;)Lnet/minecraft/world/item/ItemStack;"))
    private ItemStack one36$ammunition(LivingEntity shooter, Predicate<ItemStack> supports, Operation<ItemStack> original) {
        if (shooter instanceof Player p && TenthSlot.projected(p)) {
            var ammo = p.getInventory().offhand.getFirst();
            if (supports.test(ammo)) return ammo;
        }
        return original.call(shooter, supports);
    }

    @WrapMethod(method = "hurtCurrentlyUsedShield")
    private void one36$shield(float damage, Operation<Void> original) {
        Player p = (Player)(Object)this;
        if (TenthSlot.using(p)) TenthSlot.withHand(p, () -> original.call(damage));
        else original.call(damage);
    }

    @Inject(method = "dropEquipment", at = @At("HEAD"))
    private void one36$drop(CallbackInfo ci) { TenthSlot.drop((Player)(Object)this); }
}
