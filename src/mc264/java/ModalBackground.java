package com.autologin;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.resources.Identifier;
import net.minecraft.network.chat.Component;
import net.minecraft.client.gui.GuiPipeline;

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
    public void extractBackground(GuiGraphicsExtractor graphics) {
        if (parent != null) {
            if (minecraft.level == null) extractPanorama(graphics);
            graphics.extractWithoutMouse(() -> parent.extractRenderState(graphics));
            graphics.nextStratum();
            extractBlurredBackground(graphics);
            extractTransparentBackground(graphics);
        } else {
            super.extractBackground(graphics);
        }
        graphics.blitSprite(GuiPipeline.TEXTURED, BACKGROUND, dialogX(), dialogY(), dialogWidth(), dialogHeight());
    }
}
