package com.autologin;

import com.mojang.authlib.GameProfile;
import me.shedaniel.autoconfig.AutoConfig;
import me.shedaniel.autoconfig.serializer.GsonConfigSerializer;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.multiplayer.JoinMultiplayerScreen;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.User;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.chat.Component;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.lang.reflect.Method;
import java.util.List;

public class AutoLoginMod implements ClientModInitializer {

    public static final String MOD_ID = "autologin";
    public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);
    private static final Method PROFILE_NAME_METHOD = findProfileNameMethod();

    private static AutoLoginConfig config;


    @Override
    public void onInitializeClient() {
        AutoConfig.register(AutoLoginConfig.class, GsonConfigSerializer::new);
        config = AutoConfig.getConfigHolder(AutoLoginConfig.class).getConfig();
        if (config.migrateDefaultTriggers()) saveConfig();
        ScreenEvents.AFTER_INIT.register((client, screen, width, height) -> {
            if (screen instanceof JoinMultiplayerScreen && !(screen instanceof TabbedMultiplayerScreen)) {
                int buttonWidth = Math.min(160, Math.max(20,
                        (width - client.font.width(screen.getTitle())) / 2 - 16));
                ScreenButtons.add(screen, Button.builder(
                        Component.translatable("autologin.multiplayer.password_manager"),
                        button -> AutoLoginScreen.open(client))
                        .bounds(width - buttonWidth - 8, 8, buttonWidth, 20).build());
            }
        });
        KeyMapping openMenu = MenuKeyBinding.register();
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            while (openMenu.consumeClick() && !AutoLoginScreen.isOpen(client) && !LoginFlow.dialogOpen(client)) {
                AutoLoginScreen.open(client);
            }
        });

        importPendingTransferKey();
        migratePlaintextPasswords();
        LOGGER.info("[AutoLogin] Mod initialized. {} server(s) configured.", config.servers.size());

        LoginFlow.register(config);
    }

    public static AutoLoginConfig getConfig() {
        return config;
    }

    /** The profile captured for this connection remains stable if another mod changes the menu session. */
    static String connectedAccountName(Minecraft client) {
        ClientPacketListener connection = client.getConnection();
        if (connection != null) {
            String name = profileName(connection.getLocalGameProfile());
            if (name != null) return name;
        }
        return client.player == null ? null : profileName(client.player.getGameProfile());
    }

    static String activeAccountName(Minecraft client) {
        String connected = connectedAccountName(client);
        if (connected != null) return connected;
        User user = client.getUser();
        return user == null || user.getName().isBlank() ? null : user.getName();
    }

    private static String profileName(GameProfile profile) {
        if (profile == null || PROFILE_NAME_METHOD == null) return null;
        try {
            Object value = PROFILE_NAME_METHOD.invoke(profile);
            return value instanceof String name && !name.isBlank() ? name : null;
        } catch (ReflectiveOperationException e) {
            return null;
        }
    }

    private static Method findProfileNameMethod() {
        for (String name : List.of("name", "getName")) {
            try {
                return GameProfile.class.getMethod(name);
            } catch (NoSuchMethodException ignored) {
                // Authlib changed GameProfile from a class to a record.
            }
        }
        LOGGER.warn("[AutoLogin] Unable to read the connected account name from GameProfile.");
        return null;
    }

    public static void saveConfig() {
        config.transferExportKey = PasswordCrypto.generateTransferKey(config.servers);
        AutoConfig.getConfigHolder(AutoLoginConfig.class).save();
    }

    private static void importPendingTransferKey() {
        if (config.transferImportKey == null || config.transferImportKey.isBlank()) return;
        List<String> imported = PasswordCrypto.importTransferKey(config.transferImportKey.trim());
        if (imported != null) {
            for (String entry : imported) {
                int separator = entry.indexOf('=');
                if (separator <= 0) continue;
                String key = entry.substring(0, separator).trim();
                config.servers.removeIf(existing -> {
                    int equals = existing.indexOf('=');
                    return equals > 0 && existing.substring(0, equals).trim().equalsIgnoreCase(key);
                });
                config.servers.add(entry);
            }
            LOGGER.info("[AutoLogin] Imported pending transfer key from an older configuration.");
        } else {
            LOGGER.warn("[AutoLogin] Ignored invalid pending transfer key.");
        }
        config.transferImportKey = "";
        saveConfig();
    }

    private static void migratePlaintextPasswords() {
        boolean changed = false;
        for (int i = 0; i < config.servers.size(); i++) {
            String entry = config.servers.get(i);
            int sep = entry.indexOf('=');
            if (sep <= 0) continue;
            String value = entry.substring(sep + 1);
            if (!PasswordCrypto.isEncoded(value)) {
                config.servers.set(i, entry.substring(0, sep + 1) + PasswordCrypto.encode(value));
                changed = true;
            }
        }
        if (changed) {
            saveConfig();
            LOGGER.info("[AutoLogin] Migrated plaintext passwords to encoded format.");
        }
    }
}
