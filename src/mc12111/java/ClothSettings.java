package com.autologin;

import java.util.List;
import java.util.Objects;
import me.shedaniel.clothconfig2.api.AbstractConfigEntry;
import me.shedaniel.clothconfig2.api.AbstractConfigListEntry;
import me.shedaniel.clothconfig2.api.ConfigBuilder;
import me.shedaniel.clothconfig2.api.ConfigEntryBuilder;
import me.shedaniel.clothconfig2.gui.AbstractConfigScreen;
import me.shedaniel.clothconfig2.gui.widget.DynamicElementListWidget;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

final class ClothSettings {
    private static final int HIGHLIGHT = 0x303F3F3F;
    private static final int HIGHLIGHT_PADDING = ScreenSpacing.SETTINGS_HIGHLIGHT_INSET;

    private final Font font;
    private final int x;
    private final int top;
    private final int width;
    private final boolean compact;
    private final Runnable save;
    private final List<Row> rows;

    ClothSettings(AutoLoginConfig config, Font font, int x, int top, int width, int bottom, Runnable save) {
        this.font = font;
        this.x = x;
        this.top = top;
        this.width = width;
        this.save = save;

        Component autoLogin = Component.translatable("autologin.screen.auto_login");
        Component remember = Component.translatable("autologin.screen.offer_password_saving");
        Component domains = Component.translatable("autologin.screen.share_subdomains");
        Component delay = Component.translatable("autologin.screen.delay_short");
        int longestLabel = List.of(autoLogin, remember, domains, delay).stream()
                .mapToInt(font::width).max().orElse(0);
        // Cloth reserves 150 pixels for its value and reset controls.
        compact = width < longestLabel + 150 + ScreenSpacing.PANEL_PADDING;

        ConfigBuilder configBuilder = ConfigBuilder.create().setTitle(Component.translatable("autologin.screen.settings"));
        var category = configBuilder.getOrCreateCategory(Component.translatable("autologin.screen.settings"));
        ConfigEntryBuilder builder = configBuilder.entryBuilder();
        AutoLoginConfig defaults = new AutoLoginConfig();
        rows = List.of(
                new Row(autoLogin, builder.startBooleanToggle(fieldName(autoLogin), config.autoLoginEnabled)
                        .setDefaultValue(defaults.autoLoginEnabled)
                        .setSaveConsumer(value -> config.autoLoginEnabled = value).build()),
                new Row(remember, builder.startBooleanToggle(fieldName(remember), config.autoSavePasswords)
                        .setDefaultValue(defaults.autoSavePasswords)
                        .setSaveConsumer(value -> config.autoSavePasswords = value).build()),
                new Row(domains, builder.startBooleanToggle(fieldName(domains), config.matchSubdomains)
                        .setDefaultValue(defaults.matchSubdomains)
                        .setSaveConsumer(value -> config.matchSubdomains = value).build()),
                new Row(delay, builder.startLongField(fieldName(delay), config.loginDelayMs)
                        .setMin(0).setMax(60000).setDefaultValue(defaults.loginDelayMs)
                        .setSaveConsumer(value -> config.loginDelayMs = value).build())
        );
        rows.forEach(row -> category.addEntry(row.entry));
        var clothScreen = (AbstractConfigScreen) configBuilder.build();
        rows.forEach(row -> {
            row.entry.setScreen(clothScreen);
            attachToList(row.entry, bottom);
        });
    }

    private <T> void attachToList(AbstractConfigListEntry<T> entry, int bottom) {
        // Cloth entries use their list bounds for hover detection even when rendered in another screen.
        var list = new DynamicElementListWidget<AbstractConfigEntry<T>>(
                Minecraft.getInstance(), width, bottom, top, bottom, Screen.MENU_BACKGROUND) {};
        list.setLeftPos(x);
        entry.setParent(list);
    }

    private Component fieldName(Component label) {
        return compact ? Component.empty() : label;
    }

    List<AbstractWidget> controls() {
        return rows.stream().flatMap(row -> row.entry.children().stream()).map(AbstractWidget.class::cast).toList();
    }

    void saveChanges() {
        boolean changed = false;
        for (Row row : rows) {
            if (row.saveIfChanged()) changed = true;
        }
        if (changed) save.run();
    }

    void render(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
        int y = top;
        int labelHeight = compact ? font.lineHeight + ScreenSpacing.SETTINGS_LABEL_INSET + ScreenSpacing.LABEL_GAP : 0;
        for (int i = 0; i < rows.size(); i++) {
            Row row = rows.get(i);
            int height = row.entry.getItemHeight() + labelHeight;
            int highlightLeft = x - HIGHLIGHT_PADDING;
            int highlightRight = x + width + HIGHLIGHT_PADDING;
            boolean hovered = mouseX >= highlightLeft && mouseX < highlightRight && mouseY >= y && mouseY < y + height;
            if (hovered) graphics.fill(highlightLeft, y, highlightRight, y + height - 2, HIGHLIGHT);
            if (compact) graphics.drawString(font, row.label, x, y + ScreenSpacing.SETTINGS_LABEL_INSET, 0xFFFFFFFF);
            row.entry.render(graphics, i, y + labelHeight, x, width, row.entry.getItemHeight(), mouseX, mouseY, hovered, delta);
            if (hovered) row.entry.getConfigError().ifPresent(error -> graphics.setTooltipForNextFrame(error, mouseX, mouseY));
            y += height;
        }
    }

    private static final class Row {
        private final Component label;
        private final AbstractConfigListEntry<?> entry;
        private Object savedValue;

        Row(Component label, AbstractConfigListEntry<?> entry) {
            this.label = label;
            this.entry = entry;
            this.savedValue = entry.getValue();
        }

        boolean saveIfChanged() {
            Object value = entry.getValue();
            if (value == null || Objects.equals(savedValue, value) || entry.getConfigError().isPresent()) return false;
            entry.save();
            savedValue = value;
            return true;
        }
    }
}
