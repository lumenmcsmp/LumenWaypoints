# LumenWaypoints

![LumenWaypoints](docs/thumbnail.png)

A simple, open source waypoint mod for Fabric (Minecraft 26.3). Works fine client-side only. Since 1.12.0 the same jar can also go on a server (optional) to push server places as waypoints and let players share waypoints with consent.

**Report issues to:** https://github.com/lumenmcsmp/LumenWaypoints/issues

**Renamed from OpenWaypoints** (1.11.0). Mod id is now `lumenui waypoints`, Java package `dev.lumenmc.waypoints`. On first start your `config/openwaypoints/` folder (settings and every world's waypoints) is copied once to `config/lumenwaypoints/`; the old folder is kept. Saved button positions from the old id are lost. The old `/openwaypoints` command, the `openwaypoints:flight` entrypoint, the `openwaypoints` mod id (via `provides`) and the old `dev.leivur.openwaypoints.api` classes still work for OpenAutopilot.

An independent, from-scratch alternative inspired by the feature set of wWaypoints. It shares no code with it.

**Clients should have [LumenUI](https://github.com/lumenmcsmp/LumenUI)** (0.3.0 or newer, shared GUI library) next to this mod in `mods/` (a dedicated server does not need it). Without it the game still starts, waypoints still draw in the world and the commands, chat sharing and API work, but the screens (list, options) show a message asking for LumenUI instead. To build from source, put `lumenui-<version>+26.3.jar` (built from the LumenUI repo) in `libs/`.

## Features
- Beam, block outline and floating label (icon, name, distance) in the world
- Folders, colors, glyph icons or **any item/block as icon** (searchable picker)
- Searchable and sortable list (name, distance, newest) with a folder filter
- Waypoints are stored per world/server and per dimension; Overworld and Nether coordinates are converted (x8)
- **Add by coordinates**: the **At coords** button in the list opens the editor prefilled from your clipboard (works with F3+C, `x y z`, `x: 1 y: 2 z: 3`); the editor also has a **Paste** button, a dimension picker and **Duplicate**. **Show all / Hide all** apply to the current filter.
- **Grouped list**: waypoints are grouped under their folder; click a folder header to collapse or expand it, and use its **Hide all / Show all** to toggle the whole folder in the world. Hidden waypoints keep their colour and show a small gray x. Sort order and collapsed folders are remembered between sessions. The dimension filter (Here, Overworld, Nether, End, All dims) always opens on **Here**; every waypoint can be edited from any dimension, and **At coords** creates in the dimension you are viewing.
- **Folders per dimension**: every folder belongs to one dimension (Overworld, Nether, End) and only holds waypoints from it. The **Folders** manager creates, renames, recolours, reorders, hides/shows, collapses and deletes folders. Press **Select** to show tick boxes, tick waypoints (or **Sel** a whole folder) and use **Move** to put them in a folder. Older folders are migrated automatically (a folder with waypoints in several dimensions is split into one per dimension). All selectors (sort, folder, dimension, icon...) are dropdowns.
- **Share in chat**: one click sends a waypoint as a readable line, `⌂ Iron base · Overworld · 120, 64, -340` (the symbol is the waypoint's icon; dimensions from mods show their id). Everyone can read it; players with the mod also get a clickable `[+ Add]`. The button only appears when the message ends in exactly that form. The colour does not travel in text. Works on any server. Tokens from 1.12 and earlier (`[wp:...]`) are still understood; clients older than 1.13.0 only read the new line.
- **Server waypoints** (1.12.0, needs the mod on the server): waypoints a server pushes (for example its saved places) appear in your list tagged `[server]`, in the world and in the API. They are read-only and never saved in your file; you can hide a whole source or a single one (the preference is saved per source id). Mods can also register their own client-side sources.
- **Share with a player** (1.12.0, needs the mod on the server and on your client): **Share with...** in the waypoint editor sends it to an online player (without the mod they receive the readable line). With the mod they get `X shares "Y" with you [Accept] [Reject]` in chat (also listed in the **Server** screen); accepting saves it as a normal local waypoint. The server validates it (name up to 32 chars, coordinates within 30M, real dimension, only connected players) and limits shares per player per hour.
- **Share as a file**: export to JSON, import from JSON

## Controls
| Key | Action |
| --- | --- |
| (unbound) | Open the waypoint list |
| (unbound) | Save a waypoint where you stand |

Keybinds are unbound by default; assign them in Controls.

## Commands (`/lumenui waypoints`, alias `/lumenui waypoints`)
- `/lumenui waypoints` or `/lumenui waypoints open`: open the list
- `/lumenui waypoints add <name>`: save a waypoint at your position
- `/lumenui waypoints addat <x> <y> <z> <name>`: save a waypoint at exact coordinates
- `/lumenui waypoints remove <name>`
- `/lumenui waypoints share <name> [player]`: public chat, or a private `/msg` if a player is given
- `/lumenui waypoints export`: write all waypoints to `config/lumenwaypoints/exports/`
- `/lumenui waypoints import <file>`: import a JSON file (looked up in `exports/`, `import/`, or an absolute path)

The Import button in the list imports every `.json` file in `config/lumenwaypoints/import/`.

## Options
Open them from Mod Menu, or with the **Options** button in the waypoint list: show or hide the beam, outline, label and icon; distance and coordinates in the label (optional); draw the outline, label and icon through blocks (or not; icons are hidden behind blocks by default); hide waypoints farther or closer than N blocks; text size, icon size and text style (normal, bold, extra bold); distance format (meters or km); Overworld/Nether x8 conversion. Labels use the vanilla nametag renderer and are hidden with F1. Stored in `config/lumenwaypoints/config.json`.

## Server side (optional)
Put the same jar on the server. It creates `config/lumenwaypoints-server.json`:
```json
{ "waypointSharing": true, "placesAsWaypoints": true, "maxSharesPerHour": 20 }
```
`waypointSharing=false` removes the share channel (clients hide **Share with...**). `placesAsWaypoints=false` makes `ServerWaypointsApi.push` do nothing for the `places` channel. Without the mod on the server, the client behaves exactly as before. The network channels are `lumenwaypoints:sync_v1`, `share_v1` and `shared_v1`.

### ServerWaypointsApi (for server mods)
```java
import dev.lumenmc.waypoints.api.ServerWaypointsApi;
import dev.lumenmc.waypoints.api.remote.Remote;

// replaces everything previously pushed on that channel; an empty list clears it
boolean sent = ServerWaypointsApi.push(serverPlayer, "places", List.of(
        new Remote("place-12", "Spawn market", 120, 64, -300, "minecraft:overworld", 0x55FF55, "★")));
ServerWaypointsApi.pushUpdate(serverPlayer, "places", changedOnly); // upsert by id, removes nothing
ServerWaypointsApi.canPush(serverPlayer);                           // client has the mod
```
Channels: `places` or `shared`. Invalid entries are dropped, max 512. Returns false if the client lacks the mod, the channel is unknown or `placesAsWaypoints` is off. Call from the server thread.

## Building
```
./gradlew build            # jar in build/libs
./gradlew test             # unit tests
./gradlew runClientGametest  # starts a client, creates a world, takes screenshots
```

MIT licensed.

## Fly to (with a flight mod)
If a flight mod that implements `FlightController` is installed (for example [OpenAutopilot](https://github.com/lumenmcsmp/LumenAutopilot)), the waypoint list gets a **Fly to...** dropdown (waypoints of your current dimension, nearest first) and a **Stop** button. Pick a waypoint and the mod takes off, flies there and lands. Without such a mod these controls do not appear.

## API for other mods
`dev.lumenmc.waypoints.api.LumenWaypointsApi` is a small read-only API (client side) for mods that want to use your waypoints:

- `flyable()`: waypoints of the dimension the player is in (coordinates converted if the Overworld/Nether x8 option is on)
- `find(name)`: one of those by name, case-insensitive
- `dimensionOfOther(name)`: the dimension of a same-named waypoint that is **not** usable from here, or `null`
- `registerRemoteSource(RemoteWaypointSource)` / `unregisterRemoteSource(id)`: provide read-only waypoints from your own mod. Results of `flyable()`/`find()` carry `remote()` and `sourceId()`; remote waypoints the player hid are not returned.

`FlightController` (registered as the Fabric entrypoint `lumenwaypoints:flight`) lets a flight mod plug into the list: `flyTo(name, x, z)`, `isActive()`, `stop()`.

Add it as a compile-only dependency (`dev.lumenmc:lumenwaypoints`, publish to your local Maven with `./gradlew publishToMavenLocal`) and keep it optional by checking `FabricLoader.getInstance().isModLoaded("lumenwaypoints")` before touching the API classes.
