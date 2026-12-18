package com.xxttcrystal.cube_tale_dimensional_rescue.mixin;

import com.xxttcrystal.cube_tale_dimensional_rescue.client.menu.MenuTheme;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.StateSwitchingButton;
import net.minecraft.client.gui.components.TabButton;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(AbstractWidget.class)
abstract class VanillaButtonGlowMixin {
    @Shadow protected float alpha;

    @Inject(method = "render", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/components/AbstractWidget;renderWidget(Lnet/minecraft/client/gui/GuiGraphics;IIF)V"))
    private void rescue$buttonGlow(GuiGraphics gui, int mouseX, int mouseY, float tick, CallbackInfo ci) {
        if (!MenuTheme.enabled()) return;
        AbstractWidget button = (AbstractWidget)(Object)this;
        if (!(button instanceof AbstractButton || button instanceof AbstractSliderButton || button instanceof StateSwitchingButton || button instanceof TabButton)) return;
        String name = button.getClass().getName();
        if (!name.startsWith("net.minecraft.") && !name.startsWith("com.mojang.realmsclient.") && !name.equals("net.neoforged.neoforge.client.gui.widget.ModsButton")) return;
        int left = button.getX(), top = button.getY(), right = button.getRight(), bottom = button.getBottom();
        boolean focus = button.active && button.isHoveredOrFocused();
        float pulse = Minecraft.getInstance().options.screenEffectScale().get() > 0 ? (float)Math.sin(Util.getMillis() / 950.0) : 0;
        int halo = (int)(alpha * (button.active ? (focus ? 78 : 33) + 7 * pulse : 12)) << 24 | 0x416dc0;
        gui.fill(left - 2, top - 2, right + 2, bottom + 2, halo);
        gui.fill(left - 1, top - 1, right + 1, bottom + 1, (int)(alpha * (focus ? 210 : 140)) << 24 | 0x1c2f58);
        gui.fill(left, top, right, bottom, (int)(alpha * 255) << 24 | 0x020408);
    }
}
