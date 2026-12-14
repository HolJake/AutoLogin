package com.autologin;

import net.minecraft.client.gui.components.tabs.GridLayoutTab;
import net.minecraft.client.gui.components.tabs.Tab;
import net.minecraft.client.gui.components.tabs.TabManager;
import net.minecraft.client.gui.components.tabs.TabNavigationBar;
import net.minecraft.network.chat.Component;

public final class MultiplayerTabs {
    public static final int SERVERS = 0;
    public static final int PASSWORDS = 1;

    private MultiplayerTabs() {}

    public static TabNavigationBar create(int width, int selected, Runnable switchScreen) {
        Tab servers = new GridLayoutTab(Component.translatable("menu.multiplayer"));
        Tab passwords = new GridLayoutTab(Component.translatable("autologin.multiplayer.password_manager"));
        Tab current = selected == SERVERS ? servers : passwords;
        TabManager manager = new TabManager(widget -> {}, widget -> {}) {
            @Override
            public void setCurrentTab(Tab tab, boolean playSound) {
                if (tab == current) super.setCurrentTab(tab, playSound);
                else switchScreen.run();
            }
        };

        TabNavigationBar tabs = TabNavigationBar.builder(manager, width).addTabs(servers, passwords).build();
        tabs.arrangeElements();
        tabs.selectTab(selected, false);
        return tabs;
    }
}
