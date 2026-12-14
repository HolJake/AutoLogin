package com.autologin;

import static com.autologin.ScreenSpacing.GROUP_GAP;
import static com.autologin.ScreenSpacing.LABEL_GAP;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.MultiLineTextWidget;
import net.minecraft.client.gui.components.ObjectSelectionList;
import net.minecraft.client.gui.components.StringWidget;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.components.tabs.TabNavigationBar;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.util.FormattedCharSequence;

public final class AutoLoginScreen extends Screen {
    private enum Page {
        SERVERS("servers"), SETTINGS("settings"), TRIGGERS("triggers"), TRANSFER("transfer");

        private final Component title;

        Page(String name) {
            title = tr(name);
        }
    }

    private static final int PADDING = ScreenSpacing.PANEL_PADDING;
    private static final int TOP = ScreenSpacing.PANEL_TOP;
    private static final int WIDGET_HEIGHT = ScreenSpacing.CONTROL_HEIGHT;
    private static final int GAP = ScreenSpacing.CONTROL_GAP;

    private final Screen parent;
    private final AutoLoginConfig config = AutoLoginMod.getConfig();
    private final List<AbstractWidget> pageWidgets = new ArrayList<>();
    private Page page = Page.SERVERS;
    private TabNavigationBar tabs;
    private Panel sidebar;
    private Panel content;
    private Panel serverList;
    private Panel serverEditor;
    private boolean editorVisible;
    private ServerListControls serverListControls;
    private ClothSettings settings;
    private Component status = Component.empty();

    public AutoLoginScreen(Screen parent) {
        super(Component.translatable("autologin.multiplayer.password_manager"));
        this.parent = parent;
    }

    public static void open(Minecraft client) {
        client.setScreen(new AutoLoginScreen(client.screen));
    }

    public static boolean isOpen(Minecraft client) {
        return client.screen instanceof AutoLoginScreen;
    }

    @Override
    protected void init() {
        tabs = parent instanceof TabbedMultiplayerScreen
                ? addRenderableWidget(MultiplayerTabs.create(width, MultiplayerTabs.PASSWORDS, this::onClose)) : null;

        int longestLabel = 0;
        for (Page item : Page.values()) {
            longestLabel = Math.max(longestLabel, font.width(item.title));
        }
        int sidebarWidth = ScreenSpacing.sidebarWidth(width, longestLabel);
        int contentX = sidebarWidth + 2 * PADDING;
        int contentWidth = width - contentX - PADDING;
        int bottom = height - ScreenSpacing.STATUS_HEIGHT;
        int serverListWidth = (contentWidth - PADDING) * 44 / 100;
        sidebar = new Panel(PADDING, sidebarWidth, bottom);
        content = new Panel(contentX, contentWidth, bottom);
        serverList = new Panel(contentX, serverListWidth, bottom);
        serverEditor = new Panel(contentX + serverListWidth + PADDING, contentWidth - serverListWidth - PADDING, bottom);
        EntryList<Page> sections = addRenderableWidget(new EntryList<>(sidebar.x, sidebar.innerTop(), sidebar.width,
                bottom - sidebar.innerTop() - PADDING, WIDGET_HEIGHT + GAP, next -> {
                    if (next != page) {
                        page = next;
                        status = Component.empty();
                        showPage();
                    }
                }));
        for (Page item : Page.values()) {
            var entry = sections.addRow(item, item.title, Component.empty());
            if (item == page) sections.setSelected(entry);
        }
        pageWidgets.clear();
        showPage();
    }

    private void showPage() {
        saveSettings();
        settings = null;
        serverListControls = null;
        if (pageWidgets.contains(getFocused())) setFocused(null);
        pageWidgets.forEach(this::removeWidget);
        pageWidgets.clear();
        editorVisible = false;
        switch (page) {
            case SERVERS -> showServers();
            case SETTINGS -> showSettings();
            case TRIGGERS -> showTriggers();
            case TRANSFER -> showTransfer();
        }
    }

