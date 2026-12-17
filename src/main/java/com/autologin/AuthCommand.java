package com.autologin;

import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

final class AuthCommand {
    private static final Pattern LEGACY_FORMATTING = Pattern.compile("(?i)§[0-9a-fk-orx]");
    private static final Pattern REGISTER = Pattern.compile("(?iu)(?<![\\p{L}\\p{N}_:/])/(register|reg)(?![\\p{L}\\p{N}_-])");
    private static final Pattern FIELD = Pattern.compile("\\s+(?:<([^<>]+)>|\\[([^\\[\\]]+)\\]|\\{([^{}]+)}|([\\p{L}\\p{N}_-]+))");
    private static final Pattern SECRET_FIELD = Pattern.compile(
            "(?iu)(?:(?:your|confirm|repeat|retype|повторите|повтор|подтверждение|ваш)?)"
                    + "(?:password|pass|pwd|пароль|пароля)(?:[12]|again|confirm|confirmation|repeat)?");
    private static final Pattern CONFIRM_FIELD = Pattern.compile("(?iu)(?:confirm|confirmation|repeat|again|повтор|повторите)");
    private static final SecureRandom RANDOM = new SecureRandom();
    private static final String[] GROUPS = {"abcdefghijklmnopqrstuvwxyz", "ABCDEFGHIJKLMNOPQRSTUVWXYZ", "0123456789", "!@#$%&*+-_"};
    private static final String PASSWORD_CHARS = String.join("", GROUPS);
    private static final List<Slot> DEFAULT_SLOTS = List.of(Slot.PASSWORD, Slot.REPEAT);

    private AuthCommand() {}

    static String plainText(String message) {
        // Some servers include legacy codes in the chat text itself, including a bare §x.
        return LEGACY_FORMATTING.matcher(message).replaceAll("");
    }

    static Registration registrationPrompt(String message) {
        Matcher command = REGISTER.matcher(message);
        Registration best = null;
        while (command.find()) {
            String alias = command.group(1).toLowerCase(Locale.ROOT);
            int end = message.indexOf('\n', command.end());
            String arguments = message.substring(command.end(), end < 0 ? message.length() : end);
            Registration candidate = registrationArguments(alias, arguments);
            if (candidate.supported() && candidate.advertised) return candidate;
            if (best == null || candidate.moreSpecificThan(best)) best = candidate;
        }
        return best;
    }

    private static Registration registrationArguments(String alias, String arguments) {
        String tail = arguments.stripLeading();
        if (tail.isEmpty() || ".,!?:;|)»\"'".indexOf(tail.charAt(0)) >= 0) {
            return new Registration(alias, DEFAULT_SLOTS, false);
        }

        List<Slot> slots = new ArrayList<>();
        Matcher field = FIELD.matcher(arguments);
        while (field.lookingAt()) {
            String name = "";
            for (int group = 1; group <= field.groupCount(); group++) {
                if (field.group(group) != null) name = field.group(group);
            }
            String normalized = name.replaceAll("[\\s_-]", "").toLowerCase(Locale.ROOT);
            boolean hasPassword = slots.contains(Slot.PASSWORD);
            if (hasPassword && field.group(4) != null && List.of("to", "for", "чтобы", "для").contains(normalized)) break;
            if (SECRET_FIELD.matcher(normalized).matches()) {
                slots.add(hasPassword ? Slot.REPEAT : Slot.PASSWORD);
            } else if (hasPassword && CONFIRM_FIELD.matcher(normalized).matches()) {
                slots.add(Slot.REPEAT);
            } else {
                slots.add(Slot.OTHER);
            }
            field.region(field.end(), arguments.length());
        }
        String remaining = arguments.substring(field.regionStart()).stripLeading();
        if (!remaining.isEmpty() && "<[{/".indexOf(remaining.charAt(0)) >= 0) {
            return new Registration(alias, List.of(), true);
        }
        return new Registration(alias, List.copyOf(slots), true);
    }

    static String typedPassword(String command, Registration instructions) {
        String[] parts = command.strip().split("\\s+");
        if (parts.length < 2) return null;
        return switch (parts[0].toLowerCase(Locale.ROOT)) {
            case "login", "l" -> parts.length == 2 ? parts[1] : null;
            case "register", "reg" -> registrationPassword(parts, instructions);
            default -> null;
        };
    }

    private static String registrationPassword(String[] parts, Registration instructions) {
        if (instructions != null && instructions.advertised && instructions.alias.equalsIgnoreCase(parts[0])
                && parts.length == instructions.slots.size() + 1 && instructions.slots.contains(Slot.PASSWORD)) {
            String value = parts[instructions.slots.indexOf(Slot.PASSWORD) + 1];
            for (int i = 0; i < instructions.slots.size(); i++) {
                if (instructions.slots.get(i) == Slot.REPEAT && !parts[i + 1].equals(value)) return null;
            }
            return value;
        }
        return parts.length == 2 || parts.length == 3 && parts[1].equals(parts[2]) ? parts[1] : null;
    }

    static boolean isAuthCommand(String command) {
        String[] parts = command.strip().split("\\s+", 2);
        if (parts.length < 2) return false;
        return switch (parts[0].toLowerCase(Locale.ROOT)) {
            case "login", "l", "register", "reg" -> true;
            default -> false;
        };
    }

    static String generatePassword() {
        char[] result = new char[10];
        for (int i = 0; i < result.length; i++) {
            String pool = i < GROUPS.length ? GROUPS[i] : PASSWORD_CHARS;
            result[i] = pool.charAt(RANDOM.nextInt(pool.length()));
        }
        for (int i = result.length - 1; i > 0; i--) {
            int j = RANDOM.nextInt(i + 1);
            char character = result[i];
            result[i] = result[j];
            result[j] = character;
        }
        return new String(result);
    }

    private enum Slot { PASSWORD, REPEAT, OTHER }

    record Registration(String alias, List<Slot> slots, boolean advertised) {
        boolean supported() {
            return slots.equals(List.of(Slot.PASSWORD)) || slots.equals(DEFAULT_SLOTS);
        }

        int passwordCount() {
            return supported() ? slots.size() : 0;
        }

        boolean moreSpecificThan(Registration other) {
            boolean explicit = advertised && slots.contains(Slot.PASSWORD);
            boolean otherExplicit = other.advertised && other.slots.contains(Slot.PASSWORD);
            if (explicit != otherExplicit) return explicit;
            if (supported() != other.supported()) return supported();
            return slots.contains(Slot.PASSWORD) && !other.slots.contains(Slot.PASSWORD);
        }

        String command(String password) {
            return alias + " " + password + (passwordCount() == 2 ? " " + password : "");
        }
    }
}
