package com.autologin;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/** A focused, in-game editor; old AutoConfig data remains the storage format. */
public final class AutoLoginScreen extends ScreenRenderBridge {
    private enum Page { SERVERS, BEHAVIOR, TRIGGERS, TRANSFER }
    private static final int ROW_HEIGHT = 30;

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
    private final List<Button> styledButtons = new ArrayList<>();
    private EditBox address, nickname, password, delay, trigger, transfer;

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

    private boolean wideLayout() { return width >= 640 && height >= 360; }
    private int shellWidth() { return Math.min(760, width - 24); }
    private int shellLeft() { return (width - shellWidth()) / 2; }
    private int sidebarWidth() { return Math.max(150, Math.min(205, shellWidth() / 4)); }
    private int panelWidth() { return wideLayout() ? shellWidth() - sidebarWidth() - 8 : Math.min(520, width - 24); }
    private int panelLeft() { return wideLayout() ? shellLeft() + sidebarWidth() + 8 : (width - panelWidth()) / 2; }
    private int bodyShift() { return wideLayout() ? 32 : 0; }
    private int listLeft() { return panelLeft() + 12; }
    private int listWidth() { return Math.max(132, (panelWidth() - 38) * 44 / 100); }
    private int listTop() { return 88 + bodyShift(); }
    private int listBottom() { return Math.max(listTop() + 30, height - 64); }
    private double maxServerScroll() {
        return Math.max(0, entries().size() * ROW_HEIGHT - (listBottom() - listTop()));
    }

    private boolean overServerList(double x, double y) {
        return page == Page.SERVERS && x >= listLeft() && x < listLeft() + listWidth()
                && y >= listTop() && y < listBottom();
    }

    @Override
    protected void init() {
        serverButtons.clear();
        styledButtons.clear();
        int left = panelLeft() + 12;
        int contentWidth = panelWidth() - 24;
        int tab = (contentWidth - 12) / 4;
        if (wideLayout()) {
            for (Page item : Page.values()) {
                Button hitbox = Button.builder(Component.empty(), b -> switchPage(item))
                        .bounds(shellLeft() + 12, 108 + item.ordinal() * 32, sidebarWidth() - 24, 28).build();
                hitbox.setAlpha(0.0F);
                addRenderableWidget(hitbox);
            }
        } else {
            addStyledButton(Button.builder(tr("servers"), b -> switchPage(Page.SERVERS))
                    .bounds(left, 40, tab, 20).build());
            addStyledButton(Button.builder(tr("behavior"), b -> switchPage(Page.BEHAVIOR))
                    .bounds(left + tab + 4, 40, tab, 20).build());
            addStyledButton(Button.builder(tr("triggers"), b -> switchPage(Page.TRIGGERS))
                    .bounds(left + (tab + 4) * 2, 40, tab, 20).build());
            addStyledButton(Button.builder(tr("transfer"), b -> switchPage(Page.TRANSFER))
                    .bounds(left + (tab + 4) * 3, 40, contentWidth - (tab + 4) * 3, 20).build());
        }
        addStyledButton(Button.builder(Component.translatable("gui.done"), b -> onClose())
                .bounds(left + contentWidth - 100, height - 25, 100, 20).build());

        switch (page) {
            case SERVERS -> initServers(left, contentWidth);
            case BEHAVIOR -> initBehavior(left, contentWidth);
            case TRIGGERS -> initTriggers(left, contentWidth);
            case TRANSFER -> initTransfer(left, contentWidth);
        }
    }

    private void switchPage(Page next) {
        page = next;
        status = "";
        rebuildWidgets();
    }

    private Button addStyledButton(Button button) {
        button.setAlpha(0.0F);
        styledButtons.add(button);
        return addRenderableWidget(button);
    }

    private Button addInvisibleButton(Button button) {
        button.setAlpha(0.0F);
        return addRenderableWidget(button);
    }