    private void showServers() {
        int formX = serverEditor.innerX();
        int formY = serverEditor.innerTop();
        int formWidth = serverEditor.innerWidth();
        int rowStep = WIDGET_HEIGHT + GAP + font.lineHeight + LABEL_GAP;
        int actionsY = formY + 3 * rowStep;
        EditBox address = labeledField(formX, formY, formWidth, "address", "address_hint", 255);
        String nicknameLabel = font.width(tr("nickname")) <= formWidth ? "nickname" : "nickname_short";
        EditBox nickname = labeledField(formX, formY + rowStep, formWidth, nicknameLabel, "nickname_hint", 64);
        label(formX, formY + 2 * rowStep, formWidth, tr("password"));
        PasswordBox password = widget(new PasswordBox(font, formX, formY + 2 * rowStep + font.lineHeight + LABEL_GAP, formWidth));
        List<AbstractWidget> editor = new ArrayList<>(pageWidgets);
        int actionLabelWidth = Math.max(font.width(tr("save")), font.width(tr("delete")));
        boolean stackButtons = (formWidth - GAP) / 2 < actionLabelWidth + 2 * PADDING;
        int saveWidth = stackButtons ? formWidth : (formWidth - GAP) / 2;
        int deleteX = stackButtons ? formX : formX + saveWidth + GAP;
        int deleteY = stackButtons ? actionsY + WIDGET_HEIGHT + GAP : actionsY;
        int deleteWidth = stackButtons ? formWidth : formWidth - saveWidth - GAP;

        int newY = content.bottom - PADDING - WIDGET_HEIGHT;
        int listTop = content.innerTop() + font.lineHeight + GAP;
        StringWidget accounts = label(content.innerX(), content.innerTop(), content.innerWidth(), tr("saved_servers"));
        EntryList<String> entries = widget(new EntryList<>(content.x, listTop, content.width,
                newY - GAP - listTop, ScreenSpacing.accountRowHeight(font), entry -> {
            String key = entry == null ? "" : serverKey(entry);
            int separator = key.indexOf('|');
            address.setValue(separator < 0 ? key : key.substring(0, separator));
            address.moveCursorToStart(false);
            String account = entry == null ? AutoLoginMod.activeAccountName(minecraft) : "";
            nickname.setValue(separator < 0 ? (account == null ? "" : account) : key.substring(separator + 1));
            String decoded = entry == null ? "" : PasswordCrypto.decode(entry.substring(entry.indexOf('=') + 1));
            password.setValue(decoded == null ? "" : decoded);
            editorVisible = true;
            resizeServerList(serverList);
            editor.forEach(widget -> widget.visible = true);
            status = Component.empty();
        }));
        config.servers.stream().filter(entry -> entry.indexOf('=') > 0)
                .sorted((first, second) -> serverKey(first).compareToIgnoreCase(serverKey(second)))
                .forEach(entry -> {
                    String key = serverKey(entry);
                    int separator = key.indexOf('|');
                    Component name = Component.literal(separator < 0 ? key : key.substring(0, separator));
                    Component user = separator < 0 ? tr("any_nick") : Component.literal(key.substring(separator + 1));
                    entries.addRow(entry, name, user);
                });
        StringWidget empty = label(content.innerX(), listTop + GAP, content.innerWidth(), tr("empty_servers"));
        empty.visible = entries.children().isEmpty();
        var draft = entries.new Row(null, tr("new"), Component.empty());
        Button add = button(content.innerX(), newY, content.innerWidth(), tr("new"), () -> {
            entries.selectDraft(draft);
            empty.visible = false;
            setFocused(address);
        });
        serverListControls = new ServerListControls(entries, accounts, empty, add);
        resizeServerList(content);
        editor.add(button(formX, actionsY, saveWidth, tr("save"), () -> {
            String host = address.getValue().trim();
            String nick = nickname.getValue().trim();
            String secret = password.getValue();
            if (host.isEmpty() || host.contains("=") || host.contains("|")
                    || nick.contains("=") || nick.contains("|") || secret.isBlank()) {
                status = tr("invalid_server");
                return;
            }
            String key = host + (nick.isEmpty() ? "" : "|" + nick);
            String selected = entries.selectedValue();
            if (selected != null) config.servers.remove(selected);
            config.servers.removeIf(entry -> entry.indexOf('=') > 0 && serverKey(entry).equalsIgnoreCase(key));
            config.servers.add(key + "=" + PasswordCrypto.encode(secret));
            saved("saved");
            showPage();
        }));
        editor.add(button(deleteX, deleteY, deleteWidth, tr("delete"), () -> {
            String selected = entries.selectedValue();
            if (selected == null) return;
            config.servers.remove(selected);
            saved("deleted");
            showPage();
        }));
        editor.forEach(widget -> widget.visible = false);
    }

