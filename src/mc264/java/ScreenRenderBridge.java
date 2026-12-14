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
    public final void extractRenderState(GuiGraphicsExtractor gui) {
        extractContent(gui, gui.mouseX(), gui.mouseY(), () -> super.extractRenderState(gui));
    }

    protected abstract void extractContent(GuiGraphicsExtractor gui, int mouseX, int mouseY, Runnable extractWidgets);

    static void setWidgetVisible(AbstractWidget widget, boolean visible) {
        widget.setVisible(visible);
    }

    static boolean isWidgetVisible(AbstractWidget widget) {
        return widget.isVisible();
    }

    abstract static class PasswordEditBox extends EditBox {
        PasswordEditBox(Font font, int x, int y, int width, int height, Component hint) {
            super(font, x, y, width, height, hint);
        }

        @Override
        public final void extractWidgetRenderState(GuiGraphicsExtractor gui) {
            if (isFocused()) {
                super.extractWidgetRenderState(gui);
            } else {
                extractMaskedText(gui);
            }
        }

        protected abstract void extractMaskedText(GuiGraphicsExtractor gui);
    }
}
