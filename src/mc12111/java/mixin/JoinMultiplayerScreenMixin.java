package com.autologin.preview.mixin;

import com.autologin.AutoLoginScreen;
import com.autologin.MultiplayerTabs;
import com.autologin.TabbedMultiplayerScreen;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.components.tabs.TabNavigationBar;
import net.minecraft.client.gui.layouts.HeaderAndFooterLayout;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.multiplayer.JoinMultiplayerScreen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(JoinMultiplayerScreen.class)
abstract class JoinMultiplayerScreenMixin extends Screen implements TabbedMultiplayerScreen {
    @Unique
    private TabNavigationBar autologin$tabs;

    protected JoinMultiplayerScreenMixin(Component title) {
        super(title);
    }

    @Redirect(method = "init", at = @At(value = "INVOKE", target =
            "Lnet/minecraft/client/gui/layouts/HeaderAndFooterLayout;addTitleHeader(Lnet/minecraft/network/chat/Component;Lnet/minecraft/client/gui/Font;)V"))
    private void autologin$replaceTitle(HeaderAndFooterLayout layout, Component title, Font font) {
        autologin$tabs = MultiplayerTabs.create(width, MultiplayerTabs.SERVERS, () -> AutoLoginScreen.open(minecraft));
        layout.setHeaderHeight(autologin$tabs.getRectangle().bottom());
        addRenderableWidget(autologin$tabs);
    }

    @Inject(method = "repositionElements", at = @At("TAIL"))
    private void autologin$resizeTabs(CallbackInfo ci) {
        if (autologin$tabs != null) {
            autologin$tabs.setWidth(width);
            autologin$tabs.arrangeElements();
            // Minecraft reuses the same screen when returning from the manager.
            autologin$tabs.selectTab(MultiplayerTabs.SERVERS, false);
        }
    }

    @Inject(method = "keyPressed", at = @At("HEAD"), cancellable = true)
    private void autologin$handleTabShortcut(KeyEvent event, CallbackInfoReturnable<Boolean> cir) {
        if (autologin$tabs != null && autologin$tabs.keyPressed(event)) cir.setReturnValue(true);
    }
}
