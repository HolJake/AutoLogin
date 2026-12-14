package com.autologin;

import net.minecraft.client.gui.Font;
import net.minecraft.network.chat.Component;

final class ScreenSpacing {
    static final int PANEL_TOP = 36;
    static final int PANEL_PADDING = 8;
    static final int CONTROL_HEIGHT = 20;
    static final int CONTROL_GAP = 4;
    static final int LABEL_GAP = 3;
    static final int GROUP_GAP = 12;
    static final int STATUS_HEIGHT = 36;
    static final int DIALOG_PADDING = 12;
    static final int DIALOG_GAP = 8;
    static final int SETTINGS_HIGHLIGHT_INSET = 6;
    static final int SETTINGS_LABEL_INSET = 2;
    static final int ACCOUNT_TEXT_PADDING_X = 6;
    static final int ACCOUNT_TEXT_PADDING_Y = 5;
    static final int ACCOUNT_ROW_GAP = 3;

    private ScreenSpacing() {}

    static int accountRowHeight(Font font) {
        return 2 * font.lineHeight + LABEL_GAP + 2 * ACCOUNT_TEXT_PADDING_Y + ACCOUNT_ROW_GAP;
    }

    static int sidebarWidth(int screenWidth, int longestLabel) {
        int minimum = longestLabel + 2 * (PANEL_PADDING + CONTROL_GAP);
        return Math.clamp(Math.max(screenWidth / 4, minimum), 88, 160);
    }

    static boolean fitsControl(Font font, Component label, int width) {
        return font.width(label) + 2 * CONTROL_GAP <= width;
    }

    static Component fitLabel(Font font, Component label, int width) {
        if (font.width(label) <= width) return label;
        String suffix = "…";
        String start = font.plainSubstrByWidth(label.getString(), Math.max(0, width - font.width(suffix)));
        return Component.literal(start + suffix);
    }
}