    private void resizeServerList(Panel panel) {
        int w = panel.innerWidth();
        serverListControls.entries.setWidth(panel.width);
        serverListControls.accounts.setMaxWidth(w).setMessage(
                font.width(tr("saved_servers")) <= w ? tr("saved_servers") : tr("accounts_short"));
        serverListControls.empty.setMaxWidth(w);
        serverListControls.add.setWidth(w);
        serverListControls.add.setMessage(ScreenSpacing.fitsControl(font, tr("new"), w)
                ? tr("new") : tr("new_short"));
    }

    private void showSettings() {
        settings = new ClothSettings(config, font, content.innerX(), content.innerTop(), content.innerWidth(), content.bottom - PADDING,
                () -> saved("saved"));
        settings.controls().forEach(widget -> {
            addWidget(widget);
            pageWidgets.add(widget);
        });
    }

    private void saveSettings() {
        if (settings != null) settings.saveChanges();
    }

    @Override
    public void tick() {
        super.tick();
        saveSettings();
    }

    @Override
    public void removed() {
        saveSettings();
        super.removed();
    }

    private void showTriggers() {
        int x = content.innerX();
        int w = content.innerWidth();
        int top = content.innerTop();
        var help = paragraph(x, top, w, "triggers_help");
        int listTop = help.getY() + help.getHeight() + GAP;
        int lastInputY = content.bottom - PADDING - 2 * WIDGET_HEIGHT - GAP;
        int rowHeight = WIDGET_HEIGHT + GAP;
        int maxListHeight = Math.max(0, lastInputY - GAP - listTop);
        int listHeight = Math.min(maxListHeight, config.triggerWords.size() * rowHeight + GAP);
        int inputY = listTop + listHeight + GAP;
        int formY = inputY + WIDGET_HEIGHT + GAP;
        EditBox trigger = field(x, inputY, w - WIDGET_HEIGHT - GAP, "trigger_hint", 100);
        EntryList<Integer> entries = widget(new EntryList<>(content.x, listTop, content.width,
                listHeight, rowHeight, index -> trigger.setValue(config.triggerWords.get(index))));
        for (int i = 0; i < config.triggerWords.size(); i++) {
            entries.addRow(i, Component.literal(config.triggerWords.get(i)), Component.empty());
        }
        int half = (w - GAP) / 2;
        action(x, formY, half, "add_trigger", "save", () -> {
            String text = trigger.getValue().trim();
            if (text.isEmpty()) return;
            Integer index = entries.selectedValue();
            if (index != null) config.triggerWords.set(index, text);
            else if (config.triggerWords.stream().noneMatch(text::equalsIgnoreCase)) config.triggerWords.add(text);
            saved("saved");
            showPage();
        });
        action(x + half + GAP, formY, w - half - GAP, "remove_trigger", "delete", () -> {
            Integer index = entries.selectedValue();
            if (index == null) return;
            config.triggerWords.remove(index.intValue());
            saved("saved");
            showPage();
        });
        button(x + w - WIDGET_HEIGHT, inputY, WIDGET_HEIGHT, Component.literal("+"), () -> {
            entries.setSelected(null);
            trigger.setValue("");
            setFocused(trigger);
        }).setTooltip(Tooltip.create(tr("trigger_hint")));
    }

