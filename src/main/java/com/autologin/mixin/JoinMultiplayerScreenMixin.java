package com.autologin.mixin;

import com.autologin.AutoLoginScreen;
import com.autologin.MultiplayerTabs;
import com.autologin.TabbedMultiplayerScreen;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.layouts.HeaderAndFooterLayout;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.multiplayer.JoinMultiplayerScreen;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(JoinMultiplayerScreen.class)
abstract class JoinMultiplayerScreenMixin extends Screen implements TabbedMultiplayerScreen {
    protected JoinMultiplayerScreenMixin(Component title) {
        super(title);
    }

    @Redirect(method = "render", at = @At(value = "INVOKE", target =
            "Lnet/minecraft/client/gui/GuiGraphics;drawCenteredString(Lnet/minecraft/client/gui/Font;Lnet/minecraft/network/chat/Component;III)V"),
            require = 0)
    private void autologin$hideLegacyTitle(GuiGraphics graphics, Font font, Component title, int x, int y, int color) {}

    @Redirect(method = "init", at = @At(value = "INVOKE", target =
            "Lnet/minecraft/client/gui/layouts/HeaderAndFooterLayout;addTitleHeader(Lnet/minecraft/network/chat/Component;Lnet/minecraft/client/gui/Font;)V"),
            require = 0)
    private void autologin$replaceTitle(HeaderAndFooterLayout layout, Component title, Font font) {
        layout.setHeaderHeight(32);
    }

    @Inject(method = "init", at = @At("TAIL"))
    private void autologin$addTabs(CallbackInfo ci) {
        addRenderableWidget(MultiplayerTabs.create(width, MultiplayerTabs.SERVERS, () -> AutoLoginScreen.open(minecraft)));
    }
}
