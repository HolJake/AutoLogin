package com.autologin;

import static com.autologin.ScreenSpacing.ACCOUNT_ROW_GAP;
import static com.autologin.ScreenSpacing.ACCOUNT_TEXT_PADDING_X;
import static com.autologin.ScreenSpacing.ACCOUNT_TEXT_PADDING_Y;
import static com.autologin.ScreenSpacing.CONTROL_GAP;
import static com.autologin.ScreenSpacing.CONTROL_HEIGHT;
import static com.autologin.ScreenSpacing.GROUP_GAP;
import static com.autologin.ScreenSpacing.LABEL_GAP;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.MultiLineTextWidget;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.components.tabs.TabNavigationBar;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/** A focused, in-game editor; old AutoConfig data remains the storage format. */
public final class AutoLoginScreen extends ScreenRenderBridge {
    private enum Page { SERVERS, SETTINGS, TRIGGERS, TRANSFER }
    private static final int TOP = ScreenSpacing.PANEL_TOP;
    private static final int PADDING = ScreenSpacing.PANEL_PADDING;

    private final Screen parent;
    private final AutoLoginConfig config = AutoLoginMod.getConfig();
    private Page page = Page.SERVERS;
    private int selected = -1;
    private double serverScroll;
    private double targetServerScroll;
    private int selectedTrigger = -1;
    private int triggerOffset;
    private String status = "";
    private final List<Button> serverButtons = new ArrayList<>();
    private EditBox address, nickname, password, trigger, transfer;
    private TabNavigationBar tabs;
    private int sidebarWidth;
    private ClothSettings settings;
    private boolean newServer;

    public AutoLoginScreen(Screen parent) {
        super(Component.translatable("autologin.screen.title"));
        this.parent = parent;
    }

    public static void open(Minecraft client) {
        client.setScreenAndShow(new AutoLoginScreen(currentScreen(client)));
    }

    public static boolean isOpen(Minecraft client) {
        return currentScreen(client) instanceof AutoLoginScreen;
    }

    static Screen currentScreen(Minecraft client) {
        try {
            // Minecraft 26.2 moved the active screen from Minecraft to Gui.
            return (Screen) client.gui.getClass().getMethod("screen").invoke(client.gui);
        } catch (NoSuchMethodException ignored) {
            try {
                return (Screen) Minecraft.class.getField("screen").get(client);
            } catch (ReflectiveOperationException e) {
                throw new IllegalStateException("Unable to read current screen", e);
            }
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("Unable to read current screen", e);
        }
    }

    private Component tr(String name) {
        return Component.translatable("autologin.screen." + name);
    }

    private int panelLeft() { return sidebarWidth + 2 * PADDING; }
    private int panelWidth() { return width - panelLeft() - PADDING; }
    private int panelBottom() { return height - ScreenSpacing.STATUS_HEIGHT; }
    private int listLeft() { return panelLeft() + PADDING; }
    private boolean editorVisible() { return newServer || selected >= 0; }
    private int listWidth() {
        return editorVisible() ? (panelWidth() - PADDING) * 44 / 100 - 2 * PADDING : panelWidth() - 2 * PADDING;
    }
    private int editorLeft() { return listLeft() + listWidth() + 3 * PADDING; }
    private int listTop() { return TOP + PADDING + font.lineHeight + CONTROL_GAP; }
    private int listBottom() { return panelBottom() - PADDING - CONTROL_HEIGHT - CONTROL_GAP; }

    private int accountRowHeight() { return ScreenSpacing.accountRowHeight(font); }

    private int accountCardsHeight(int count) {
        return ACCOUNT_ROW_GAP + count * accountRowHeight();
    }

    private int accountCardTop(int index) {
        return listTop() + ACCOUNT_ROW_GAP + (int) Math.round(index * accountRowHeight() - serverScroll);
    }

    private double maxServerScroll() {
        return Math.max(0, accountCardsHeight(entries().size()) - (listBottom() - listTop()));
    }

    private boolean overServerList(double x, double y) {
        return page == Page.SERVERS && x >= listLeft() && x < listLeft() + listWidth()
                && y >= listTop() && y < listBottom();
    }

