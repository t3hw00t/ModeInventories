package org.modeinventories;

import org.bukkit.entity.Player;

/** Where a player's {@link ModeData} lives: HuskSync's per-player data, or the player's own persistent data. */
interface ModeStore {

    ModeData load(Player player);

    void save(Player player, ModeData data);

    /** True while the backing store is still applying data to the player (HuskSync snapshot sync). */
    boolean locked(Player player);

    /** Drop any in-memory copy once the player has left. */
    default void forget(Player player) {
    }
}
