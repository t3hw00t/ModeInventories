package org.modeinventories;

import java.util.HashMap;
import java.util.Map;

/**
 * The per-player state this plugin keeps, free of any HuskSync type so it can also be stored without HuskSync.
 *
 * <p>Fields are plain Gson-serialised values: {@code active} is the mode key the live inventory belongs to
 * ({@code null} = the player's current mode), {@code inventories} holds every other mode's inventory as Base64 of
 * Paper's item byte serialisation, {@code enderChests} the same for ender chests when they are separated.
 */
public class ModeData {

    public String active;
    public Map<String, String> inventories = new HashMap<>();
    public Map<String, String> enderChests = new HashMap<>();
    /** Experience kept while the player is in the arcade mode: mode key to {@code level:progress}. */
    public Map<String, String> experience = new HashMap<>();

    public ModeData() {
    }

    public ModeData copy() {
        final ModeData copy = new ModeData();
        copy.active = active;
        copy.inventories = new HashMap<>(inventories);
        copy.enderChests = new HashMap<>(enderChests);
        copy.experience = new HashMap<>(experience);
        return copy;
    }
}
