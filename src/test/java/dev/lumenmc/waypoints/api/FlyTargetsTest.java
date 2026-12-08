package dev.lumenmc.waypoints.api;

import dev.lumenmc.waypoints.data.Dimensions;
import dev.lumenmc.waypoints.data.Waypoint;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FlyTargetsTest {
    private final List<Waypoint> all = List.of(
            new Waypoint("Far", 1000, 64, 0, Dimensions.OVERWORLD),
            new Waypoint("Near", 10, 64, 0, Dimensions.OVERWORLD),
            new Waypoint("Nether base", 5, 64, 5, Dimensions.NETHER));

    @Test
    void sameDimensionOnlyNearestFirst() {
        var targets = FlyTargets.of(all, Dimensions.OVERWORLD, 0, 0);
        assertEquals(List.of("Near", "Far"), targets.stream().map(FlyTargets.Target::name).toList());
        assertEquals(10, targets.getFirst().x());
    }

    @Test
    void otherDimensionNeverOffered() {
        assertEquals(List.of("Nether base"), FlyTargets.of(all, Dimensions.NETHER, 0, 0).stream().map(FlyTargets.Target::name).toList());
        assertTrue(FlyTargets.of(all, Dimensions.END, 0, 0).isEmpty());
    }
}
