package org.modeinventories;

import net.william278.husksync.api.BukkitHuskSyncAPI;
import net.william278.husksync.data.BukkitData;
import net.william278.husksync.data.Data;
import net.william278.husksync.data.Identifier;
import net.william278.husksync.data.Serializer;
import net.william278.husksync.event.BukkitPreSyncEvent;
import net.william278.husksync.event.BukkitSyncCompleteEvent;
import net.william278.husksync.user.BukkitUser;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerGameModeChangeEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.logging.Level;

/**
 * Separates player inventories by game mode only (world independent) on top of HuskSync: HuskSync keeps syncing
 * the active inventory, the other modes' inventories ride along in one custom data entry of every snapshot.
 */
public class ModeInventoriesPlugin extends JavaPlugin implements Listener {

    public static final Identifier ID = Identifier.from("modeinventories", "inventories");
    private static final long FAILURE_COOLDOWN_MS = 30_000L;

    private BukkitHuskSyncAPI api;
    private final Set<UUID> swapping = new HashSet<>();
    private final Map<UUID, Long> failedAt = new HashMap<>();
    private boolean separateEnderChest;
    private boolean syncGameMode;
    private boolean syncFlight;
    private boolean blockCreativeDrop;
    private boolean debug;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        loadSettings();
        api = BukkitHuskSyncAPI.getInstance();
        api.registerDataSerializer(ID, new Serializer.Json<>(api.getPlugin(), ModeInventories.class));
        getServer().getPluginManager().registerEvents(this, this);
        getServer().getScheduler().runTaskTimer(this, this::reconcileAll, 40L, 20L);
        for (Identifier required : new Identifier[]{Identifier.GAME_MODE, Identifier.FLIGHT_STATUS, Identifier.INVENTORY}) {
            if (!api.getPlugin().getSettings().getSynchronization().isFeatureEnabled(required)) {
                getLogger().warning("HuskSync feature " + required + " is disabled; "
                        + "enable it in HuskSync's config.yml for full behaviour.");
            }
        }
        getLogger().info("Registered HuskSync custom data " + ID + " (separateEnderChest=" + separateEnderChest + ")");
    }

    private void loadSettings() {
        reloadConfig();
        syncGameMode = getConfig().getBoolean("sync.game-mode", true);
        syncFlight = getConfig().getBoolean("sync.flight", true);
        separateEnderChest = getConfig().getBoolean("inventories.separate-ender-chest", false);
        blockCreativeDrop = getConfig().getBoolean("creative.block-item-drop", false);
        debug = getConfig().getBoolean("debug", false);
    }

    // ---- data access -----------------------------------------------------------------------------------

    private BukkitUser user(Player player) {
        return api.getUser(player);
    }

    private ModeInventories load(BukkitUser user) {
        final Optional<? extends Data> data = user.getData(ID);
        if (data.isPresent() && data.get() instanceof ModeInventories stored) {
            return stored;
        }
        return new ModeInventories();
    }

    // ---- swapping --------------------------------------------------------------------------------------

    /**
     * Moves the live inventory into the stash under {@code from} and loads the stash entry of {@code to}.
     * Nothing is changed unless every serialisation step succeeded.
     */
    private boolean swap(Player player, BukkitUser user, GameMode from, GameMode to) {
        final UUID id = player.getUniqueId();
        if (!swapping.add(id)) {
            return false;
        }
        try {
            final ModeInventories current = load(user).copy();
            player.closeInventory(); // returns/drops the cursor and crafting-grid items before the snapshot of the inventory
            final String outInv = ModeLogic.encode(ItemStack.serializeItemsAsBytes(player.getInventory().getContents()));
            final String outEnder = separateEnderChest
                    ? ModeLogic.encode(ItemStack.serializeItemsAsBytes(player.getEnderChest().getContents())) : null;
            final ItemStack[] inInv = decode(current.inventories.get(to.name()), player.getInventory().getSize());
            final ItemStack[] inEnder = separateEnderChest
                    ? decode(current.enderChests.get(to.name()), player.getEnderChest().getSize()) : null;

            current.inventories.put(from.name(), outInv);
            current.inventories.remove(to.name());
            if (separateEnderChest) {
                current.enderChests.put(from.name(), outEnder);
                current.enderChests.remove(to.name());
            }
            current.active = to.name();
            player.getInventory().setContents(inInv);
            if (separateEnderChest) {
                player.getEnderChest().setContents(inEnder);
            }
            user.setData(ID, current);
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

    private void notify(Iterable<String> commands, Player player, GameMode from, GameMode to) {
        for (String template : commands) {
            final String command = template.replace("{player}", player.getName())
                    .replace("{from}", from.name()).replace("{to}", to.name())
                    .replace("{from_lower}", from.name().toLowerCase(java.util.Locale.ROOT))
                    .replace("{to_lower}", to.name().toLowerCase(java.util.Locale.ROOT));
            Bukkit.dispatchCommand(Bukkit.getConsoleSender(), command);
        }
    }

    /** Makes the live inventory belong to {@code actual}, whatever the stored tag says. */
    private void reconcile(Player player, BukkitUser user, GameMode actual) {
        final ModeInventories data = load(user);
        switch (ModeLogic.decide(data.active, actual.name())) {
            case NONE -> {
            }
            case ADOPT -> {
                final ModeInventories adopted = data.copy();
                adopted.active = actual.name();
                user.setData(ID, adopted);
            }
            case SWAP -> swap(player, user, GameMode.valueOf(data.active), actual);
        }
    }

    private void reconcileAll() {
        final long now = System.currentTimeMillis();
        for (Player player : Bukkit.getOnlinePlayers()) {
            final UUID id = player.getUniqueId();
            if (swapping.contains(id) || now - failedAt.getOrDefault(id, 0L) < FAILURE_COOLDOWN_MS) {
                continue;
            }
            final BukkitUser user = user(player);
            if (!user.isLocked()) {
                reconcile(player, user, player.getGameMode());
            }
        }
    }

    // ---- listeners -------------------------------------------------------------------------------------

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onGameModeChange(PlayerGameModeChangeEvent event) {
        final Player player = event.getPlayer();
        final BukkitUser user = user(player);
        if (user.isLocked() || swapping.contains(player.getUniqueId())) {
            return; // HuskSync is applying a snapshot: the SyncComplete reconcile handles it
        }
        final ModeInventories data = load(user);
        final GameMode from = data.active != null ? GameMode.valueOf(data.active) : player.getGameMode();
        if (from == event.getNewGameMode()) {
            reconcile(player, user, event.getNewGameMode());
        } else {
            swap(player, user, from, event.getNewGameMode());
        }
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onJoin(PlayerJoinEvent event) {
        // Never let a previous session's in-memory entry be saved back before HuskSync applies the snapshot.
        user(event.getPlayer()).setData(ID, new ModeInventories());
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        swapping.remove(event.getPlayer().getUniqueId());
        failedAt.remove(event.getPlayer().getUniqueId());
    }

    @EventHandler
    public void onPreSync(BukkitPreSyncEvent event) {
        final Player player = ((BukkitUser) event.getUser()).getPlayer();
        event.editData(snapshot -> {
            if (snapshot.getData(ID).isEmpty()) {
                snapshot.setData(ID, new ModeInventories()); // snapshot predates this plugin or came from a backend without it
            }
            final Optional<Data.GameMode> mode = snapshot.getGameMode();
            if (mode.isEmpty()) {
                return;
            }
            final GameMode snapshotMode = GameMode.valueOf(mode.get().getGameMode());
            final Optional<Data.FlightStatus> flight = snapshot.getFlightStatus();
            final boolean snapAllow = flight.map(Data.FlightStatus::isAllowFlight).orElse(player.getAllowFlight());
            final boolean snapFlying = flight.map(Data.FlightStatus::isFlying).orElse(player.isFlying());
            final ModeSyncEvent sync = new ModeSyncEvent(player, snapshotMode, snapAllow, snapFlying,
                    event.getSaveCause().name(),
                    syncGameMode ? snapshotMode : player.getGameMode(),
                    syncFlight ? snapAllow : player.getAllowFlight(),
                    syncFlight ? snapFlying : player.isFlying());
            getServer().getPluginManager().callEvent(sync);
            snapshot.setGameMode(BukkitData.GameMode.from(sync.getMode().name()));
            if (flight.isPresent()) {
                snapshot.setFlightStatus(BukkitData.FlightStatus.from(sync.getAllowFlight(), sync.getFlying()));
            }
        });
    }

    @EventHandler
    public void onSyncComplete(BukkitSyncCompleteEvent event) {
        final Player player = ((BukkitUser) event.getUser()).getPlayer();
        reconcile(player, user(player), player.getGameMode()); // player is still locked here, which is intended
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
        final ModeInventories data = load(user(target));
        sender.sendMessage(target.getName() + ": mode=" + target.getGameMode() + " tag=" + data.active
                + " stashed=" + data.inventories.keySet()
                + (separateEnderChest ? " enderStashed=" + data.enderChests.keySet() : ""));
        return true;
    }
}
