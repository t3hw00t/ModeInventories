package org.modeinventories;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryType;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.event.player.PlayerCommandPreprocessEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerGameModeChangeEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.logging.Level;

/**
 * Separates player inventories by mode, world independent. A mode is a game mode, or the {@code ARCADE} mode a
 * player is in while entering or playing a minigame match. With HuskSync the stash rides along in every
 * snapshot; without it the stash is kept in the player's own persistent data.
 */
public class ModeInventoriesPlugin extends JavaPlugin implements Listener {

    private static final long FAILURE_COOLDOWN_MS = 30_000L;

    private ModeStore store;
    private final Set<UUID> swapping = new HashSet<>();
    private final Map<UUID, Long> failedAt = new HashMap<>();
    private final Map<UUID, Long> arcadeIntent = new HashMap<>();
    private boolean separateEnderChest;
    private boolean syncGameMode;
    private boolean syncFlight;
    private boolean blockCreativeDrop;
    private boolean byGameMode;
    private boolean arcadeEnabled;
    private List<String> arcadeWorlds;
    private List<String> arcadeCommands;
    private List<String> arcadeEnterWorlds;
    private long arcadeIntentMs;
    private String arcadeDenied;
    private boolean debug;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        loadSettings();
        if (getServer().getPluginManager().getPlugin("HuskSync") != null) {
            store = HuskSyncBridge.install(this);
        } else {
            store = new PdcStore(this);
            getLogger().info("HuskSync not installed: keeping inventories in the players' own data");
        }
        getServer().getPluginManager().registerEvents(this, this);
        getServer().getScheduler().runTaskTimer(this, this::reconcileAll, 40L, 20L);
        getLogger().info("byGameMode=" + byGameMode + " arcade=" + arcadeEnabled + " separateEnderChest=" + separateEnderChest);
    }

    private void loadSettings() {
        reloadConfig();
        syncGameMode = getConfig().getBoolean("sync.game-mode", true);
        syncFlight = getConfig().getBoolean("sync.flight", true);
        separateEnderChest = getConfig().getBoolean("inventories.separate-ender-chest", false);
        byGameMode = getConfig().getBoolean("inventories.by-game-mode", true);
        blockCreativeDrop = getConfig().getBoolean("creative.block-item-drop", false);
        arcadeEnabled = getConfig().getBoolean("arcade.enabled", false);
        arcadeWorlds = getConfig().getStringList("arcade.match-worlds");
        arcadeCommands = getConfig().getStringList("arcade.enter-commands");
        arcadeEnterWorlds = getConfig().getStringList("arcade.enter-worlds");
        arcadeIntentMs = Math.max(1, getConfig().getLong("arcade.intent-seconds", 15)) * 1000L;
        arcadeDenied = getConfig().getString("arcade.denied-message", "You can only start a game from the lobby.");
        debug = getConfig().getBoolean("debug", false);
    }

    boolean syncGameMode() {
        return syncGameMode;
    }

    boolean syncFlight() {
        return syncFlight;
    }

    // ---- mode resolution -------------------------------------------------------------------------------

    private boolean inMatchWorld(Player player) {
        return ModeLogic.anyGlobMatches(arcadeWorlds, player.getWorld().getName());
    }

    /** In a match world, or recently asked to start/join a game from where a match may be entered. */
    private boolean arcadeContext(Player player) {
        if (!arcadeEnabled) {
            return false;
        }
        if (inMatchWorld(player)) {
            return true;
        }
        final Long until = arcadeIntent.get(player.getUniqueId());
        return until != null && until > System.currentTimeMillis();
    }

    private String keyFor(Player player, GameMode gameMode) {
        return ModeLogic.resolve(byGameMode, arcadeContext(player), gameMode.name());
    }

    // ---- swapping --------------------------------------------------------------------------------------

    /**
     * Moves the live inventory into the stash under {@code from} and loads the stash entry of {@code to}.
     * The arcade inventory is never kept: it starts empty on entry and is discarded on exit.
     * Nothing is changed unless every serialisation step succeeded.
     */
    private boolean swap(Player player, String from, String to) {
        final UUID id = player.getUniqueId();
        if (!swapping.add(id)) {
            return false;
        }
        try {
            final ModeData current = store.load(player).copy();
            player.closeInventory(); // returns/drops the cursor and crafting-grid items before the snapshot of the inventory
            final boolean keepOut = !ModeLogic.ARCADE.equals(from);
            final boolean loadIn = !ModeLogic.ARCADE.equals(to);
            final String outInv = keepOut
                    ? ModeLogic.encode(ItemStack.serializeItemsAsBytes(player.getInventory().getContents())) : null;
            final String outEnder = keepOut && separateEnderChest
                    ? ModeLogic.encode(ItemStack.serializeItemsAsBytes(player.getEnderChest().getContents())) : null;
            final ItemStack[] inInv = loadIn
                    ? decode(current.inventories.get(to), player.getInventory().getSize())
                    : new ItemStack[player.getInventory().getSize()];
            final ItemStack[] inEnder = separateEnderChest && loadIn
                    ? decode(current.enderChests.get(to), player.getEnderChest().getSize()) : null;

            // Experience is only separated around the arcade mode: stashed on entry, restored on exit.
            if (!keepOut) {
                final float[] restored = ModeLogic.decodeExperience(current.experience.remove(to));
                player.setLevel(restored == null ? 0 : (int) restored[0]);
                player.setExp(restored == null ? 0f : restored[1]);
            } else if (!loadIn) {
                current.experience.put(from, ModeLogic.encodeExperience(player.getLevel(), player.getExp()));
                player.setLevel(0);
                player.setExp(0f);
            }
            if (keepOut) {
                current.inventories.put(from, outInv);
                if (separateEnderChest) {
                    current.enderChests.put(from, outEnder);
                }
            } else {
                current.inventories.remove(from);
                current.enderChests.remove(from);
            }
            current.inventories.remove(to);
            if (separateEnderChest) {
                current.enderChests.remove(to);
            }
            current.active = to;
            player.getInventory().setContents(inInv);
            if (separateEnderChest && loadIn) {
                player.getEnderChest().setContents(inEnder);
            }
            store.save(player, current);
            failedAt.remove(id);
            getServer().getScheduler().runTask(this, player::updateInventory);
            getServer().getPluginManager().callEvent(new ModeSwapEvent(player, from, to));
            notify(getConfig().getStringList("notifications.swapped-commands"), player, from, to);
            if (debug) {
                getLogger().info("Swapped " + player.getName() + " " + from + " -> " + to);
            }
            return true;
        } catch (RuntimeException ex) {
            failedAt.put(id, System.currentTimeMillis());
            getLogger().log(Level.SEVERE, "Inventory swap failed for " + player.getName() + " (" + from + " -> " + to
                    + "); nothing was changed", ex);
            notify(getConfig().getStringList("notifications.swap-failed-commands"), player, from, to);
            return false;
        } finally {
            swapping.remove(id);
        }
    }

    private static ItemStack[] decode(String stored, int size) {
        if (stored == null) {
            return new ItemStack[size];
        }
        return ItemStack.deserializeItemsFromBytes(ModeLogic.decode(stored));
    }

    private void notify(Iterable<String> commands, Player player, String from, String to) {
        for (String template : commands) {
            final String command = template.replace("{player}", player.getName())
                    .replace("{from}", from).replace("{to}", to)
                    .replace("{from_lower}", from.toLowerCase(java.util.Locale.ROOT))
                    .replace("{to_lower}", to.toLowerCase(java.util.Locale.ROOT));
            Bukkit.dispatchCommand(Bukkit.getConsoleSender(), command);
        }
    }

    /**
     * Makes the live inventory belong to the player's current mode, whatever the stored tag says.
     * {@code ignoreLock} is for the HuskSync sync-complete hook, which runs while the player is still locked.
     */
    void reconcile(Player player, boolean ignoreLock) {
        final UUID id = player.getUniqueId();
        if (!ignoreLock && (swapping.contains(id) || store.locked(player)
                || System.currentTimeMillis() - failedAt.getOrDefault(id, 0L) < FAILURE_COOLDOWN_MS)) {
            return;
        }
        final String actual = keyFor(player, player.getGameMode());
        final ModeData data = store.load(player);
        switch (ModeLogic.decide(data.active, actual)) {
            case NONE -> {
            }
            case ADOPT -> {
                final ModeData adopted = data.copy();
                adopted.active = actual;
                store.save(player, adopted);
            }
            case SWAP -> swap(player, data.active, actual);
        }
    }

    private void reconcileAll() {
        final long now = System.currentTimeMillis();
        for (Player player : Bukkit.getOnlinePlayers()) {
            final UUID id = player.getUniqueId();
            final Long until = arcadeIntent.get(id);
            if (until != null) {
                if (inMatchWorld(player)) {
                    arcadeIntent.remove(id); // the world decides from here on
                } else if (until > now && player.getOpenInventory().getTopInventory().getType() != InventoryType.CRAFTING) {
                    arcadeIntent.put(id, now + arcadeIntentMs); // a game menu is open: keep the arcade inventory
                } else if (until <= now) {
                    arcadeIntent.remove(id);
                }
            }
            reconcile(player, false);
        }
    }

    // ---- listeners -------------------------------------------------------------------------------------

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onGameModeChange(PlayerGameModeChangeEvent event) {
        final Player player = event.getPlayer();
        if (store.locked(player) || swapping.contains(player.getUniqueId())) {
            return; // HuskSync is applying a snapshot: the SyncComplete reconcile handles it
        }
        final ModeData data = store.load(player);
        final String from = data.active != null ? data.active : keyFor(player, player.getGameMode());
        final String to = keyFor(player, event.getNewGameMode());
        if (from.equals(to)) {
            reconcile(player, false);
        } else {
            swap(player, from, to);
        }
    }

    /** Swaps into the arcade inventory before a game plugin wipes the player, and refuses it where that is unsafe. */
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onCommand(PlayerCommandPreprocessEvent event) {
        if (!arcadeEnabled || !ModeLogic.commandMatches(arcadeCommands, event.getMessage())) {
            return;
        }
        final Player player = event.getPlayer();
        if (arcadeContext(player)) {
            return;
        }
        if (!arcadeEnterWorlds.isEmpty() && !ModeLogic.anyGlobMatches(arcadeEnterWorlds, player.getWorld().getName())) {
            event.setCancelled(true);
            player.sendMessage(Component.text(arcadeDenied, NamedTextColor.RED));
            return;
        }
        final UUID id = player.getUniqueId();
        arcadeIntent.put(id, System.currentTimeMillis() + arcadeIntentMs);
        reconcile(player, false);
        if (!ModeLogic.ARCADE.equals(store.load(player).active)) {
            arcadeIntent.remove(id);
            event.setCancelled(true); // the inventory could not be stashed: do not let the game plugin wipe it
            player.sendMessage(Component.text("Could not store your inventory safely; try again in a moment.",
                    NamedTextColor.RED));
        }
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onWorldChange(PlayerChangedWorldEvent event) {
        final Player player = event.getPlayer();
        if (inMatchWorld(player)) {
            arcadeIntent.remove(player.getUniqueId());
        }
        getServer().getScheduler().runTask(this, () -> {
            if (player.isOnline()) { // a player who quit this tick is handled in onQuit, never swapped after the save
                reconcile(player, false);
            }
        });
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onJoin(PlayerJoinEvent event) {
        final Player player = event.getPlayer();
        getServer().getScheduler().runTaskLater(this, () -> {
            if (player.isOnline()) {
                reconcile(player, false);
            }
        }, 2L);
    }

    /**
     * Runs last, before Paper saves the player. A game plugin that moves the leaving player out of its match
     * world has done so by now, so the normal inventory is put back into what gets saved.
     */
    @EventHandler(priority = EventPriority.MONITOR)
    public void onQuit(PlayerQuitEvent event) {
        reconcile(event.getPlayer(), false);
        final UUID id = event.getPlayer().getUniqueId();
        swapping.remove(id);
        failedAt.remove(id);
        arcadeIntent.remove(id);
        store.forget(event.getPlayer());
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onDrop(PlayerDropItemEvent event) {
        if (blockCreativeDrop && event.getPlayer().getGameMode() == GameMode.CREATIVE) {
            event.setCancelled(true);
        }
    }

    // ---- command ---------------------------------------------------------------------------------------

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (args.length >= 1 && args[0].equalsIgnoreCase("reload")) {
            loadSettings();
            sender.sendMessage("modeinventories: config reloaded");
            return true;
        }
        final Player target = args.length >= 2 ? Bukkit.getPlayerExact(args[1])
                : sender instanceof Player self ? self : null;
        if (target == null) {
            sender.sendMessage("Usage: /modeinv status [player] | /modeinv reload");
            return true;
        }
        final ModeData data = store.load(target);
        sender.sendMessage(target.getName() + ": mode=" + target.getGameMode() + " key=" + keyFor(target, target.getGameMode())
                + " tag=" + data.active + " stashed=" + data.inventories.keySet()
                + (separateEnderChest ? " enderStashed=" + data.enderChests.keySet() : ""));
        return true;
    }
}