    @Override
    protected void init() {
        saveSettings();
        settings = null;
        serverButtons.clear();
        tabs = parent instanceof TabbedMultiplayerScreen
                ? addRenderableWidget(MultiplayerTabs.create(width, MultiplayerTabs.PASSWORDS, this::onClose)) : null;
        int longestLabel = 0;
        for (Page item : Page.values()) {
            longestLabel = Math.max(longestLabel, font.width(tr(item.name().toLowerCase(Locale.ROOT))));
        }
        sidebarWidth = ScreenSpacing.sidebarWidth(width, longestLabel);
        for (Page item : Page.values()) {
            Component label = tr(item.name().toLowerCase(Locale.ROOT));
            var button = Button.builder(label, b -> switchPage(item))
                    .bounds(2 * PADDING, TOP + PADDING + item.ordinal() * (CONTROL_HEIGHT + CONTROL_GAP), sidebarWidth - 2 * PADDING, CONTROL_HEIGHT).build();
            button.active = page != item;
            addRenderableWidget(button);
        }

        int left = listLeft();
        int contentWidth = panelWidth() - 2 * PADDING;
        switch (page) {
            case SERVERS -> initServers(left, contentWidth);
            case SETTINGS -> initSettings(left, contentWidth);
            case TRIGGERS -> initTriggers(left, contentWidth);
            case TRANSFER -> initTransfer(left, contentWidth);
        }
    }

    private void switchPage(Page next) {
        page = next;
        status = "";
        selected = -1;
        newServer = false;
        rebuildWidgets();
    }

    private List<String> entries() {
        List<String> result = new ArrayList<>(config.servers);
        result.sort(Comparator.comparing(s -> s.substring(0, Math.max(0, s.indexOf('='))).toLowerCase()));
        return result;
    }

    private void initServers(int left, int totalWidth) {
        int listWidth = listWidth();
        int right = editorLeft();
        int fieldWidth = left + totalWidth - right;
        List<String> all = entries();
        for (int i = 0; i < all.size(); i++) {
            final int index = i;
            Button hitbox = Button.builder(Component.empty(), b -> selectServer(index))
                    .bounds(left + CONTROL_GAP, accountCardTop(i), listWidth - 12, accountRowHeight() - ACCOUNT_ROW_GAP).build();
            hitbox.setAlpha(0.0F);
            addRenderableWidget(hitbox);
            serverButtons.add(hitbox);
        }
        if (all.isEmpty()) {
            paragraph(left + PADDING, listTop() + PADDING, listWidth - 2 * PADDING, "empty_servers");
        }

        Component newAccount = tr("new");
        Component addLabel = ScreenSpacing.fitsControl(font, newAccount, listWidth)
                ? newAccount : tr("new_short");
        var add = Button.builder(addLabel, b -> {
            selected = -1;
            newServer = true;
            status = "";
            rebuildWidgets();
            setFocused(address);
        })
                .bounds(left, listBottom() + CONTROL_GAP, listWidth, CONTROL_HEIGHT).build();
        if (addLabel != newAccount) add.setTooltip(Tooltip.create(newAccount));
        addRenderableWidget(add);
        if (!editorVisible()) return;

        int labelOffset = font.lineHeight + LABEL_GAP;
        int rowStep = labelOffset + CONTROL_HEIGHT + CONTROL_GAP;
        int formTop = TOP + PADDING;
        address = field(right, formTop + labelOffset, fieldWidth, tr("address_hint"), 255);
        nickname = field(right, formTop + rowStep + labelOffset, fieldWidth, tr("nickname_hint"), 64);
        password = new PasswordBox(right, formTop + 2 * rowStep + labelOffset, fieldWidth);
        password.setMaxLength(255);
        addRenderableWidget(password);
        int actionsY = formTop + 3 * rowStep;
        int actionLabelWidth = Math.max(font.width(tr("save")), font.width(tr("delete")));
        boolean stacked = (fieldWidth - CONTROL_GAP) / 2 < actionLabelWidth + 2 * PADDING;
        int actionWidth = stacked ? fieldWidth : (fieldWidth - CONTROL_GAP) / 2;
        addRenderableWidget(Button.builder(tr("save"), b -> saveServer())
                .bounds(right, actionsY, actionWidth, CONTROL_HEIGHT).build());
        addRenderableWidget(Button.builder(tr("delete"), b -> deleteServer())
                .bounds(stacked ? right : right + actionWidth + CONTROL_GAP,
                        stacked ? actionsY + CONTROL_HEIGHT + CONTROL_GAP : actionsY,
                        stacked ? fieldWidth : fieldWidth - actionWidth - CONTROL_GAP, CONTROL_HEIGHT).build());
        if (selected >= 0 && selected < all.size()) populateServer(all.get(selected));
        else prefillCurrentAccount();
    }