    private List<String> entries() {
        List<String> result = new ArrayList<>(config.servers);
        result.sort(Comparator.comparing(s -> s.substring(0, Math.max(0, s.indexOf('='))).toLowerCase()));
        return result;
    }

    private void initServers(int left, int totalWidth) {
        int listWidth = listWidth();
        int right = left + listWidth + 14;
        int fieldWidth = totalWidth - listWidth - 14;
        List<String> all = entries();
        for (int i = 0; i < all.size(); i++) {
            final int index = i;
            Button hitbox = Button.builder(Component.empty(), b -> selectServer(index))
                    .bounds(left, listTop() + i * ROW_HEIGHT, listWidth - 5, ROW_HEIGHT).build();
            hitbox.setAlpha(0.0F);
            addRenderableWidget(hitbox);
            serverButtons.add(hitbox);
        }
        addStyledButton(Button.builder(tr("new"), b -> { selected = -1; clearServerFields(); status = ""; })
                .bounds(left, height - 58, listWidth, 20).build());

        address = field(right, 85 + bodyShift(), fieldWidth, tr("address_hint"), 255);
        nickname = field(right, 124 + bodyShift(), fieldWidth, tr("nickname_hint"), 64);
        password = new PasswordBox(right, 163 + bodyShift(), fieldWidth);
        password.setMaxLength(255);
        addRenderableWidget(password);
        addStyledButton(Button.builder(tr("save"), b -> saveServer())
                .bounds(right, 190 + bodyShift(), (fieldWidth - 4) / 2, 20).build());
        addStyledButton(Button.builder(tr("delete"), b -> deleteServer())
                .bounds(right + (fieldWidth + 4) / 2, 190 + bodyShift(), (fieldWidth - 4) / 2, 20).build());
        if (selected >= 0 && selected < all.size()) populateServer(all.get(selected));
        else prefillCurrentAccount();
    }

    private EditBox field(int x, int y, int w, Component hint, int maxLength) {
        EditBox box = new EditBox(font, x, y, w, 20, hint);
        box.setHint(hint);
        box.setMaxLength(maxLength);
        addRenderableWidget(box);
        return box;
    }

