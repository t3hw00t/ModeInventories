package org.modeinventories;

import org.bukkit.GameMode;
import org.bukkit.entity.Player;
import org.bukkit.event.HandlerList;
import org.bukkit.event.player.PlayerEvent;
import org.jetbrains.annotations.NotNull;

/**
 * Fired on the main thread just before HuskSync applies a snapshot's game mode and flight status. Listeners
 * (other plugins, or this plugin's {@code sync.*} config) can override what will be applied, for example to keep
 * a fixed mode on arrival in a particular world. Inventories always follow whatever mode ends up applied.
 */
public class ModeSyncEvent extends PlayerEvent {

    private static final HandlerList HANDLERS = new HandlerList();

    private final GameMode snapshotMode;
    private final boolean snapshotAllowFlight;
    private final boolean snapshotFlying;
    private final String saveCause;
    private GameMode mode;
    private boolean allowFlight;
    private boolean flying;

    public ModeSyncEvent(@NotNull Player player, @NotNull GameMode snapshotMode, boolean snapshotAllowFlight,
                         boolean snapshotFlying, @NotNull String saveCause, @NotNull GameMode mode,
                         boolean allowFlight, boolean flying) {
        super(player);
        this.snapshotMode = snapshotMode;
        this.snapshotAllowFlight = snapshotAllowFlight;
        this.snapshotFlying = snapshotFlying;
        this.saveCause = saveCause;
        this.mode = mode;
        this.allowFlight = allowFlight;
        this.flying = flying;
    }

    /** Game mode stored in the incoming snapshot. */
    public @NotNull GameMode getSnapshotMode() {
        return snapshotMode;
    }

    public boolean getSnapshotAllowFlight() {
        return snapshotAllowFlight;
    }

    public boolean getSnapshotFlying() {
        return snapshotFlying;
    }

    /** HuskSync save cause name of the incoming snapshot (e.g. DISCONNECT, BACKUP_RESTORE). */
    public @NotNull String getSaveCause() {
        return saveCause;
    }

    /** Game mode that will be applied. Defaults to the snapshot's mode, or the player's current mode if syncing is off in config. */
    public @NotNull GameMode getMode() {
        return mode;
    }

    public void setMode(@NotNull GameMode mode) {
        this.mode = mode;
    }

    public boolean getAllowFlight() {
        return allowFlight;
    }

    public boolean getFlying() {
        return flying;
    }

    public void setFlight(boolean allowFlight, boolean flying) {
        this.allowFlight = allowFlight;
        this.flying = allowFlight && flying;
    }

    @Override
    public @NotNull HandlerList getHandlers() {
        return HANDLERS;
    }

    public static HandlerList getHandlerList() {
        return HANDLERS;
    }
}
