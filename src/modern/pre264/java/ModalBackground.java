package com.autologin;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.resources.Identifier;
import net.minecraft.network.chat.Component;
import net.minecraft.client.renderer.RenderPipelines;

abstract class ModalBackground extends Screen {
    private static final Identifier BACKGROUND = Identifier.withDefaultNamespace("popup/background");
    protected final Screen parent;

    ModalBackground(Screen parent, Component title) {
        super(title);
        this.parent = parent;
    }

    protected abstract int dialogX();
    protected abstract int dialogY();
    protected abstract int dialogWidth();
    protected abstract int dialogHeight();

    @Override
    public void extractBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
        if (parent != null) {
            if (minecraft.level == null) extractPanorama(graphics, delta);
            parent.extractRenderState(graphics, -1, -1, delta);
            graphics.nextStratum();
            extractBlurredBackground(graphics);
            extractTransparentBackground(graphics);
        } else {
            super.extractBackground(graphics, mouseX, mouseY, delta);
        }
        graphics.blitSprite(RenderPipelines.GUI_TEXTURED, BACKGROUND, dialogX(), dialogY(), dialogWidth(), dialogHeight());
    }
}
