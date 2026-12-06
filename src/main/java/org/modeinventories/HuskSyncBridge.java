package org.modeinventories;

import net.william278.husksync.api.BukkitHuskSyncAPI;
import net.william278.husksync.data.BukkitData;
import net.william278.husksync.data.Data;
import net.william278.husksync.data.Identifier;
import net.william278.husksync.data.Serializer;
import net.william278.husksync.event.BukkitPreSyncEvent;
import net.william278.husksync.event.BukkitSyncCompleteEvent;
import net.william278.husksync.user.BukkitUser;
import org.bukkit.GameMode;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;

import java.util.Optional;

/**
 * Everything that touches HuskSync. The plugin only loads this class when HuskSync is installed, so backends
 * without it run with {@link PdcStore} and never need the HuskSync classes.
 */
public final class HuskSyncBridge implements ModeStore, Listener {

    public static final Identifier ID = Identifier.from("modeinventories", "inventories");

    private final ModeInventoriesPlugin plugin;
    private final BukkitHuskSyncAPI api;

    private HuskSyncBridge(ModeInventoriesPlugin plugin) {
        this.plugin = plugin;
        this.api = BukkitHuskSyncAPI.getInstance();
    }

    /** Registers the HuskSync data entry and the sync listeners, and returns the store backed by HuskSync. */
    static ModeStore install(ModeInventoriesPlugin plugin) {
        final HuskSyncBridge bridge = new HuskSyncBridge(plugin);
        bridge.api.registerDataSerializer(ID, new Serializer.Json<>(bridge.api.getPlugin(), ModeInventories.class));
        plugin.getServer().getPluginManager().registerEvents(bridge, plugin);
        for (Identifier required : new Identifier[]{Identifier.GAME_MODE, Identifier.FLIGHT_STATUS, Identifier.INVENTORY}) {
            if (!bridge.api.getPlugin().getSettings().getSynchronization().isFeatureEnabled(required)) {
                plugin.getLogger().warning("HuskSync feature " + required + " is disabled; "
                        + "enable it in HuskSync's config.yml for full behaviour.");
            }
        }
        plugin.getLogger().info("Registered HuskSync custom data " + ID);
        return bridge;
    }

    private BukkitUser user(Player player) {
        return api.getUser(player);
    }

    @Override
    public ModeData load(Player player) {
        final Optional<? extends Data> data = user(player).getData(ID);
        if (data.isPresent() && data.get() instanceof ModeInventories stored) {
            return stored;
        }
        return new ModeInventories();
    }

    @Override
    public void save(Player player, ModeData data) {
        user(player).setData(ID, ModeInventories.of(data));
    }

    @Override
    public boolean locked(Player player) {
        return user(player).isLocked();
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onJoin(PlayerJoinEvent event) {
        // Never let a previous session's in-memory entry be saved back before HuskSync applies the snapshot.
        user(event.getPlayer()).setData(ID, new ModeInventories());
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
                    plugin.syncGameMode() ? snapshotMode : player.getGameMode(),
                    plugin.syncFlight() ? snapAllow : player.getAllowFlight(),
                    plugin.syncFlight() ? snapFlying : player.isFlying());
            plugin.getServer().getPluginManager().callEvent(sync);
            snapshot.setGameMode(BukkitData.GameMode.from(sync.getMode().name()));
            if (flight.isPresent()) {
                snapshot.setFlightStatus(BukkitData.FlightStatus.from(sync.getAllowFlight(), sync.getFlying()));
            }
        });
    }

    @EventHandler
    public void onSyncComplete(BukkitSyncCompleteEvent event) {
        final Player player = ((BukkitUser) event.getUser()).getPlayer();
        plugin.reconcile(player, true); // player is still locked here, which is intended
    }
}
