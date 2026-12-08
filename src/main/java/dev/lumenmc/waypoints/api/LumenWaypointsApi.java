package dev.lumenmc.waypoints.api;

import dev.lumenmc.waypoints.data.Dimensions;
import dev.lumenmc.waypoints.data.ModConfig;
import dev.lumenmc.waypoints.data.Waypoint;
import dev.lumenmc.waypoints.data.WaypointStore;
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
     */
    public record Point(String name, int x, int y, int z, String dimension) {
    }

    /** Waypoints usable from where the player is now, in list order. */
    public static List<Point> flyable() {
        return flyable(WaypointStore.get().waypoints(), currentDimension(), ModConfig.get().convertDimensions);
    }

    /** A waypoint of this dimension by name (case-insensitive). */
    public static Optional<Point> find(String name) {
        return find(WaypointStore.get().waypoints(), name, currentDimension(), ModConfig.get().convertDimensions);
    }

    /**
     * If no waypoint called {@code name} exists here but one exists in another dimension, returns that dimension id,
     * otherwise null. Lets a caller say "that waypoint is in the Nether".
     */
    public static @Nullable String dimensionOfOther(String name) {
        return dimensionOfOther(WaypointStore.get().waypoints(), name, currentDimension(), ModConfig.get().convertDimensions);
    }

    // ---- pure logic (no Minecraft state), used above and by the tests ---------------------------------------------

    public static List<Point> flyable(List<Waypoint> all, String currentDimension, boolean convert) {
        List<Point> out = new ArrayList<>();
        for (Waypoint w : all) {
            int[] xz = Dimensions.project(w, currentDimension, convert);
            if (xz != null) out.add(new Point(w.name, xz[0], w.y, xz[1], w.dimension));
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
