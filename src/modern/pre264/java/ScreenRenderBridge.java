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
