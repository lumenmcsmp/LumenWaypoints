package dev.leivur.openwaypoints.api;

import dev.lumenmc.waypoints.api.LumenWaypointsApi;
import org.jspecify.annotations.Nullable;

import java.util.List;
import java.util.Optional;

/** Compat shim for the pre-rename OpenWaypoints API (used by OpenAutopilot); delegates to {@link LumenWaypointsApi}. */
@Deprecated
public final class OpenWaypointsApi {
    private OpenWaypointsApi() {
    }

    public record Point(String name, int x, int y, int z, String dimension) {
        static Point of(LumenWaypointsApi.Point p) {
            return new Point(p.name(), p.x(), p.y(), p.z(), p.dimension());
        }
    }

    public static List<Point> flyable() {
        return LumenWaypointsApi.flyable().stream().map(Point::of).toList();
    }

    public static Optional<Point> find(String name) {
        return LumenWaypointsApi.find(name).map(Point::of);
    }

    public static @Nullable String dimensionOfOther(String name) {
        return LumenWaypointsApi.dimensionOfOther(name);
    }
}
