package org.modeinventories;

import org.jetbrains.annotations.Nullable;

import java.util.Base64;

/** Pure decision logic, kept free of Bukkit/HuskSync types so it can be self-checked without a server. */
public final class ModeLogic {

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

    public static String encode(byte[] bytes) {
        return Base64.getEncoder().encodeToString(bytes);
    }

    public static byte[] decode(String text) {
        return Base64.getDecoder().decode(text);
    }
}
