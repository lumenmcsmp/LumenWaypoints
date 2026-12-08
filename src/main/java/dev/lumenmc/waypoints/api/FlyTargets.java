package dev.lumenmc.waypoints.api;

import dev.lumenmc.waypoints.data.Waypoint;

import java.util.Comparator;
import java.util.List;

/** The waypoints you can fly to: same dimension only, nearest first. Pure logic, no Minecraft state. */
public final class FlyTargets {
    public record Target(String name, int x, int z, double distance) {
    }

    private FlyTargets() {
    }

    public static List<Target> of(List<Waypoint> all, String currentDimension, double playerX, double playerZ) {
        return all.stream()
                .filter(w -> w.dimension.equals(currentDimension))
                .map(w -> new Target(w.name, w.x, w.z, Math.hypot(w.x + 0.5 - playerX, w.z + 0.5 - playerZ)))
                .sorted(Comparator.comparingDouble(Target::distance))
                .toList();
    }
}