    private void showTransfer() {
        int x = content.innerX();
        int top = content.innerTop();
        int w = Math.min(content.innerWidth(), 440);
        var warning = paragraph(x, top, w, "transfer_warning");
        int copyY = top + warning.getHeight() + GAP;
        button(x, copyY, w, tr("copy_key"), () -> {
            minecraft.keyboardHandler.setClipboard(PasswordCrypto.generateTransferKey(config.servers));
            status = tr("copied");
        });
        var instructions = paragraph(x, copyY + WIDGET_HEIGHT + GROUP_GAP, w, "import_help");
        int inputY = instructions.getY() + instructions.getHeight() + LABEL_GAP;
        EditBox transfer = field(x, inputY, w, "paste_key_hint", 32767);
        button(x, transfer.getBottom() + GAP, w, tr("import_key"), () -> {
            List<String> imported = PasswordCrypto.importTransferKey(transfer.getValue().trim());
            if (imported == null) {
                status = tr("invalid_key");
                return;
            }
            for (String entry : imported) {
                String key = serverKey(entry);
                config.servers.removeIf(existing -> existing.indexOf('=') > 0 && serverKey(existing).equalsIgnoreCase(key));
                config.servers.add(entry);
            }
            AutoLoginMod.saveConfig();
            transfer.setValue("");
            status = Component.translatable("autologin.screen.imported", imported.size());
        });
    }

    private void saved(String key) {
        AutoLoginMod.saveConfig();
        status = tr(key);
    }

    private static String serverKey(String entry) {
        return entry.substring(0, entry.indexOf('='));
    }

    private static Component tr(String name) {
        return Component.translatable("autologin.screen." + name);
    }

    private <T extends AbstractWidget> T widget(T widget) {
        pageWidgets.add(widget);
        return addRenderableWidget(widget);
    }

    private MultiLineTextWidget paragraph(int x, int y, int w, String key) {
        var text = new MultiLineTextWidget(tr(key), font).setMaxWidth(w);
        text.setPosition(x, y);
        return widget(text);
    }

    private StringWidget label(int x, int y, int w, Component text) {
        StringWidget label = new StringWidget(text, font).setMaxWidth(w);
        label.setPosition(x, y);
        return widget(label);
    }

    private EditBox labeledField(int x, int y, int w, String title, String hint, int limit) {
        label(x, y, w, tr(title));
        return field(x, y + font.lineHeight + LABEL_GAP, w, hint, limit);
    }

    private EditBox field(int x, int y, int w, String hint, int limit) {
        EditBox box = new EditBox(font, x, y, w, WIDGET_HEIGHT, tr(hint));
        box.setHint(tr(hint));
        box.setMaxLength(limit);
        return widget(box);
    }

    private void action(int x, int y, int w, String key, String shortKey, Runnable run) {
        Component title = tr(key);
        boolean fits = ScreenSpacing.fitsControl(font, title, w);
        Button button = button(x, y, w, fits ? title : tr(shortKey), run);
        if (!fits) button.setTooltip(Tooltip.create(title));
    }

    private Button button(int x, int y, int w, Component text, Runnable action) {
        return widget(Button.builder(text, button -> action.run()).bounds(x, y, w, WIDGET_HEIGHT).build());
    }

