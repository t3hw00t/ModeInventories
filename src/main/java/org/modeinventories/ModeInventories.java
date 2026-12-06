package org.modeinventories;

import net.william278.husksync.HuskSync;
import net.william278.husksync.adapter.Adaptable;
import net.william278.husksync.data.Data;
import net.william278.husksync.data.UserDataHolder;
import org.jetbrains.annotations.NotNull;

/**
 * {@link ModeData} as custom HuskSync data carried inside every snapshot: the inventories of every mode except the
 * one the player is currently in (HuskSync's own inventory slot always holds the active mode's inventory).
 *
 * <p>{@link #apply} is a no-op: this data is never "applied" to the player, it is only kept in HuskSync's
 * per-player data store so it travels with each snapshot. The JSON shape is that of {@link ModeData}.
 */
public class ModeInventories extends ModeData implements Data, Adaptable {

    public ModeInventories() {
    }

    static ModeInventories of(ModeData data) {
        final ModeInventories copy = new ModeInventories();
        copy.active = data.active;
        copy.inventories.putAll(data.inventories);
        copy.enderChests.putAll(data.enderChests);
        copy.experience.putAll(data.experience);
        return copy;
    }

    @Override
    public void apply(@NotNull UserDataHolder user, @NotNull HuskSync plugin) {
        // Intentionally empty: see class documentation.
    }
}
