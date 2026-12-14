package com.autologin;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.Arrays;

/** Bridges the drawString return type change within Minecraft 1.21.x. */
final class LegacyTextRenderer {
    private static final Class<?>[] ARGUMENTS = {
            Font.class, Component.class, int.class, int.class, int.class, boolean.class
    };
    private static final Method DRAW_STRING = findDrawString();

    private LegacyTextRenderer() {}

    static void draw(GuiGraphics graphics, Font font, Component text, int x, int y, int color) {
        draw(graphics, font, text, x, y, color, false);
    }

    static void draw(GuiGraphics graphics, Font font, Component text,
                     int x, int y, int color, boolean shadow) {
        try {
            DRAW_STRING.invoke(graphics, font, text, x, y, color, shadow);
        } catch (IllegalAccessException | InvocationTargetException e) {
            throw new IllegalStateException("Unable to draw AutoLogin text", e);
        }
    }

    private static Method findDrawString() {
        for (Method method : GuiGraphics.class.getMethods()) {
            if (Arrays.equals(method.getParameterTypes(), ARGUMENTS)) return method;
        }
        throw new IllegalStateException("No compatible GuiGraphics text drawing method");
    }
}