    private EditBox field(int x, int y, int w, Component hint, int maxLength) {
        EditBox box = new EditBox(font, x, y, w, CONTROL_HEIGHT, hint);
        box.setHint(hint);
        box.setMaxLength(maxLength);
        addRenderableWidget(box);
        return box;
    }

    private final class PasswordBox extends ScreenRenderBridge.PasswordEditBox {
        private PasswordBox(int x, int y, int width) {
            super(font, x, y, width, CONTROL_HEIGHT, tr("password_hint"));
            setHint(tr("password_hint"));
        }

        @Override
        protected void extractMaskedText(GuiGraphicsExtractor gui) {
            gui.fill(getX(), getY(), getX() + getWidth(), getY() + getHeight(), 0xFF777777);
            gui.fill(getX() + 1, getY() + 1, getX() + getWidth() - 1, getY() + getHeight() - 1, 0xFF000000);
            String stars = "*".repeat(getValue().length());
            String visible = font.plainSubstrByWidth(stars, getWidth() - 10);
            gui.text(font, visible.isEmpty() ? tr("password_hint") : Component.literal(visible),
                    getX() + 4, getY() + 6, visible.isEmpty() ? 0x777777 : 0xFFFFFF, false);
        }
    }

    private void selectServer(int index) {
        selected = index;
        newServer = false;
        status = "";
        rebuildWidgets();
    }

    private void populateServer(String entry) {
        int eq = entry.indexOf('=');
        if (eq < 1) return;
        String key = entry.substring(0, eq);
        int pipe = key.indexOf('|');
        setFocused(address);
        address.setValue(pipe < 0 ? key : key.substring(0, pipe));
        nickname.setValue(pipe < 0 ? "" : key.substring(pipe + 1));
        String plain = PasswordCrypto.decode(entry.substring(eq + 1));
        password.setValue(plain == null ? "" : plain);
    }

    private void prefillCurrentAccount() {
        String name = AutoLoginMod.activeAccountName(minecraft);
        nickname.setValue(name == null ? "" : name);
    }

    private void saveServer() {
        String host = address.getValue().trim();
        String nick = nickname.getValue().trim();
        String secret = password.getValue();
        if (host.isEmpty() || host.contains("=") || host.contains("|") || nick.contains("=")
                || nick.contains("|") || secret.isBlank()) {
            status = tr("invalid_server").getString();
            return;
        }
        String key = host + (nick.isEmpty() ? "" : "|" + nick);
        List<String> all = entries();
        String old = selected >= 0 && selected < all.size() ? all.get(selected) : null;
        if (old != null) config.servers.remove(old);
        config.servers.removeIf(entry -> {
            int eq = entry.indexOf('=');
            return eq > 0 && entry.substring(0, eq).equalsIgnoreCase(key);
        });
        config.servers.add(key + "=" + PasswordCrypto.encode(secret));
        save();
        selected = -1;
        newServer = false;
        status = tr("saved").getString();
        rebuildWidgets();
    }

    private void deleteServer() {
        List<String> all = entries();
        if (selected < 0 || selected >= all.size()) return;
        config.servers.remove(all.get(selected));
        save();
        selected = -1;
        newServer = false;
        status = tr("deleted").getString();
        rebuildWidgets();
    }

