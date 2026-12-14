package com.autologin;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

final class AuthPresentation {
    private AuthPresentation() {}

    static Screen currentScreen(Minecraft client) {
        return AutoLoginScreen.currentScreen(client);
    }

    static boolean isOpen(Minecraft client) {
        return currentScreen(client) instanceof ModalDialog;
    }

    static void show(Minecraft client, Screen screen) {
        client.setScreenAndShow(screen);
    }

    static Screen create(Minecraft client, Component title, Component message, Runnable accept, Runnable decline) {
        var dialog = new ModalDialog(currentScreen(client), title, message)
                .button(Component.translatable(decline == null ? "gui.close" : "autologin.dialog.accept"), accept);
        if (decline != null) dialog.button(Component.translatable("autologin.dialog.refuse"), decline);
        return dialog;
    }
}
