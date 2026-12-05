package org.modeinventories;

import org.bukkit.GameMode;
import org.bukkit.entity.Player;
import org.bukkit.event.HandlerList;
import org.bukkit.event.player.PlayerEvent;
import org.jetbrains.annotations.NotNull;

/** Fired on the main thread after a player's inventory has been swapped to another game mode's inventory. */
public class ModeSwapEvent extends PlayerEvent {

    private static final HandlerList HANDLERS = new HandlerList();

    private final GameMode from;
    private final GameMode to;

    public ModeSwapEvent(@NotNull Player player, @NotNull GameMode from, @NotNull GameMode to) {
        super(player);
        this.from = from;
        this.to = to;
    }

    public @NotNull GameMode getFrom() {
        return from;
    }

    public @NotNull GameMode getTo() {
        return to;
    }

    @Override
    public @NotNull HandlerList getHandlers() {
        return HANDLERS;
    }

    public static HandlerList getHandlerList() {
        return HANDLERS;
    }
}
