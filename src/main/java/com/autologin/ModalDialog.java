package com.autologin;

import java.lang.reflect.Method;
import java.util.ArrayList;
import net.fabricmc.loader.api.FabricLoader;
import java.util.List;
import java.util.function.Consumer;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Checkbox;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.MultiLineTextWidget;
import net.minecraft.client.gui.layouts.FrameLayout;
import net.minecraft.client.gui.layouts.LinearLayout;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

final class ModalDialog extends Screen {
    private static final Method BLUR = findBlurMethod();
    private static final boolean IMMEDIATE_RENDERING = BLUR.getParameterCount() == 0 || BLUR.getParameterTypes()[0] == float.class;
    private static final Method NEXT_STRATUM = IMMEDIATE_RENDERING ? null : findNextStratum();
    private static final int PADDING = ScreenSpacing.DIALOG_PADDING;
    private static final int GAP = ScreenSpacing.DIALOG_GAP;
    private static final int MAX_WIDTH = 300;

    private final Screen parent;
    private final Component message;
    private final List<Consumer<LinearLayout>> fields = new ArrayList<>();
    private final List<Action> actions = new ArrayList<>();
    private LinearLayout layout;
    private int contentWidth;

    ModalDialog(Screen parent, Component title, Component message) {
        super(title);
        this.parent = parent;
        this.message = message;
    }

    ModalDialog button(Component label, Runnable action) {
        actions.add(new Action(label, action));
        return this;
    }

    ModalDialog textField(Component label, String initial, Consumer<String> onChange) {
        fields.add(new Consumer<>() {
            private String value = initial;

            @Override
            public void accept(LinearLayout column) {
                var input = new EditBox(font, contentWidth, ScreenSpacing.CONTROL_HEIGHT, label);
                input.setHint(label);
                input.setValue(value);
                input.setResponder(text -> {
                    value = text;
                    onChange.accept(text);
                });
                column.addChild(input);
            }
        });
        return this;
    }

    ModalDialog checkbox(Component label, boolean initial, Consumer<Boolean> onChange) {
        fields.add(new Consumer<>() {
            private boolean selected = initial;

            @Override
            public void accept(LinearLayout column) {
                column.addChild(Checkbox.builder(label, font).selected(selected).maxWidth(contentWidth)
                        .onValueChange((checkbox, value) -> {
                            selected = value;
                            onChange.accept(value);
                        }).build());
            }
        });
        return this;
    }

    @Override
    protected void init() {
        contentWidth = Math.clamp(width - 4 * PADDING, 1, MAX_WIDTH);
        layout = LinearLayout.vertical().spacing(GAP);
        layout.defaultCellSetting().alignHorizontallyCenter();
        layout.addChild(new MultiLineTextWidget(title, font).setMaxWidth(contentWidth).setCentered(true));
        if (!message.getString().isBlank()) {
            layout.addChild(new MultiLineTextWidget(message, font).setMaxWidth(contentWidth).setCentered(true));
        }
        fields.forEach(field -> field.accept(layout));

        if (!actions.isEmpty()) {
            int minimum = actions.stream().mapToInt(action -> font.width(action.label)).max().orElse(0) + 2 * ScreenSpacing.PANEL_PADDING;
            int available = (contentWidth - GAP * (actions.size() - 1)) / actions.size();
            boolean stacked = available < minimum;
            LinearLayout buttons = (stacked ? LinearLayout.vertical() : LinearLayout.horizontal()).spacing(GAP);
            int buttonWidth = stacked ? contentWidth : Math.min(available, Math.max(minimum, 90));
            for (Action action : actions) {
                buttons.addChild(Button.builder(action.label, button -> {
                    onClose();
                    action.callback.run();
                }).size(buttonWidth, ScreenSpacing.CONTROL_HEIGHT).build());
            }
            layout.addChild(buttons, layout.newCellSettings().alignHorizontallyCenter().paddingTop(ScreenSpacing.CONTROL_GAP));
        }

        layout.arrangeElements();
        FrameLayout.alignInRectangle(layout, 0, 0, width, height, 0.5F, 0.5F);
        layout.visitWidgets(this::addRenderableWidget);
    }

    private static Method findBlurMethod() {
        var resolver = FabricLoader.getInstance().getMappingResolver();
        String graphics = resolver.unmapClassName("intermediary", GuiGraphics.class.getName()).replace('.', '/');
        for (Class<?> parameter : List.of(GuiGraphics.class, float.class, void.class)) {
            String descriptor = parameter == void.class ? "()V" : parameter == float.class ? "(F)V" : "(L" + graphics + ";)V";
            String name = resolver.mapMethodName("intermediary", "net.minecraft.class_437", "method_57734", descriptor);
            try {
                Method method = parameter == void.class ? Screen.class.getDeclaredMethod(name) : Screen.class.getDeclaredMethod(name, parameter);
                method.setAccessible(true);
                return method;
            } catch (NoSuchMethodException ignored) {
                // Minecraft has used frame time, no arguments, and the GUI draw state.
            }
        }
        throw new IllegalStateException("Minecraft screen blur is unavailable");
    }

    private static Method findNextStratum() {
        var resolver = FabricLoader.getInstance().getMappingResolver();
        String name = resolver.mapMethodName("intermediary", "net.minecraft.class_332", "method_71048", "()V");
        try {
            return GuiGraphics.class.getMethod(name);
        } catch (NoSuchMethodException e) {
            throw new IllegalStateException("Minecraft GUI stratum is unavailable", e);
        }
    }

    @Override
    public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
        if (parent == null) {
            super.renderBackground(graphics, mouseX, mouseY, delta);
        } else {
            if (minecraft.level == null) renderPanorama(graphics, delta);
            parent.render(graphics, -1, -1, delta);
            try {
                if (IMMEDIATE_RENDERING) {
                    graphics.flush();
                    if (BLUR.getParameterCount() == 0) BLUR.invoke(this);
                    else BLUR.invoke(this, delta);
                } else {
                    NEXT_STRATUM.invoke(graphics);
                    BLUR.invoke(this, graphics);
                }
            } catch (ReflectiveOperationException e) {
                throw new IllegalStateException("Unable to blur the screen", e);
            }
            renderTransparentBackground(graphics);
        }
        int x = layout.getX() - PADDING;
        int y = layout.getY() - PADDING;
        int right = layout.getX() + layout.getWidth() + PADDING;
        int bottom = layout.getY() + layout.getHeight() + PADDING;
        graphics.fill(x, y, right, bottom, 0xFF686868);
        graphics.fill(x + 1, y + 1, right - 1, bottom - 1, 0xF5101010);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void onClose() {
        if (minecraft.screen == this) minecraft.setScreen(parent);
    }

    private record Action(Component label, Runnable callback) {}
}
