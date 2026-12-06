package org.modeinventories;

import org.bukkit.GameMode;
import org.bukkit.entity.Player;
import org.bukkit.event.HandlerList;
import org.bukkit.event.player.PlayerEvent;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/** Fired on the main thread after a player's inventory has been swapped to another mode's inventory. */
public class ModeSwapEvent extends PlayerEvent {

    private static final HandlerList HANDLERS = new HandlerList();

    private final String from;
    private final String to;

    public ModeSwapEvent(@NotNull Player player, @NotNull String from, @NotNull String to) {
        super(player);
        this.from = from;
        this.to = to;
    }

    /** Mode key swapped away from: a game mode name, {@code ARCADE} or {@code DEFAULT}. */
    public @NotNull String getFromKey() {
        return from;
    }

    /** Mode key swapped to: a game mode name, {@code ARCADE} or {@code DEFAULT}. */
    public @NotNull String getToKey() {
        return to;
    }

    /** The game mode swapped away from, or {@code null} when the key is not a game mode (arcade, default). */
    public @Nullable GameMode getFrom() {
        return gameMode(from);
    }

    /** The game mode swapped to, or {@code null} when the key is not a game mode (arcade, default). */
    public @Nullable GameMode getTo() {
        return gameMode(to);
    }

    private static @Nullable GameMode gameMode(String key) {
        try {
            return GameMode.valueOf(key);
        } catch (IllegalArgumentException ex) {
            return null;
        }
    }

    @Override
    public @NotNull HandlerList getHandlers() {
        return HANDLERS;
    }

    public static HandlerList getHandlerList() {
        return HANDLERS;
    }
}
