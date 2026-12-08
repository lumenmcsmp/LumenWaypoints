# Changelog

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
