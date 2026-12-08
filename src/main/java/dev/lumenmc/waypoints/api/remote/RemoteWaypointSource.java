package dev.lumenmc.waypoints.api.remote;

import java.util.List;

/**
 * A client-side provider of read-only waypoints. Register it with
 * {@link dev.lumenmc.waypoints.api.LumenWaypointsApi#registerRemoteSource}. Its waypoints are shown in the list (tagged
 * as remote), drawn in the world and returned by {@code flyable()}/{@code find()}, unless the player hides the source or
 * a single waypoint. They are never written to the player's waypoint file.
 *
 * <p>{@link #waypoints()} is called often (every frame); return a cached list.
 */
public interface RemoteWaypointSource {
    /** Stable id of the source, e.g. {@code mymod:camps}. The player's hide preference is saved under it. */
    String id();

    /** Name shown in the Server tab. */
    String displayName();

    List<Remote> waypoints();
}
