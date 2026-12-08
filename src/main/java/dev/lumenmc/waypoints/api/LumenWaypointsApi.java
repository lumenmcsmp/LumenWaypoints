package dev.lumenmc.waypoints.api;

import dev.lumenmc.waypoints.data.Dimensions;
import dev.lumenmc.waypoints.data.ModConfig;
import dev.lumenmc.waypoints.data.Waypoint;
import dev.lumenmc.waypoints.data.WaypointStore;
import dev.lumenmc.waypoints.api.remote.RemoteWaypointSource;
import dev.lumenmc.waypoints.remote.RemoteWaypoints;
import net.minecraft.client.Minecraft;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Read-only API for other client mods. Everything is relative to the dimension the player is currently in: a waypoint
 * from another dimension is not "flyable" from here (unless the player turned on the Overworld/Nether x8 conversion in
 * LumenWaypoints, in which case the converted coordinates are returned).
 *
 * <p>Call these from the client thread. Before a world is joined the lists are empty.
 */
public final class LumenWaypointsApi {
    private LumenWaypointsApi() {
    }

    /**
     * A waypoint as seen from the current dimension.
     *
     * @param name      waypoint name as typed by the player
     * @param x         block X in the current dimension (converted if x8 conversion is on)
     * @param y         block Y as saved
     * @param z         block Z in the current dimension (converted if x8 conversion is on)
     * @param dimension dimension the waypoint was saved in, e.g. {@code minecraft:the_nether}
     * @param remote    true if it comes from a server or another mod (read-only), not from the player's own file
     * @param sourceId  id of the remote source, or null for the player's own waypoints
     */
    public record Point(String name, int x, int y, int z, String dimension, boolean remote, @Nullable String sourceId) {
        public Point(String name, int x, int y, int z, String dimension) {
            this(name, x, y, z, dimension, false, null);
        }
    }

    /** Adds a client-side provider of read-only waypoints (replaces one with the same id). Client thread. */
    public static void registerRemoteSource(RemoteWaypointSource source) {
        RemoteWaypoints.get().register(source);
    }

    public static void unregisterRemoteSource(String id) {
        RemoteWaypoints.get().unregister(id);
    }

    /** Waypoints usable from where the player is now, in list order. */
    public static List<Point> flyable() {
        return flyable(merged(), currentDimension(), ModConfig.get().convertDimensions);
    }

    /** A waypoint of this dimension by name (case-insensitive). */
    public static Optional<Point> find(String name) {
        return find(merged(), name, currentDimension(), ModConfig.get().convertDimensions);
    }

    /**
     * If no waypoint called {@code name} exists here but one exists in another dimension, returns that dimension id,
     * otherwise null. Lets a caller say "that waypoint is in the Nether".
     */
    public static @Nullable String dimensionOfOther(String name) {
        return dimensionOfOther(merged(), name, currentDimension(), ModConfig.get().convertDimensions);
    }

    /** The player's own waypoints first, then the remote ones they have not hidden. */
    private static List<Waypoint> merged() {
        return merge(WaypointStore.get().waypoints(), RemoteWaypoints.get().visibleAsWaypoints());
    }

    /** Local waypoints first (so a local name wins over a remote one in {@code find}), then the remote ones. */
    public static List<Waypoint> merge(List<Waypoint> local, List<Waypoint> remote) {
        if (remote.isEmpty()) return local;
        List<Waypoint> all = new ArrayList<>(local.size() + remote.size());
        all.addAll(local);
        all.addAll(remote);
        return all;
    }

    // ---- pure logic (no Minecraft state), used above and by the tests ---------------------------------------------

    public static List<Point> flyable(List<Waypoint> all, String currentDimension, boolean convert) {
        List<Point> out = new ArrayList<>();
        for (Waypoint w : all) {
            int[] xz = Dimensions.project(w, currentDimension, convert);
            if (xz != null) out.add(new Point(w.name, xz[0], w.y, xz[1], w.dimension, w.remote, w.sourceId));
        }
        return out;
    }

    public static Optional<Point> find(List<Waypoint> all, String name, String currentDimension, boolean convert) {
        return flyable(all, currentDimension, convert).stream().filter(p -> p.name().equalsIgnoreCase(name)).findFirst();
    }

    public static @Nullable String dimensionOfOther(List<Waypoint> all, String name, String currentDimension, boolean convert) {
        if (find(all, name, currentDimension, convert).isPresent()) return null;
        for (Waypoint w : all) {
            if (w.name.equalsIgnoreCase(name)) return w.dimension;
        }
        return null;
    }

    private static String currentDimension() {
        Minecraft mc = Minecraft.getInstance();
        return mc.level != null ? mc.level.dimension().identifier().toString() : "";
    }
}
