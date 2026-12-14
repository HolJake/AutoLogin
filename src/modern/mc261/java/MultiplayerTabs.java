package com.autologin;

import java.util.function.Consumer;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.tabs.Tab;
import net.minecraft.client.gui.components.tabs.TabManager;
import net.minecraft.client.gui.components.tabs.TabNavigationBar;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.network.chat.Component;

public final class MultiplayerTabs {
    public static final int SERVERS = 0;
    public static final int PASSWORDS = 1;

    private MultiplayerTabs() {}

    public static TabNavigationBar create(int width, int selected, Runnable switchScreen) {
        Tab servers = new ScreenTab(Component.translatable("menu.multiplayer"));
        Tab passwords = new ScreenTab(Component.translatable("autologin.multiplayer.password_manager"));
        TabManager manager = new TabManager(widget -> {}, widget -> {}, tab -> {
            if (tab != (selected == SERVERS ? servers : passwords)) switchScreen.run();
        }, tab -> {});
        TabNavigationBar tabs = TabNavigationBar.builder(manager, width).addTabs(servers, passwords).build();
        tabs.arrangeElements();
        tabs.selectTab(selected, false);
        return tabs;
    }

    public static void resize(TabNavigationBar tabs, int width) {
        tabs.updateWidth(width);
        tabs.arrangeElements();
    }

    private record ScreenTab(Component getTabTitle) implements Tab {
        @Override
        public Component getTabExtraNarration() {
            return Component.empty();
        }

        @Override
        public void visitChildren(Consumer<AbstractWidget> visitor) {}

        @Override
        public void doLayout(ScreenRectangle area) {}
    }
}
