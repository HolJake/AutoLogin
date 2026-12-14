package com.autologin;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.PopupScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

final class AuthPresentation {
    private AuthPresentation() {}

    static Screen currentScreen(Minecraft client) {
        return AutoLoginScreen.currentScreen(client);
    }

    static boolean isOpen(Minecraft client) {
        return currentScreen(client) instanceof PopupScreen;
    }

    static void show(Minecraft client, Screen screen) {
        client.setScreenAndShow(screen);
    }

    static Screen create(Minecraft client, Component title, Component message, Runnable accept, Runnable decline) {
        Screen parent = currentScreen(client);
        Screen background = parent != null ? parent : new Screen(Component.empty()) {
            @Override
            public boolean isPauseScreen() {
                return false;
            }

            @Override
            public void tick() {
                show(client, null);
            }
        };
        var popup = new PopupScreen.Builder(background, title).addMessage(message)
                .setWidth(Math.min(300, client.getWindow().getGuiScaledWidth() - 48))
                .addButton(Component.translatable(decline == null ? "gui.close" : "autologin.dialog.accept"), button -> {
                    show(client, parent);
                    accept.run();
                });
        if (decline != null) popup.addButton(Component.translatable("autologin.dialog.refuse"), button -> {
            show(client, parent);
            decline.run();
        });
        return popup.build();
    }
}
