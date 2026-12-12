# Changelog

## 1.15.0
- Commands: the mod's commands now live under `/lumenui` (see the table in LumenMC `docs/COMANDOS.md`). The old `/lumen*` roots are gone, with no aliases.

## 1.14.0
- Every command now starts with `/lumen` (see the README); the old short names and aliases were removed.

## 1.13.1
- The waypoint list no longer leaves a blank gap before names without an item icon, and long names end in "..." instead of being cut off.
- Server waypoints hide the Delete/Share/Edit buttons they cannot use (more room for the name) and drop the redundant "[server]" tag.
- The search box and the Sort/Dimension/Folder filters are the same width, so their labels fit.

## 1.13.0
- Chat sharing now sends a readable line (`⌂ Iron base · Overworld · 120, 64, -340`) instead of the `[wp:...]` token. Clients with the mod get `[+ Add]`; the old token is still accepted.
- Share with...: players without the mod now receive the readable line (it counts toward the hourly limit).
- Names lose section signs, control and invisible direction characters before being sent.

## 1.12.2
Bug pass.
- Client without LumenUI: the mod no longer fails to load (a class referenced a LumenUI type while verifying). Screens go through one gate that shows a plain "needs LumenUI" message when it is missing or too old.
- A waypoint or config file that cannot be parsed is now copied to `<name>.corrupt-<time>` before the next save would overwrite it; saves go through a temp file and an atomic move; null fields in hand-edited or imported files no longer cause NPEs; config values out of range are reset.
- Legacy migration copies into a scratch folder and renames at the end, so an interrupted copy is retried instead of leaving a half config.
- Sharing: the client cuts the name to 32 characters and removes control characters before sending (a longer name made the packet fail to encode and could drop the client); reconnecting no longer resets the per-hour limit; players without the mod no longer use up the sender's limit; the limit uses a monotonic clock; section signs (chat colour codes) are refused in shared and pushed names.
- Remote sources: broken entries from third-party sources are skipped instead of throwing every frame; `ServerWaypointsApi.push` accepts a null list.
- Edit screen labels (Dimension, Symbol, Folder) and the quick-add message are translated.

## 1.12.1
- Keybinds are now unbound by default; assign them in Controls.

## 1.12.0
- Remote waypoints: `api.remote.RemoteWaypointSource` and `LumenWaypointsApi.registerRemoteSource`; remote waypoints are merged into `flyable()`/`find()` (`Point.remote`, `Point.sourceId`), drawn in the world and listed tagged `[server]`. In memory only; the player can hide a source or a single waypoint (saved per source id).
- Own network channel (`lumenwaypoints:sync_v1`, `share_v1`, `shared_v1`): servers push waypoints, players share waypoints with consent (Accept/Reject in chat and in the new Server screen).
- Light optional server side in the same jar (`environment: *`, new `main` entrypoint): `ServerWaypointsApi.push`, share validation and per-hour rate limit, `config/lumenwaypoints-server.json`.
- UI: **Server** button/screen in the list, **Share with...** in the waypoint editor. No new keys; two internal client subcommands back the chat buttons.
- LumenUI is now `recommends` instead of `depends` so a dedicated server does not need it (clients still do).
- Translations en_us and es_ar.

## 1.11.0
- Renamed from OpenWaypoints to LumenWaypoints.
