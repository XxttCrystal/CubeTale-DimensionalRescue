package com.xxttcrystal.cube_tale_dimensional_rescue.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.xxttcrystal.cube_tale_dimensional_rescue.DimensionalRescue;
import com.xxttcrystal.cube_tale_dimensional_rescue.api.CharacterDefinition;
import javax.annotation.Nullable;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

/** Shared character dossier sprites, crest fallback and native-size controls. */
public final class CharacterGui {
    private static final int TITLE_GOLD = 0xFFFFF4D6, BODY_TEXT = 0xFFE6DFF7, MUTED_TEXT = 0xFF74679E;
    private CharacterGui() {}

    public static ResourceLocation sprite(String name) {
        return ResourceLocation.fromNamespaceAndPath(DimensionalRescue.MOD_ID, "character_selection/" + name);
    }

    public static void drawCharacterIcon(GuiGraphics gui, @Nullable CharacterDefinition definition, int x, int y) {
        Minecraft minecraft = Minecraft.getInstance();
        ResourceLocation icon = definition == null ? null : definition.icon();
        if (icon != null) {
            if (minecraft.getResourceManager().getResource(icon.withPrefix("textures/gui/sprites/").withSuffix(".png")).isPresent()) {
                gui.blitSprite(icon, x, y, 16, 16);
                return;
            }
            ResourceLocation direct = icon.getPath().endsWith(".png") ? icon : icon.withPrefix("textures/").withSuffix(".png");
            if (minecraft.getResourceManager().getResource(direct).isPresent()) {
                gui.blit(direct, x, y, 0, 0, 16, 16, 16, 16);
                return;
            }
        }
        gui.blitSprite(sprite("default_crest"), x, y, 16, 16);
    }

    /** Tile the straight edges and keep the 208x184 dossier's golden corners and centre ornament pixel-aligned. */
    public static void frame(GuiGraphics g, int x, int y, int w, int h) {
        RenderSystem.enableBlend();
        var border = sprite("window_border");
        for (int edge : new int[]{0, 1}) {
            int v = edge * 174, row = y + edge * (h - 10);
            g.blitSprite(border, 208, 184, 0, v, x, row, 12, 10);
            g.blitSprite(border, 208, 184, 196, v, x + w - 12, row, 12, 10);
            int mid = x + (w - 24) / 2;
            g.blitSprite(border, 208, 184, 92, v, mid, row, 24, 10);
            for (int i = x + 12; i < x + w - 12;) {
                if (i == mid) { i += 24; continue; }
                int span = Math.min(78, (i < mid ? mid : x + w - 12) - i);
                g.blitSprite(border, 208, 184, 13, v, i, row, span, 10);
                i += span;
            }
            for (int i = 10; i < h - 10; i += 110) {
                g.blitSprite(border, 208, 184, edge * 198, 43, x + edge * (w - 10), y + i, 10, Math.min(110, h - 10 - i));
            }
        }
    }

    public static void namePlate(GuiGraphics g, int x, int y, int width) {
        var plate = sprite("name_plate");
        g.blitSprite(plate, 188, 28, 0, 0, x, y, 28, 28);
        for (int i = 28; i < width - 37; i += 120)
            g.blitSprite(plate, 188, 28, 30, 0, x + i, y, Math.min(120, width - 37 - i), 28);
        g.blitSprite(plate, 188, 28, 151, 0, x + width - 37, y, 37, 28);
    }

    public static final class ArcaneButton extends Button {
        private final ResourceLocation normalSprite;
        private final ResourceLocation hoverSprite;
        private final ResourceLocation disabledSprite;
        private final int labelMargin;

        public ArcaneButton(int x, int y, int width, int height, Component message,
                     String normal, String hover, String disabled, int labelMargin, OnPress onPress) {
            super(x, y, width, height, message, onPress, DEFAULT_NARRATION);
            this.normalSprite = sprite(normal);
            this.hoverSprite = sprite(hover);
            this.disabledSprite = sprite(disabled);
            this.labelMargin = labelMargin;
        }

        @Override
        protected void renderWidget(GuiGraphics gui, int mouseX, int mouseY, float partialTick) {
            RenderSystem.enableBlend();
            ResourceLocation chosen = !active ? disabledSprite : isHoveredOrFocused() ? hoverSprite : normalSprite;
            gui.blitSprite(chosen, getX(), getY(), width, height);
            if (labelMargin <= 0) return;
            Font font = Minecraft.getInstance().font;
            int color = !active ? MUTED_TEXT : isHoveredOrFocused() ? TITLE_GOLD : BODY_TEXT;
            renderScrollingString(gui, font, labelMargin, color);
        }
    }
}
