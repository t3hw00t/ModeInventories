# ModeInventories

Separate player inventories by **game mode only** (survival, creative, adventure, spectator), independent of the world, and keep them all in sync across a [HuskSync](https://github.com/WiIIiam278/HuskSync) cluster.

- A player has one inventory per game mode, everywhere. Switching mode swaps inventories instantly, on any world and any server.
- Nothing stops syncing: the mode is a key, not a restriction.
- HuskSync keeps doing what it does (transport, locking, Redis/database storage, snapshot history and rollback). ModeInventories only adds the other modes' inventories as one extra entry in each HuskSync snapshot, so restoring a snapshot restores every mode together.
- No world logic. Who is allowed which mode where is left to other plugins (Multiverse-Core, WorldGuard, ...); whatever changes the mode, the inventory follows.

## Requirements

- Paper 1.21.x (built and tested on 1.21.11), Java 21+
- HuskSync 4.1.0 with `features.inventory`, `features.game_mode` and `features.flight_status` set to `true`. The plugin warns at startup if one is off.
- The plugin must be installed on **every server in the HuskSync cluster**. A server without it drops the stored per-mode inventories from the next snapshot it saves.

## How it works

HuskSync's own inventory slot always holds the inventory of the mode the player is currently in. The plugin registers one custom HuskSync data entry (`modeinventories:inventories`) holding the inventories of all other modes (Paper item bytes, Base64) plus a tag saying which mode the live inventory belongs to.

On `PlayerGameModeChangeEvent` it swaps the live inventory with the stored one in a single synchronous step; if any serialisation step fails nothing is changed and the error is logged. A reconcile check (when HuskSync finishes a sync, and once a second for unlocked players) swaps whenever the tag and the actual mode disagree, whoever changed the mode.

## Configuration

| Key | Default | Meaning |
|---|---|---|
| `sync.game-mode`, `sync.flight` | `true` | Take mode / flight from the HuskSync snapshot on arrival. `false` keeps the local value. |
| `inventories.separate-ender-chest` | `false` | `true`: each mode has its own ender chest instead of sharing one. |
| `creative.block-item-drop` | `false` | Cancel item drops by creative players. |
| `notifications.swapped-commands`, `swap-failed-commands` | empty | Console commands run after a swap or a failed swap. Placeholders `{player}` `{from}` `{to}` `{from_lower}` `{to_lower}`. |

`/modeinv status [player]` and `/modeinv reload` need `modeinventories.admin` (default: op).

## Hooks for other plugins

- `org.modeinventories.ModeSyncEvent`: fired on the main thread just before HuskSync applies a snapshot's game mode and flight. Call `setMode(...)` / `setFlight(...)` to override what is applied (for example to keep a fixed mode on arrival in a world). Inventories follow whatever mode ends up applied.
- `org.modeinventories.ModeSwapEvent`: fired after each swap (`getFrom()`, `getTo()`).

## Build

Plain `javac`, no build system yet (a Gradle or Maven build is a welcome contribution):

```
LIBS=/path/to/jars ./build.sh
```

`LIBS` must contain the Paper API jar and its dependencies (adventure, guava, gson, annotations, bungeecord-chat) and the HuskSync Bukkit jar. The result is `build/mode-inventories.jar`.

## Status and limitations

Tested by hand with one account on a Paper 1.21.11 + HuskSync 4.1.0 two-server cluster: mode round trips, server transfers, quit and rejoin, server restart, rapid toggles, `/userdata restore`, Multiverse-Core `enforce-gamemode` world changes, and item fidelity (custom plugin items, shulker boxes, bundles, books, enchanted and named items, heads, armor, offhand) all came back identical. A stack held on the cursor and a stack in the 2x2 crafting grid at the moment of a swap are returned to the inventory first and survive the round trip with nothing lost or dropped. Two players toggling their game mode at the same moment (32 interleaved changes) both kept their inventories byte-identical, and `creative.block-item-drop` blocks creative drops as documented. Bedrock (Geyser/Floodgate) was checked with one player: swaps, the creative item picker, the inventory screen and a transfer to another server and back all behaved correctly, with every item accounted for. A hard kill (`kill -9`) of a server with two players online rolled both back to the last HuskSync snapshot, coherently: the right mode, every item exactly once, the stored creative inventory intact, and nothing from after the snapshot. There are no automated tests beyond a small pure-logic self-check.

- Restoring a snapshot taken before the plugin was installed has no stored modes; afterwards the live inventory is assumed to belong to the current mode.
- Items in a stored mode are opaque to HuskSync's `/userdata view`.
- The ender chest is shared across modes by default, and a creative player can still hand items to others in ways this plugin does not block.
- Compiled against HuskSync 4.1.0; other versions are untested.

## License

MIT, see [LICENSE](LICENSE).
