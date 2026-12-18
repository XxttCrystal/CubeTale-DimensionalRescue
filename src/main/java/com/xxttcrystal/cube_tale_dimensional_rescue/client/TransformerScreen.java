package com.xxttcrystal.cube_tale_dimensional_rescue.client;

import com.xxttcrystal.cube_tale_dimensional_rescue.item.BlackDragonTransformer;
import com.xxttcrystal.cube_tale_dimensional_rescue.item.TransformerEdit;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.CommonComponents;
import net.neoforged.neoforge.network.PacketDistributor;

public final class TransformerScreen extends Screen {
    private final TransformerEdit edit;
    private EditBox name;

    private TransformerScreen(TransformerEdit edit) {
        super(BlackDragonTransformer.message("title"));
        this.edit = edit;
    }

    public static void open(TransformerEdit edit) { Minecraft.getInstance().setScreen(new TransformerScreen(edit)); }

    @Override
    protected void init() {
        String value = name == null ? edit.name() : name.getValue();
        name = addRenderableWidget(new EditBox(font, width / 2 - 100, height / 2 - 10, 200, 20, title));
        name.setMaxLength(16);
        name.setValue(value);
        setInitialFocus(name);
        addRenderableWidget(Button.builder(CommonComponents.GUI_DONE, button -> onClose())
                .bounds(width / 2 - 50, height / 2 + 22, 100, 20).build());
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partial) {
        super.render(graphics, mouseX, mouseY, partial);
        graphics.drawCenteredString(font, title, width / 2, height / 2 - 31, 0xE9D9FF);
    }

    @Override
    public void removed() {
        if (name != null && minecraft.getConnection() != null) {
            PacketDistributor.sendToServer(new TransformerEdit(edit.hand(), edit.session(), name.getValue()));
        }
        super.removed();
    }
}
