package com.autologin;

import net.minecraft.client.gui.components.tabs.GridLayoutTab;
import net.minecraft.client.gui.components.tabs.MenuTabBar;
import net.minecraft.client.gui.components.tabs.TabManager;
import net.minecraft.client.gui.components.tabs.TabNavigationBar;
import net.minecraft.network.chat.Component;

public final class MultiplayerTabs {
    public static final int SERVERS = 0;
    public static final int PASSWORDS = 1;

    private MultiplayerTabs() {}

    public static TabNavigationBar create(int width, int selected, Runnable switchScreen) {
        var servers = new GridLayoutTab();
        var passwords = new GridLayoutTab();
        var manager = new TabManager(widget -> {}, widget -> {}, tab -> {
            if (tab != (selected == SERVERS ? servers : passwords)) switchScreen.run();
        }, tab -> {});
        var tabs = MenuTabBar.builder(manager, width)
                .addTab(Component.translatable("menu.multiplayer"), servers)
                .addTab(Component.translatable("autologin.multiplayer.password_manager"), passwords).build();
        resize(tabs, width);
        tabs.selectTab(selected, false);
        return tabs;
    }

    public static void resize(TabNavigationBar tabs, int width) {
        tabs.arrangeElements(width);
    }
}
