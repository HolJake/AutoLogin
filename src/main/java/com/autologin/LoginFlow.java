package com.autologin;

import java.util.concurrent.TimeUnit;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.fabricmc.fabric.api.client.message.v1.ClientSendMessageEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.Connection;
import net.minecraft.network.chat.Component;

final class LoginFlow {
    private final AutoLoginConfig config;
    private Session session;

    private LoginFlow(AutoLoginConfig config) {
        this.config = config;
    }

    static void register(AutoLoginConfig config) {
        var flow = new LoginFlow(config);
        ClientPlayConnectionEvents.JOIN.register((listener, sender, client) -> {
            Connection transport = listener.getConnection();
            // A new play listener can be installed without disconnecting from the server.
            if (flow.session != null && flow.session.transport == transport) return;
            var server = client.getCurrentServer();
            String account = AutoLoginMod.connectedAccountName(client);
            flow.session = server == null || account == null ? null : new Session(transport, server.ip, account);
        });
        ClientPlayConnectionEvents.DISCONNECT.register((listener, client) -> {
            Connection transport = listener.getConnection();
            if (flow.session != null && flow.session.transport == transport && !transport.isConnected()) flow.session = null;
        });
        ClientSendMessageEvents.COMMAND.register(flow::onCommand);
        ClientReceiveMessageEvents.GAME.register((message, overlay) -> {
            if (!overlay) flow.onServerMessage(AuthCommand.plainText(message.getString()));
        });
        ClientTickEvents.END_CLIENT_TICK.register(flow::tick);
    }

    static boolean dialogOpen(Minecraft client) {
        return AuthPresentation.isOpen(client);
    }

    private void onServerMessage(String plainText) {
        Session current = currentSession(Minecraft.getInstance());
        if (current == null || current.authSubmitted) return;

        AuthCommand.Registration registration = AuthCommand.registrationPrompt(plainText);
        if (registration != null) {
            if (current.instructions == null || registration.moreSpecificThan(current.instructions)) {
                current.instructions = registration;
            }
            if (config.canOfferPasswordSaving(current.server) && !current.registrationDeclined
                    && current.dialog == null) {
                current.registration = current.instructions;
            }
            current.login = null;
            return;
        }

        if (current.registration != null || current.login != null || !config.autoLoginEnabled) return;
        String alias = config.loginAlias(plainText);
        if (alias == null || config.getPassword(current.server, current.account) == null) return;
        long delay = Math.clamp(config.loginDelayMs, 0, 60_000);
        current.login = new PendingLogin(alias, System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(delay));
    }

    private void onCommand(String command) {
        Session current = currentSession(Minecraft.getInstance());
        if (current == null || !AuthCommand.isAuthCommand(command)) return;

        current.authSubmitted = true;
        current.login = null;
        if (current.internalSend != null && current.internalSend.command.equals(command)) {
            current.internalSend.observed = true;
            return;
        }

        current.registration = null;
        current.typedPassword = null;
        if (config.canOfferPasswordSaving(current.server) && !config.hasPasswordForServer(current.server, current.account)) {
            current.typedPassword = AuthCommand.typedPassword(command, current.instructions);
        }
    }

    private void tick(Minecraft client) {
        if (session != null && !session.transport.isConnected()) session = null;
        Session current = currentSession(client);
        if (current == null) return;
        if (current.dialog != null) {
            if (AuthPresentation.currentScreen(client) == current.dialog) return;
            current.dialog = null;
        }

        if (current.typedPassword != null) {
            String password = current.typedPassword;
            current.typedPassword = null;
            if (config.canOfferPasswordSaving(current.server) && !config.hasPasswordForServer(current.server, current.account)) {
                openConsent(client, current, "save", () -> savePassword(current, password), () -> {
                    config.declinePasswordSaving(current.server);
                    AutoLoginMod.saveConfig();
                });
            }
            return;
        }

        if (current.registration != null) {
            AuthCommand.Registration registration = current.registration;
            current.registration = null;
            if (current.authSubmitted || !config.canOfferPasswordSaving(current.server)) return;
            current.registrationDeclined = true;
            if (registration.supported()) {
                openConsent(client, current, "register", () -> registerAccount(current, registration), () -> {});
            } else {
                openManualRegistrationNotice(client, current);
            }
            return;
        }

        PendingLogin login = current.login;
        if (login != null && System.nanoTime() - login.deadline >= 0) {
            current.login = null;
            if (!config.autoLoginEnabled || current.authSubmitted) return;
            String password = config.getPassword(current.server, current.account);
            if (password != null) send(current, login.alias + " " + password);
        }
    }

    private void openConsent(Minecraft client, Session current, String message, Runnable accept, Runnable refuse) {
        current.dialog = AuthPresentation.create(client, title(), Component.translatable("autologin.dialog." + message),
                () -> {
                    if (currentSession(client) == current && config.canOfferPasswordSaving(current.server)) accept.run();
                }, () -> {
                    if (currentSession(client) == current) refuse.run();
                });
        AuthPresentation.show(client, current.dialog);
    }

    private void openManualRegistrationNotice(Minecraft client, Session current) {
        current.dialog = AuthPresentation.create(client, title(), Component.translatable("autologin.dialog.manual_register"),
                () -> {}, null);
        AuthPresentation.show(client, current.dialog);
    }

    private void registerAccount(Session current, AuthCommand.Registration registration) {
        if (current.authSubmitted) return;
        String password = AuthCommand.generatePassword();
        if (send(current, registration.command(password))) savePassword(current, password);
    }

    private boolean send(Session current, String command) {
        Minecraft client = Minecraft.getInstance();
        if (current.authSubmitted || currentSession(client) != current) return false;
        var send = new InternalSend(command);
        current.internalSend = send;
        current.authSubmitted = true;
        try {
            client.getConnection().sendCommand(command);
            return send.observed;
        } finally {
            current.internalSend = null;
        }
    }

    private void savePassword(Session current, String password) {
        String key = current.server + "|" + current.account;
        config.servers.removeIf(entry -> {
            int separator = entry.indexOf('=');
            return separator > 0 && entry.substring(0, separator).trim().equalsIgnoreCase(key);
        });
        config.servers.add(key + "=" + PasswordCrypto.encode(password));
        AutoLoginMod.saveConfig();
    }

    private Session currentSession(Minecraft client) {
        Session current = session;
        var listener = client.getConnection();
        if (current == null || client.player == null || listener == null || current.transport != listener.getConnection()
                || !current.transport.isConnected()) return null;
        return current.account.equals(AutoLoginMod.connectedAccountName(client)) ? current : null;
    }

    private static Component title() {
        return Component.translatable("autologin.dialog.title");
    }

    private static final class Session {
        final Connection transport;
        final String server;
        final String account;
        boolean authSubmitted;
        boolean registrationDeclined;
        PendingLogin login;
        AuthCommand.Registration instructions;
        AuthCommand.Registration registration;
        String typedPassword;
        InternalSend internalSend;
        Screen dialog;

        Session(Connection transport, String server, String account) {
            this.transport = transport;
            this.server = server;
            this.account = account;
        }
    }

    private record PendingLogin(String alias, long deadline) {}

    private static final class InternalSend {
        final String command;
        boolean observed;

        InternalSend(String command) {
            this.command = command;
        }
    }
}
