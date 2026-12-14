package com.autologin;

import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;

final class ScreenButtons {
    private ScreenButtons() {}

    static void add(Screen screen, Button button) {
        Screens.getWidgets(screen).add(button);
    }
}
