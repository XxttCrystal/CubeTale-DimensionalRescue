package com.xxttcrystal.cube_tale_dimensional_rescue.client.menu;

import com.xxttcrystal.cube_tale_dimensional_rescue.DimensionalRescue;
import net.minecraft.Util;
import net.minecraft.util.Mth;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.ClientHooks;
import net.neoforged.neoforge.client.event.ScreenEvent;

@EventBusSubscriber(modid = DimensionalRescue.MOD_ID, value = Dist.CLIENT)
public final class RescueTitleScreen extends TitleScreen {
    private long portraitStart = -1;
    private long transitionStart = -1;
    private boolean firstFrame = true;
    private boolean acceptingInput;
    private float menuOpacity = 1;

    public float menuOpacity() { return menuOpacity; }
    private int left, column, top;

    @SubscribeEvent
    public static void open(ScreenEvent.Opening event) {
        if (event.getNewScreen() != null && event.getNewScreen().getClass() == TitleScreen.class) event.setNewScreen(new RescueTitleScreen());
    }

    @Override protected void init() {
        super.init();
        left = Math.max(12, width / 13);
        column = Math.min(192, width * 43 / 100);
        int gap = Math.min(25, Math.max(17, (height - 64) / 6));
        top = Math.max(36, (height - gap * 6) / 2 + 12);
        for (var child : children()) {
            if (!(child instanceof AbstractWidget widget) || !(widget.getMessage().getContents() instanceof TranslatableContents text)) continue;
            int half = (column - 3) / 2;
            switch (text.getKey()) {
                case "menu.singleplayer", "menu.playdemo" -> position(widget, 0, 0, column, gap);
                case "menu.multiplayer", "menu.resetdemo" -> position(widget, 0, 1, column, gap);
                case "menu.online" -> position(widget, 0, 2, column, gap);
                case "fml.menu.mods" -> position(widget, 0, 3, column, gap);
                case "menu.options" -> position(widget, 0, 4, half, gap);
                case "menu.quit" -> position(widget, half + 3, 4, half, gap);
                case "options.language" -> position(widget, 0, 5, 20, gap);
                case "options.accessibility" -> position(widget, 24, 5, 20, gap);
                case "title.credits" -> widget.setPosition(left, height - 13);
            }
        }
    }

    private void position(AbstractWidget widget, int offset, int row, int span, int gap) {
        widget.setPosition(left + offset, top + row * gap);
        widget.setWidth(span); widget.setHeight(Math.min(20, gap - 2));
    }

    @Override public void render(GuiGraphics gui, int mouseX, int mouseY, float partialTick) {
        EndMargin.paint(gui);
        if (minecraft.getOverlay() != null) return;
        long now = Util.getMillis();
        boolean animate = minecraft.options.screenEffectScale().get() > 0;
        if (firstFrame) {
            firstFrame = false;
            if (RescueLoading.takeTransition() && animate) transitionStart = now;
        }
        long elapsed = transitionStart < 0 || !animate ? 1600 : now - transitionStart;
        float motion = ease(elapsed / 800f);
        menuOpacity = ease((elapsed - 800) / 650f);
        RescueLoading.title(gui, left, top - 22, motion);
        if (elapsed < 650) RescueLoading.details(gui, 1, 1 - ease(elapsed / 650f));
        int alpha = Math.round(255 * menuOpacity);
        acceptingInput = alpha >= 128;
        for (var renderable : renderables) {
            if (renderable instanceof AbstractWidget widget) widget.setAlpha(menuOpacity);
            if (alpha >= 4) renderable.render(gui, mouseX, mouseY, partialTick);
        }
        if (alpha < 4) return;
        gui.drawString(font, Component.translatable("rescue.menu.series"), left, top - 33, alpha << 24 | 0x92a8d7);
        if (menuOpacity == 1) {
            if (portraitStart < 0) {
                portraitStart = transitionStart >= 0 && animate ? now : now - MenuPortraits.INTRO;
            }
            MenuPortraits.paint(gui, animate ? now - portraitStart : MenuPortraits.INTRO, Math.max(width / 2, left + column + 7));
        }
        ClientHooks.renderMainMenu(this, gui, font, width, height, alpha << 24);
    }

    @Override public boolean mouseClicked(double mouseX, double mouseY, int button) {
        return acceptingInput && super.mouseClicked(mouseX, mouseY, button);
    }

    @Override public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        return acceptingInput && super.keyPressed(keyCode, scanCode, modifiers);
    }

    private static float ease(float phase) {
        float bounded = Mth.clamp(phase, 0, 1);
        return bounded * bounded * (3 - 2 * bounded);
    }
}