    private void initSettings(int x, int w) {
        settings = new ClothSettings(config, font, x, TOP + PADDING, w, panelBottom() - PADDING, () -> {
            save();
            status = tr("saved").getString();
        });
        settings.controls().forEach(this::addWidget);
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

    private void initTriggers(int left, int width) {
        var help = paragraph(left, TOP + PADDING, width, "triggers_help");
        int listTop = help.getY() + help.getHeight() + CONTROL_GAP;
        int rowStep = CONTROL_HEIGHT + CONTROL_GAP;
        int lastInputY = panelBottom() - PADDING - CONTROL_HEIGHT - rowStep;
        int visible = Math.max(0, (lastInputY - listTop) / rowStep);
        int rowCount = Math.min(config.triggerWords.size(), visible);
        int inputY = Math.min(lastInputY, listTop + rowCount * rowStep + CONTROL_GAP);
        int actionY = inputY + rowStep;
        triggerOffset = Math.clamp(triggerOffset, 0, Math.max(0, config.triggerWords.size() - visible));
        for (int i = triggerOffset; i < Math.min(triggerOffset + visible, config.triggerWords.size()); i++) {
            final int index = i;
            String word = config.triggerWords.get(i);
            addRenderableWidget(Button.builder(Component.literal(font.plainSubstrByWidth(word, width - 2 * PADDING)),
                    b -> { selectedTrigger = index; trigger.setValue(word); })
                    .bounds(left, listTop + (i - triggerOffset) * rowStep, width, CONTROL_HEIGHT).build());
        }

        int inputWidth = width;
        if (visible < config.triggerWords.size()) {
            inputWidth -= 2 * rowStep;
            var up = Button.builder(Component.literal("▲"), b -> { triggerOffset--; rebuildWidgets(); })
                    .bounds(left + inputWidth + CONTROL_GAP, inputY, CONTROL_HEIGHT, CONTROL_HEIGHT).build();
            up.active = triggerOffset > 0;
            addRenderableWidget(up);
            var down = Button.builder(Component.literal("▼"), b -> { triggerOffset++; rebuildWidgets(); })
                    .bounds(left + inputWidth + rowStep + CONTROL_GAP, inputY, CONTROL_HEIGHT, CONTROL_HEIGHT).build();
            down.active = triggerOffset + visible < config.triggerWords.size();
            addRenderableWidget(down);
        }
        trigger = field(left, inputY, inputWidth, tr("trigger_hint"), 100);
        int half = (width - CONTROL_GAP) / 2;
        var add = action(tr("add_trigger"), tr("save"), left, actionY, half, () -> {
            String value = trigger.getValue().trim();
            if (!value.isEmpty()) {
                if (selectedTrigger >= 0 && selectedTrigger < config.triggerWords.size())
                    config.triggerWords.set(selectedTrigger, value);
                else if (config.triggerWords.stream().noneMatch(s -> s.equalsIgnoreCase(value)))
                    config.triggerWords.add(value);
                selectedTrigger = -1; save(); rebuildWidgets();
            }
        });
        var remove = action(tr("remove_trigger"), tr("delete"), left + half + CONTROL_GAP, actionY, width - half - CONTROL_GAP, () -> {
            if (selectedTrigger >= 0 && selectedTrigger < config.triggerWords.size()) {
                config.triggerWords.remove(selectedTrigger);
                selectedTrigger = -1; save(); rebuildWidgets();
            }
        });
        addRenderableWidget(add);
        addRenderableWidget(remove);
    }

    private Button action(Component title, Component shortTitle, int x, int y, int width, Runnable onPress) {
        boolean fits = ScreenSpacing.fitsControl(font, title, width);
        var button = Button.builder(fits ? title : shortTitle, ignored -> onPress.run())
                .bounds(x, y, width, CONTROL_HEIGHT).build();
        if (!fits) button.setTooltip(Tooltip.create(title));
        return button;
    }

    private MultiLineTextWidget paragraph(int x, int y, int width, String key) {
        var text = new MultiLineTextWidget(tr(key), font).setMaxWidth(width);
        text.setPosition(x, y);
        return addRenderableWidget(text);
    }

    private void initTransfer(int left, int width) {
        int formWidth = Math.min(width, 440);
        var warning = paragraph(left, TOP + PADDING, formWidth, "transfer_warning");
        int copyY = warning.getY() + warning.getHeight() + CONTROL_GAP;
        addRenderableWidget(Button.builder(tr("copy_key"), b -> {
            minecraft.keyboardHandler.setClipboard(PasswordCrypto.generateTransferKey(config.servers));
            status = tr("copied").getString();
        }).bounds(left, copyY, formWidth, CONTROL_HEIGHT).build());
        var instructions = paragraph(left, copyY + CONTROL_HEIGHT + GROUP_GAP, formWidth, "import_help");
        int inputY = instructions.getY() + instructions.getHeight() + LABEL_GAP;
        transfer = field(left, inputY, formWidth, tr("paste_key_hint"), 32767);
        addRenderableWidget(Button.builder(tr("import_key"), b -> {
            List<String> imported = PasswordCrypto.importTransferKey(transfer.getValue().trim());
            if (imported == null) { status = tr("invalid_key").getString(); return; }
            for (String entry : imported) {
                int eq = entry.indexOf('=');
                String key = entry.substring(0, eq);
                config.servers.removeIf(existing -> {
                    int sep = existing.indexOf('=');
                    return sep > 0 && existing.substring(0, sep).equalsIgnoreCase(key);
                });
                config.servers.add(entry);
            }
            save();
            transfer.setValue("");
            status = Component.translatable("autologin.screen.imported", imported.size()).getString();
        }).bounds(left, inputY + CONTROL_HEIGHT + CONTROL_GAP, formWidth, CONTROL_HEIGHT).build());
    }

    private void save() {
        AutoLoginMod.saveConfig();
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontal, double vertical) {
        if (overServerList(mouseX, mouseY)) {
            targetServerScroll = Math.max(0, Math.min(maxServerScroll(),
                    targetServerScroll - vertical * accountRowHeight() * 1.6));
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, horizontal, vertical);
    }

    private void advanceScroll() {
        targetServerScroll = Math.min(targetServerScroll, maxServerScroll());
        serverScroll += (targetServerScroll - serverScroll) * 0.28;
        if (Math.abs(serverScroll - targetServerScroll) < 0.25) serverScroll = targetServerScroll;
    }

    private void positionServerButtons() {
        for (int i = 0; i < serverButtons.size(); i++) {
            int y = accountCardTop(i);
            int visibleTop = Math.max(listTop(), y);
            int visibleBottom = Math.min(listBottom(), y + accountRowHeight() - ACCOUNT_ROW_GAP);
            Button hitbox = serverButtons.get(i);
            boolean visible = visibleBottom > visibleTop;
            setWidgetVisible(hitbox, visible);
            if (visible) {
                hitbox.setY(visibleTop);
                hitbox.setHeight(visibleBottom - visibleTop);
            }
        }
    }

    private void drawServerList(GuiGraphicsExtractor gui, int mouseX, int mouseY) {
        int x = listLeft();
        int top = listTop();
        int bottom = listBottom();
        int w = listWidth();
        List<String> all = entries();
        gui.fill(x, top, x + w, bottom, 0xBB171717);
        gui.enableScissor(x, top, x + w - 5, bottom);
        int cardLeft = x + CONTROL_GAP;
        int cardRight = x + w - 2 * CONTROL_GAP;
        int cardHeight = accountRowHeight() - ACCOUNT_ROW_GAP;
        int textX = cardLeft + ACCOUNT_TEXT_PADDING_X;
        int textWidth = cardRight - cardLeft - 2 * ACCOUNT_TEXT_PADDING_X;
        for (int i = 0; i < all.size(); i++) {
            int y = accountCardTop(i);
            int cardBottom = y + cardHeight;
            if (y >= bottom || cardBottom <= top) continue;
            boolean hovered = mouseX >= cardLeft && mouseX < cardRight
                    && mouseY >= y && mouseY < cardBottom && mouseY >= top && mouseY < bottom;
            int color = i == selected ? 0xCC4A4A4A : hovered ? 0xAA383838 : 0x88303030;
            gui.fill(cardLeft, y, cardRight, cardBottom, color);
            if (i == selected) gui.fill(cardLeft, y, cardLeft + 2, cardBottom, 0xFFEAEAEA);
            String entry = all.get(i);
            int end = entry.indexOf('=');
            String key = end < 0 ? entry : entry.substring(0, end);
            int split = key.indexOf('|');
            String host = split < 0 ? key : key.substring(0, split);
            String nick = split < 0 ? tr("any_nick").getString() : key.substring(split + 1);
            gui.text(font, ScreenSpacing.fitLabel(font, Component.literal(host), textWidth),
                    textX, y + ACCOUNT_TEXT_PADDING_Y, 0xFFF5F5F5);
            gui.text(font, ScreenSpacing.fitLabel(font, Component.literal(nick), textWidth),
                    textX, y + ACCOUNT_TEXT_PADDING_Y + font.lineHeight + LABEL_GAP, 0xFFB8B8B8);
        }
        gui.disableScissor();
        int total = accountCardsHeight(all.size());
        if (total > bottom - top) {
            int thumb = Math.max(15, (bottom - top) * (bottom - top) / total);
            int travel = bottom - top - thumb;
            int thumbY = top + (int) Math.round(travel * serverScroll / maxServerScroll());
            gui.fill(x + w - 3, top, x + w - 1, bottom, 0xFF454545);
            gui.fill(x + w - 3, thumbY, x + w - 1, thumbY + thumb, 0xFFE1E1E1);
        }
    }

    private void drawPanels(GuiGraphicsExtractor gui) {
        drawPanel(gui, PADDING, sidebarWidth);
        if (page == Page.SERVERS && editorVisible()) {
            drawPanel(gui, panelLeft(), listWidth() + 2 * PADDING);
            drawPanel(gui, editorLeft() - PADDING, panelLeft() + panelWidth() - editorLeft() + PADDING);
        } else {
            drawPanel(gui, panelLeft(), panelWidth());
        }
    }

    private void drawPanel(GuiGraphicsExtractor gui, int x, int w) {
        gui.fill(x, TOP, x + w, panelBottom(), 0x50000000);
        gui.fill(x, TOP, x + w, TOP + 1, 0xFF404040);
        gui.fill(x, panelBottom() - 1, x + w, panelBottom(), 0xFF404040);
    }

    private void label(GuiGraphicsExtractor gui, Component text, int x, int y) {
        gui.text(font, text, x, y, 0xFFE0E0E0);
    }

    @Override
    protected void extractContent(GuiGraphicsExtractor gui, int mouseX, int mouseY, Runnable extractWidgets) {
        drawPanels(gui);
        if (page == Page.SERVERS) {
            advanceScroll();
            positionServerButtons();
            drawServerList(gui, mouseX, mouseY);
        }
        extractWidgets.run();
        int left = listLeft();
        if (tabs == null) label(gui, getTitle(), (width - font.width(getTitle())) / 2, 14);
        if (page == Page.SERVERS) {
            Component heading = tr("saved_servers");
            if (font.width(heading) > listWidth()) heading = tr("accounts_short");
            label(gui, ScreenSpacing.fitLabel(font, heading, listWidth()), left, TOP + PADDING);
            if (editorVisible()) {
                int editor = editorLeft();
                int editorWidth = panelLeft() + panelWidth() - PADDING - editor;
                int rowStep = font.lineHeight + LABEL_GAP + CONTROL_HEIGHT + CONTROL_GAP;
                label(gui, tr("address"), editor, TOP + PADDING);
                label(gui, tr(font.width(tr("nickname")) <= editorWidth ? "nickname" : "nickname_short"),
                        editor, TOP + PADDING + rowStep);
                label(gui, tr("password"), editor, TOP + PADDING + 2 * rowStep);
            }
        } else if (page == Page.SETTINGS && settings != null) {
            renderSettings(settings, gui, mouseX, mouseY);
        }
        if (!status.isEmpty()) label(gui, Component.literal(font.plainSubstrByWidth(status, panelWidth() - 2 * PADDING)),
                left, panelBottom() + PADDING);
    }

    @Override
    public void onClose() {
        minecraft.setScreenAndShow(parent);
    }
}
