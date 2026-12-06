package org.modeinventories;

import com.google.gson.Gson;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Player;
import org.bukkit.persistence.PersistentDataType;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Standalone storage for backends without HuskSync: the state is kept in the player's own persistent data, which
 * Paper saves with the player file. The parsed copy is cached while the player is online.
 */
final class PdcStore implements ModeStore {

    private static final Gson GSON = new Gson();
    private final NamespacedKey key;
    private final Map<UUID, ModeData> cache = new HashMap<>();

    PdcStore(ModeInventoriesPlugin plugin) {
        this.key = new NamespacedKey(plugin, "state");
    }

    @Override
    public ModeData load(Player player) {
        return cache.computeIfAbsent(player.getUniqueId(), id -> {
            final String json = player.getPersistentDataContainer().get(key, PersistentDataType.STRING);
            final ModeData parsed = json == null ? null : GSON.fromJson(json, ModeData.class);
            return parsed != null ? parsed : new ModeData();
        });
    }

    @Override
    public void save(Player player, ModeData data) {
        cache.put(player.getUniqueId(), data);
        player.getPersistentDataContainer().set(key, PersistentDataType.STRING, GSON.toJson(data));
    }

    @Override
    public boolean locked(Player player) {
        return false;
    }

    @Override
    public void forget(Player player) {
        cache.remove(player.getUniqueId());
    }
}
