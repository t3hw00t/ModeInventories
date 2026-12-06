package org.modeinventories;

import org.jetbrains.annotations.Nullable;

import java.util.Base64;
import java.util.List;
import java.util.Locale;

/** Pure decision logic, kept free of Bukkit/HuskSync types so it can be self-checked without a server. */
public final class ModeLogic {

    /** Mode key of the arcade inventory: the player is in (or entering) a minigame match. */
    public static final String ARCADE = "ARCADE";
    /** Mode key used for every non-arcade state when inventories are not separated by game mode. */
    public static final String DEFAULT = "DEFAULT";

    public enum Action {
        /** Stored tag already matches the actual mode. */
        NONE,
        /** No tag yet: adopt the actual mode without moving items. */
        ADOPT,
        /** Tag differs from the actual mode: move items from the tagged mode to the actual mode. */
        SWAP
    }

    private ModeLogic() {
    }

    public static Action decide(@Nullable String active, String actual) {
        if (active == null) {
            return Action.ADOPT;
        }
        return active.equals(actual) ? Action.NONE : Action.SWAP;
    }

    /** The mode key a player's live inventory must belong to right now. */
    public static String resolve(boolean separateByGameMode, boolean inArcade, String gameMode) {
        if (inArcade) {
            return ARCADE;
        }
        return separateByGameMode ? gameMode : DEFAULT;
    }

    /** Case-insensitive match where {@code *} stands for any run of characters. */
    public static boolean globMatches(String glob, String text) {
        final String[] parts = glob.toLowerCase(Locale.ROOT).split("\\*", -1);
        final String value = text.toLowerCase(Locale.ROOT);
        if (parts.length == 1) {
            return value.equals(parts[0]);
        }
        if (!value.startsWith(parts[0])) {
            return false;
        }
        int at = parts[0].length();
        for (int i = 1; i < parts.length - 1; i++) {
            final int found = value.indexOf(parts[i], at);
            if (found < 0) {
                return false;
            }
            at = found + parts[i].length();
        }
        final String last = parts[parts.length - 1];
        return value.length() - at >= last.length() && value.endsWith(last);
    }

    public static boolean anyGlobMatches(List<String> globs, String text) {
        for (String glob : globs) {
            if (globMatches(glob, text)) {
                return true;
            }
        }
        return false;
    }

    /**
     * Whether a typed command line starts one of the configured commands. A leading slash, case and a
     * {@code plugin:} prefix on the command label are ignored, so {@code /skywarsplus:swp JOIN x} still matches
     * {@code swp join}.
     */
    public static boolean commandMatches(List<String> commands, String line) {
        String normalized = line.trim().toLowerCase(Locale.ROOT);
        if (normalized.startsWith("/")) {
            normalized = normalized.substring(1);
        }
        final int space = normalized.indexOf(' ');
        final String label = space < 0 ? normalized : normalized.substring(0, space);
        final String rest = space < 0 ? "" : normalized.substring(space);
        final int colon = label.indexOf(':');
        normalized = (colon >= 0 ? label.substring(colon + 1) : label) + rest;
        for (String command : commands) {
            final String wanted = command.trim().toLowerCase(Locale.ROOT);
            if (normalized.equals(wanted) || normalized.startsWith(wanted + " ")) {
                return true;
            }
        }
        return false;
    }

    public static String encodeExperience(int level, float progress) {
        return level + ":" + progress;
    }

    /** Parses {@link #encodeExperience}; returns {@code {level, progress}} or {@code null} when absent or malformed. */
    public static float[] decodeExperience(@Nullable String text) {
        if (text == null) {
            return null;
        }
        final int split = text.indexOf(':');
        if (split < 0) {
            return null;
        }
        try {
            return new float[]{Integer.parseInt(text.substring(0, split)), Float.parseFloat(text.substring(split + 1))};
        } catch (NumberFormatException ex) {
            return null;
        }
    }

    public static String encode(byte[] bytes) {
        return Base64.getEncoder().encodeToString(bytes);
    }

    public static byte[] decode(String text) {
        return Base64.getDecoder().decode(text);
    }
}
