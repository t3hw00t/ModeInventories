package org.modeinventories;

import net.william278.husksync.HuskSync;
import net.william278.husksync.adapter.Adaptable;
import net.william278.husksync.data.Data;
import net.william278.husksync.data.UserDataHolder;
import org.jetbrains.annotations.NotNull;

import java.util.HashMap;
import java.util.Map;

/**
 * Custom HuskSync data carried inside every snapshot: the inventories of every game mode except the one the
 * player is currently in (HuskSync's own inventory slot always holds the active mode's inventory).
 *
 * <p>Fields are plain Gson-serialised values. {@link #apply} is a no-op: this data is never "applied" to the
 * player, it is only kept in HuskSync's per-player data store so it travels with each snapshot.
 */
public class ModeInventories implements Data, Adaptable {

    /** Game mode name the live inventory belongs to; {@code null} = the player's current game mode. */
    public String active;
    /** Inactive-mode inventories: game mode name to Base64 of Paper's item byte serialisation. */
    public Map<String, String> inventories = new HashMap<>();
    /** Inactive-mode ender chests; only used when ender chests are separated per mode. */
    public Map<String, String> enderChests = new HashMap<>();

    public ModeInventories() {
    }

    public ModeInventories copy() {
        final ModeInventories copy = new ModeInventories();
        copy.active = active;
        copy.inventories = new HashMap<>(inventories);
        copy.enderChests = new HashMap<>(enderChests);
        return copy;
    }

    @Override
    public void apply(@NotNull UserDataHolder user, @NotNull HuskSync plugin) {
        // Intentionally empty: see class documentation.
    }
}
