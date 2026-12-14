package com.autologin;

import java.util.ArrayList;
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
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

final class ModalDialog extends Screen {
    private static final Identifier BACKGROUND = Identifier.withDefaultNamespace("popup/background");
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

    @Override
    public void resize(int width, int height) {
        if (parent != null) parent.resize(width, height);
        super.resize(width, height);
    }

    @Override
    public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
        if (minecraft.level == null) renderPanorama(graphics, delta);
        if (parent != null) parent.render(graphics, -1, -1, delta);
        graphics.nextStratum();
        renderBlurredBackground(graphics);
        renderTransparentBackground(graphics);
        graphics.blitSprite(RenderPipelines.GUI_TEXTURED, BACKGROUND, layout.getX() - PADDING,
                layout.getY() - PADDING, layout.getWidth() + 2 * PADDING, layout.getHeight() + 2 * PADDING);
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
