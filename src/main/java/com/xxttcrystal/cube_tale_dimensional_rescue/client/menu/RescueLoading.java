package com.xxttcrystal.cube_tale_dimensional_rescue.client.menu;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.neoforged.fml.loading.progress.StartupNotificationManager;

public final class RescueLoading {
    private static final float TITLE_SCALE = 1.65f;
    private static String lastTask = "";
    private static boolean pending;
    private RescueLoading() {}

    public static void render(GuiGraphics gui, float progress) {
        EndMargin.paint(gui);
        if (GameRenderer.getRendertypeTextShader() != null) {
            String task = Component.translatable("rescue.menu.resource_reload").getString();
            for (var meter : StartupNotificationManager.getCurrentProgress()) {
                if (meter.steps() > 0 && meter.current() >= meter.steps()) continue;
                String label = meter.label() == null ? "" : meter.label().getText();
                if (label != null && !label.isBlank() && !label.equals(meter.name())) task = meter.name() + " · " + label;
                else if (!meter.name().equals("Minecraft Progress")) task = meter.name();
            }
            lastTask = task; pending = true;
            title(gui, 0, 0, 0);
            details(gui, progress, 1);
        }
        gui.flush();
    }

    static boolean takeTransition() {
        boolean result = pending; pending = false; return result;
    }

    static void title(GuiGraphics gui, int destinationX, int destinationY, float motion) {
        var font = Minecraft.getInstance().font;
        var title = Component.translatable("rescue.menu.title");
        float startX = (gui.guiWidth() - TITLE_SCALE * font.width(title)) / 2;
        gui.pose().pushPose();
        gui.pose().translate(Mth.lerp(motion, startX, destinationX), Mth.lerp(motion, gui.guiHeight() / 2f - 24, destinationY), 0);
        gui.pose().scale(TITLE_SCALE, TITLE_SCALE, 1);
        gui.drawString(font, title, 0, 0, 0xffe0e9ff);
        gui.pose().popPose();
    }

    static void details(GuiGraphics gui, float progress, float opacity) {
        int alpha = Math.round(255 * opacity);
        if (alpha < 4) return;
        int tint = alpha << 24, center = gui.guiWidth() / 2, top = gui.guiHeight() / 2;
        int span = Math.min(192, gui.guiWidth() * 43 / 100), left = center - span / 2;
        var font = Minecraft.getInstance().font;
        gui.drawCenteredString(font, Component.translatable("rescue.menu.loading", Mth.floor(progress * 100)), center, top - 3, tint | 0x9badcf);
        gui.fill(left, top + 9, left + span, top + 13, tint | 0x192740);
        gui.fill(left, top + 10, left + Mth.ceil(span * Mth.clamp(progress, 0, 1)), top + 12, tint | 0x758cc5);
        gui.drawCenteredString(font, font.plainSubstrByWidth(lastTask, gui.guiWidth() * 9 / 10), center, top + 20, tint | 0xc7d6f2);
    }
}
