package com.autologin;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

abstract class ScreenRenderBridge extends Screen {
    ScreenRenderBridge(Component title) {
        super(title);
    }

    @Override
    public final void extractRenderState(GuiGraphicsExtractor gui, int mouseX, int mouseY, float partialTick) {
        extractContent(gui, mouseX, mouseY, () -> super.extractRenderState(gui, mouseX, mouseY, partialTick));
    }

    protected abstract void extractContent(GuiGraphicsExtractor gui, int mouseX, int mouseY, Runnable extractWidgets);

    protected void renderSettings(ClothSettings settings, GuiGraphicsExtractor gui, int mouseX, int mouseY) {
        settings.render(mouseX, mouseY, (entry, index, x, y, width, height, left, right, hovered, label, labelHeight) -> {
            if (hovered) gui.fill(left, y, right, y + height - 2, 0x303F3F3F);
            if (label != null) gui.text(font, label, x, y + ScreenSpacing.SETTINGS_LABEL_INSET, 0xFFFFFFFF);
            entry.extractRenderState(gui, index, y + labelHeight, x, width, entry.getItemHeight(), mouseX, mouseY, hovered, 0.0F);
        });
    }

    static void setWidgetVisible(AbstractWidget widget, boolean visible) {
        widget.visible = visible;
    }

    static boolean isWidgetVisible(AbstractWidget widget) {
        return widget.visible;
    }

    abstract static class PasswordEditBox extends EditBox {
        PasswordEditBox(Font font, int x, int y, int width, int height, Component hint) {
            super(font, x, y, width, height, hint);
        }

        @Override
        public final void extractWidgetRenderState(GuiGraphicsExtractor gui, int mouseX, int mouseY, float partialTick) {
            if (isFocused()) {
                super.extractWidgetRenderState(gui, mouseX, mouseY, partialTick);
            } else {
                extractMaskedText(gui);
            }
        }

        protected abstract void extractMaskedText(GuiGraphicsExtractor gui);
    }
}