    @Override
    public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
        super.renderBackground(graphics, mouseX, mouseY, delta);
        sidebar.render(graphics);
        if (page == Page.SERVERS) {
            (editorVisible ? serverList : content).render(graphics);
            if (editorVisible) serverEditor.render(graphics);
        } else {
            content.render(graphics);
        }
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
        super.render(graphics, mouseX, mouseY, delta);
        if (settings != null) settings.render(graphics, mouseX, mouseY, delta);
        if (tabs == null) graphics.drawCenteredString(font, title, width / 2, 14, 0xFFFFFFFF);
        if (!status.getString().isEmpty()) {
            graphics.drawString(font, font.plainSubstrByWidth(status.getString(), content.innerWidth()),
                    content.innerX(), content.bottom + PADDING, 0xFFE0E0E0);
        }
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        return (tabs != null && tabs.keyPressed(event)) || super.keyPressed(event);
    }

    @Override
    public void onClose() {
        minecraft.setScreen(parent);
    }

    private record Panel(int x, int width, int bottom) {
        int innerX() { return x + PADDING; }
        int innerWidth() { return width - 2 * PADDING; }
        int innerTop() { return TOP + PADDING; }

        void render(GuiGraphics graphics) {
            graphics.fill(x, TOP, x + width, bottom, 0x50000000);
            graphics.hLine(x, x + width - 1, TOP, 0xFF404040);
            graphics.hLine(x, x + width - 1, bottom - 1, 0xFF404040);
        }
    }

    private record ServerListControls(EntryList<String> entries, StringWidget accounts, StringWidget empty, Button add) {}

    private static final class PasswordBox extends EditBox {
        PasswordBox(Font font, int x, int y, int width) {
            super(font, x, y, width, WIDGET_HEIGHT, tr("password"));
            setHint(tr("password_hint"));
            setMaxLength(255);
            addFormatter((text, offset) -> isFocused() ? null
                    : FormattedCharSequence.forward("*".repeat(text.length()), Style.EMPTY));
        }

        @Override
        protected MutableComponent createNarrationMessage() {
            return getMessage().copy();
        }
    }

    private final class EntryList<T> extends ObjectSelectionList<EntryList<T>.Row> {
        private final Consumer<T> onSelect;

        EntryList(int x, int y, int width, int height, int rowHeight, Consumer<T> onSelect) {
            super(AutoLoginScreen.this.minecraft, width, height, y, rowHeight);
            setX(x);
            centerListVertically = false;
            this.onSelect = onSelect;
        }

        Row addRow(T value, Component title, Component subtitle) {
            Row row = new Row(value, title, subtitle);
            addEntry(row);
            return row;
        }

        void selectDraft(Row draft) {
            if (!children().contains(draft)) addEntry(draft);
            setSelected(draft);
            scrollToEntry(draft);
        }

        T selectedValue() {
            Row selected = getSelected();
            return selected == null ? null : selected.value;
        }

        @Override
        public void setSelected(Row row) {
            Row previous = getSelected();
            super.setSelected(row);
            if (row != null && row != previous) onSelect.accept(row.value);
        }

        @Override
        public int getRowWidth() {
            return getWidth() - PADDING - GAP;
        }

        @Override
        protected int scrollBarX() {
            return getRight() - 6;
        }

        @Override
        protected void renderListBackground(GuiGraphics graphics) {}

        @Override
        protected void renderListSeparators(GuiGraphics graphics) {}

        final class Row extends ObjectSelectionList.Entry<Row> {
            private final T value;
            private final Component title;
            private final Component subtitle;

            Row(T value, Component title, Component subtitle) {
                this.value = value;
                this.title = title;
                this.subtitle = subtitle;
            }

            @Override
            public Component getNarration() {
                return subtitle.getString().isEmpty() ? title : title.copy().append(", ").append(subtitle);
            }

            @Override
            public void renderContent(GuiGraphics graphics, int mouseX, int mouseY, boolean hovered, float delta) {
                boolean singleLine = subtitle.getString().isEmpty();
                int paddingX = singleLine ? GAP : ScreenSpacing.ACCOUNT_TEXT_PADDING_X;
                int textX = getContentX() + paddingX;
                int textWidth = getContentWidth() - 2 * paddingX;
                int textHeight = singleLine ? font.lineHeight : 2 * font.lineHeight + LABEL_GAP;
                int textY = getContentYMiddle() - textHeight / 2;
                boolean clipTitle = font.width(title) > textWidth;
                boolean clipSubtitle = !singleLine && font.width(subtitle) > textWidth;
                graphics.drawString(font, clipTitle ? StringWidget.clipText(title, font, textWidth) : title.getVisualOrderText(),
                        textX, textY, 0xFFFFFFFF);
                if (!singleLine) {
                    graphics.drawString(font, clipSubtitle ? StringWidget.clipText(subtitle, font, textWidth) : subtitle.getVisualOrderText(),
                            textX, textY + font.lineHeight + LABEL_GAP, 0xFFA0A0A0);
                }
                if (hovered && (clipTitle || clipSubtitle)) {
                    graphics.setTooltipForNextFrame(getNarration(), mouseX, mouseY);
                }
            }
        }
    }
}