    private final class PasswordBox extends ScreenRenderBridge.PasswordEditBox {
        private PasswordBox(int x, int y, int width) {
            super(font, x, y, width, 20, tr("password_hint"));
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
        status = "";
        populateServer(entries().get(index));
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

    private void clearServerFields() {
        address.setValue("");
        prefillCurrentAccount();
        password.setValue("");
        setFocused(address);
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
        status = tr("saved").getString();
        rebuildWidgets();
    }

    private void deleteServer() {
        List<String> all = entries();
        if (selected < 0 || selected >= all.size()) return;
        config.servers.remove(all.get(selected));
        save();
        selected = -1;
        status = tr("deleted").getString();
        rebuildWidgets();
    }

    private void initBehavior(int left, int width) {
        if (wideLayout()) {
            addInvisibleButton(Button.builder(Component.empty(), b -> {
                config.autoLoginEnabled = !config.autoLoginEnabled; save(); rebuildWidgets();
            }).bounds(left, 116, width, 28).build());
            addInvisibleButton(Button.builder(Component.empty(), b -> {
                config.autoSavePasswords = !config.autoSavePasswords; save(); rebuildWidgets();
            }).bounds(left, 148, width, 28).build());
            addInvisibleButton(Button.builder(Component.empty(), b -> {
                config.matchSubdomains = !config.matchSubdomains; save(); rebuildWidgets();
            }).bounds(left, 180, width, 28).build());
            delay = field(left + width - 186, 216, 104, tr("delay_hint"), 7);
            delay.setValue(Long.toString(config.loginDelayMs));
            addStyledButton(Button.builder(tr("apply_short"), b -> applyDelay())
                    .bounds(left + width - 78, 216, 78, 20).build());
            return;
        }
        int half = (width - 8) / 2;
        addStyledButton(Button.builder(tr(config.autoLoginEnabled ? "login_on" : "login_off"), b -> {
            config.autoLoginEnabled = !config.autoLoginEnabled; save(); rebuildWidgets();
        }).bounds(left, 86 + bodyShift(), half, 20).build());
        addStyledButton(Button.builder(tr(config.autoSavePasswords ? "capture_on" : "capture_off"), b -> {
            config.autoSavePasswords = !config.autoSavePasswords; save(); rebuildWidgets();
        }).bounds(left, 114 + bodyShift(), half, 20).build());
        addStyledButton(Button.builder(tr(config.matchSubdomains ? "domains_on" : "domains_off"), b -> {
            config.matchSubdomains = !config.matchSubdomains; save(); rebuildWidgets();
        }).bounds(left, 142 + bodyShift(), half, 20).build());
        delay = field(left + half + 8, 97 + bodyShift(), half, tr("delay_hint"), 7);
        delay.setValue(Long.toString(config.loginDelayMs));
        addStyledButton(Button.builder(tr("apply_delay"), b -> applyDelay())
                .bounds(left + half + 8, 124 + bodyShift(), half, 20).build());

    }

    private void applyDelay() {
        try {
            long value = Long.parseLong(delay.getValue());
            if (value < 0 || value > 60000) throw new NumberFormatException();
            config.loginDelayMs = value;
            save(); status = tr("saved").getString();
        } catch (NumberFormatException e) { status = tr("invalid_delay").getString(); }
    }

    private void initTriggers(int left, int width) {
        int visible = Math.max(2, (height - (wideLayout() ? 205 : 190) - bodyShift()) / 22);
        triggerOffset = Math.max(0, Math.min(triggerOffset, Math.max(0, config.triggerWords.size() - visible)));
        for (int i = triggerOffset; i < Math.min(triggerOffset + visible, config.triggerWords.size()); i++) {
            final int index = i;
            String word = config.triggerWords.get(i);
            addStyledButton(Button.builder(Component.literal(font.plainSubstrByWidth(word, width - 12)),
                    b -> { selectedTrigger = index; trigger.setValue(word); })
                    .bounds(left, 88 + bodyShift() + (i - triggerOffset) * 22, width, 20).build());
        }
        int bottomShift = wideLayout() ? 6 : 0;
        addStyledButton(Button.builder(Component.literal("▲"), b -> { triggerOffset = Math.max(0, triggerOffset - 1); rebuildWidgets(); })
                .bounds(left, height - 104 - bottomShift, 32, 20).build());
        addStyledButton(Button.builder(Component.literal("▼"), b -> { triggerOffset++; rebuildWidgets(); })
                .bounds(left + 36, height - 104 - bottomShift, 32, 20).build());
        trigger = field(left, height - 78 - bottomShift, width - 108, tr("trigger_hint"), 100);
        addStyledButton(Button.builder(tr("add_trigger"), b -> {
            String value = trigger.getValue().trim();
            if (!value.isEmpty()) {
                if (selectedTrigger >= 0 && selectedTrigger < config.triggerWords.size())
                    config.triggerWords.set(selectedTrigger, value);
                else if (config.triggerWords.stream().noneMatch(s -> s.equalsIgnoreCase(value)))
                    config.triggerWords.add(value);
                selectedTrigger = -1; save(); rebuildWidgets();
            }
        }).bounds(left + width - 104, height - 78 - bottomShift, 104, 20).build());
        addStyledButton(Button.builder(tr("remove_trigger"), b -> {
            if (selectedTrigger >= 0 && selectedTrigger < config.triggerWords.size()) {
                config.triggerWords.remove(selectedTrigger);
                selectedTrigger = -1; save(); rebuildWidgets();
            }
        }).bounds(left, height - 52 - bottomShift, 104, 20).build());
    }

    private void initTransfer(int left, int width) {
        addStyledButton(Button.builder(tr("copy_key"), b -> {
            minecraft.keyboardHandler.setClipboard(PasswordCrypto.generateTransferKey(config.servers));
            status = tr("copied").getString();
        }).bounds(left, 91 + bodyShift(), width, 20).build());
        transfer = field(left, 151 + bodyShift(), width, tr("paste_key_hint"), 32767);
        addStyledButton(Button.builder(tr("import_key"), b -> {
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
        }).bounds(left, 177 + bodyShift(), width, 20).build());
    }

    private void save() {
        AutoLoginMod.saveConfig();
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontal, double vertical) {
        if (overServerList(mouseX, mouseY)) {
            targetServerScroll = Math.max(0, Math.min(maxServerScroll(),
                    targetServerScroll - vertical * ROW_HEIGHT * 1.6));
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
            int y = listTop() + (int) Math.round(i * ROW_HEIGHT - serverScroll);
            int visibleTop = Math.max(listTop(), y);
            int visibleBottom = Math.min(listBottom(), y + ROW_HEIGHT);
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
        if (all.isEmpty()) {
            gui.text(font, tr("empty_servers"), x + 10, top + 14, 0xFFB0B0B0);
        }
        for (int i = 0; i < all.size(); i++) {
            int y = top + (int) Math.round(i * ROW_HEIGHT - serverScroll);
            if (y >= bottom || y + ROW_HEIGHT <= top) continue;
            boolean hovered = mouseX >= x && mouseX < x + w - 5
                    && mouseY >= y && mouseY < y + ROW_HEIGHT && mouseY >= top && mouseY < bottom;
            int color = i == selected ? 0xCC4A4A4A : hovered ? 0xAA383838 : 0x88303030;
            gui.fill(x + 2, y + 1, x + w - 7, y + ROW_HEIGHT - 2, color);
            if (i == selected) gui.fill(x + 2, y + 1, x + 4, y + ROW_HEIGHT - 2, 0xFFEAEAEA);
            String entry = all.get(i);
            int end = entry.indexOf('=');
            String key = end < 0 ? entry : entry.substring(0, end);
            int split = key.indexOf('|');
            String host = split < 0 ? key : key.substring(0, split);
            String nick = split < 0 ? tr("any_nick").getString() : key.substring(split + 1);
            gui.text(font, Component.literal(font.plainSubstrByWidth(host, w - 26)),
                    x + 10, y + 4, 0xFFF5F5F5);
            gui.text(font, Component.literal(font.plainSubstrByWidth(nick, w - 26)),
                    x + 10, y + 17, 0xFFB8B8B8);
        }
        gui.disableScissor();
        int total = all.size() * ROW_HEIGHT;
        if (total > bottom - top) {
            int thumb = Math.max(15, (bottom - top) * (bottom - top) / total);
            int travel = bottom - top - thumb;
            int thumbY = top + (int) Math.round(travel * serverScroll / maxServerScroll());
            gui.fill(x + w - 3, top, x + w - 1, bottom, 0xFF454545);
            gui.fill(x + w - 3, thumbY, x + w - 1, thumbY + thumb, 0xFFE1E1E1);
        }
    }

    private void drawWideChrome(GuiGraphicsExtractor gui, int mouseX, int mouseY) {
        int shell = shellLeft();
        int side = sidebarWidth();
        gui.fill(shell, 12, shell + shellWidth(), 42, 0xCB111111);
        gui.fill(shell, 50, shell + side, height - 35, 0xB91B1B1B);
        gui.fill(shell, height - 33, shell + shellWidth(), height - 1, 0xC8181818);
        gui.fill(panelLeft(), 50, panelLeft() + panelWidth(), 98, 0xCB151515);
        gui.fill(panelLeft() + 12, 96, panelLeft() + panelWidth() - 12, 97, 0xFF575757);
        gui.text(font, Component.literal("AutoLogin"), shell + 12, 22, 0xFFF7F7F7);
        gui.text(font, tr("subtitle"), shell + 99, 22, 0xFFB8B8B8);
        gui.fill(shell + 12, 65, shell + 15, 91, 0xFFEAEAEA);
        gui.text(font, Component.literal("AutoLogin"), shell + 23, 66, 0xFFF7F7F7);
        gui.text(font, Component.literal("1.3.0"), shell + 23, 81, 0xFFB0B0B0);
        for (Page item : Page.values()) {
            int y = 108 + item.ordinal() * 32;
            boolean hovered = mouseX >= shell + 12 && mouseX < shell + side - 12
                    && mouseY >= y && mouseY < y + 28;
            gui.fill(shell + 10, y, shell + side - 8, y + 28,
                    item == page ? 0xBB444444 : hovered ? 0x88424242 : 0x00000000);
            if (item == page) gui.fill(shell + side - 11, y, shell + side - 8, y + 28, 0xFFF0F0F0);
            gui.text(font, tr(item.name().toLowerCase(Locale.ROOT)),
                    shell + 20, y + 9, item == page ? 0xFFFFFFFF : 0xFFE0E0E0);
        }
        gui.text(font, tr("sidebar_hint"), shell + 18, height - 54, 0xFFAAAAAA);
        gui.text(font, tr(page.name().toLowerCase(Locale.ROOT)),
                panelLeft() + 14, 68, 0xFFFFFFFF);
        if (page == Page.SERVERS) {
            String name = AutoLoginMod.activeAccountName(minecraft);
            if (name != null) {
                Component account = Component.translatable("autologin.screen.active_account", name);
                gui.text(font, account, panelLeft() + panelWidth() - 14 - font.width(account), 68, 0xFFD0D0D0);
            }
        }
    }

    private void drawStyledButtons(GuiGraphicsExtractor gui, int mouseX, int mouseY) {
        for (Button button : styledButtons) {
            if (!isWidgetVisible(button)) continue;
            int x = button.getX();
            int y = button.getY();
            int w = button.getWidth();
            int h = button.getHeight();
            boolean hovered = button.isFocused() || (mouseX >= x && mouseX < x + w && mouseY >= y && mouseY < y + h);
            gui.fill(x, y, x + w, y + h, hovered ? 0xD03A3A3A : 0xB8101010);
            if (hovered) gui.fill(x, y + h - 1, x + w, y + h, 0xFFE0E0E0);
            int textWidth = w - (!wideLayout() && y == 40 ? 4 : 12);
            String label = font.plainSubstrByWidth(button.getMessage().getString(), textWidth);
            gui.centeredText(font, Component.literal(label), x + w / 2, y + (h - font.lineHeight) / 2, 0xFFF5F5F5);
        }
    }

    private void drawWideBehavior(GuiGraphicsExtractor gui, int mouseX, int mouseY) {
        int x = panelLeft() + 12;
        int w = panelWidth() - 24;
        drawBehaviorRow(gui, mouseX, mouseY, x, w, 116, tr("auto_login"),
                tr(config.autoLoginEnabled ? "enabled" : "disabled"), config.autoLoginEnabled);
        drawBehaviorRow(gui, mouseX, mouseY, x, w, 148, tr("remember_passwords"),
                tr(config.autoSavePasswords ? "enabled" : "disabled"), config.autoSavePasswords);
        drawBehaviorRow(gui, mouseX, mouseY, x, w, 180, tr("share_subdomains"),
                tr(config.matchSubdomains ? "enabled" : "disabled"), config.matchSubdomains);
        gui.fill(x, 212, x + w - 190, 242, 0x88202020);
        gui.text(font, tr("delay_short"), x + 10, 222, 0xFFF1F1F1);
    }

    private void drawBehaviorRow(GuiGraphicsExtractor gui, int mouseX, int mouseY, int x, int w, int y,
                                 Component label, Component value, boolean active) {
        boolean hovered = mouseX >= x && mouseX < x + w && mouseY >= y && mouseY < y + 28;
        gui.fill(x, y, x + w, y + 28, hovered ? 0xAA424242 : 0x88202020);
        if (active) gui.fill(x, y, x + 2, y + 28, 0xFFEAEAEA);
        gui.text(font, label, x + 10, y + 9, 0xFFF1F1F1);
        gui.text(font, value, x + w - 10 - font.width(value), y + 9,
                active ? 0xFFFFFFFF : 0xFFD0D0D0);
    }

    @Override
    protected void extractContent(GuiGraphicsExtractor gui, int mouseX, int mouseY, Runnable extractWidgets) {
        int left = panelLeft();
        int total = panelWidth();
        if (wideLayout()) {
            gui.fill(left, 50, left + total, height - 35, 0xA9151515);
            gui.fill(left + 9, 100, left + total - 9, height - 39, 0x442D2D2D);
        } else {
            gui.fill(left, 8, left + total, height - 29, 0xD8181818);
            gui.fill(left, 8, left + total, 9, 0xFF555555);
            gui.fill(left, 8, left + 3, 34, 0xFFE8E8E8);
            gui.fill(left + 11, 66, left + total - 11, 67, 0xFF555555);
            gui.fill(left + 11, 70, left + total - 11, height - 37, 0x55303030);
            gui.fill(left, height - 27, left + total, height - 3, 0xC8181818);
        }
        if (page == Page.SERVERS) {
            advanceScroll();
            positionServerButtons();
        }
        extractWidgets.run();
        if (wideLayout()) drawWideChrome(gui, mouseX, mouseY);
        else {
            gui.text(font, Component.literal("AutoLogin"), left + 13, 17, 0xFFF7F7F7);
            gui.text(font, tr("subtitle"), left + 93, 17, 0xFFB8B8B8);
            int tabW = (total - 36) / 4;
            gui.fill(left + 12 + page.ordinal() * (tabW + 4), 62,
                    left + 12 + page.ordinal() * (tabW + 4) + tabW, 64, 0xFFE8E8E8);
        }
        drawStyledButtons(gui, mouseX, mouseY);
        if (page == Page.SERVERS) {
            gui.text(font, tr("saved_servers"), listLeft(), 73 + bodyShift(), 0xFFE2E2E2);
            String count = Integer.toString(entries().size());
            gui.text(font, Component.literal(count),
                    listLeft() + listWidth() - 12 - font.width(count), 73 + bodyShift(), 0xFFC8C8C8);
            drawServerList(gui, mouseX, mouseY);
            int right = listLeft() + listWidth() + 14;
            gui.text(font, tr("address"), right, 72 + bodyShift(), 0xFFE2E2E2);
            gui.text(font, tr("nickname"), right, 111 + bodyShift(), 0xFFE2E2E2);
            gui.text(font, tr("password"), right, 150 + bodyShift(), 0xFFE2E2E2);
        } else if (page == Page.BEHAVIOR) {
            if (wideLayout()) drawWideBehavior(gui, mouseX, mouseY);
            else {
                gui.text(font, tr("delay"), left + 12 + (total - 32) / 2 + 8, 84, 0xFFE2E2E2);
            }
        } else if (page == Page.TRIGGERS) {
            gui.text(font, tr("triggers_help"), left + 12, 73 + bodyShift(), 0xFFE2E2E2);
        } else {
            gui.centeredText(font, tr("transfer_warning"), panelLeft() + panelWidth() / 2, 73 + bodyShift(), 0xFFF1F1F1);
            gui.text(font, tr("import_help"), left + 12, 131 + bodyShift(), 0xFFE2E2E2);
        }
        if (!status.isEmpty()) gui.text(font, font.plainSubstrByWidth(status, total - 138),
                left + 12, height - 18, 0xFFE2E2E2);
    }

    @Override
    public void onClose() {
        minecraft.setScreenAndShow(parent);
    }
}
