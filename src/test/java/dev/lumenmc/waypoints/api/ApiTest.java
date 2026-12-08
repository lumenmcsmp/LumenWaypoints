package dev.lumenmc.waypoints.api;

import dev.lumenmc.waypoints.data.Dimensions;
import dev.lumenmc.waypoints.data.Waypoint;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class ApiTest {
    private final List<Waypoint> all = List.of(
            new Waypoint("Home", 100, 64, -200, Dimensions.OVERWORLD),
            new Waypoint("Fortress", 80, 70, 40, Dimensions.NETHER),
            new Waypoint("Dragon", 0, 60, 0, Dimensions.END));

    @Test
    void onlyCurrentDimension() {
        var here = LumenWaypointsApi.flyable(all, Dimensions.NETHER, false);
        assertEquals(1, here.size());
        assertEquals("Fortress", here.getFirst().name());
        assertEquals(80, here.getFirst().x());
        assertEquals(40, here.getFirst().z());
    }

    @Test
    void findIsCaseInsensitiveAndDimensionScoped() {
        assertTrue(LumenWaypointsApi.find(all, "home", Dimensions.OVERWORLD, false).isPresent());
        assertTrue(LumenWaypointsApi.find(all, "home", Dimensions.NETHER, false).isEmpty());
        assertTrue(LumenWaypointsApi.find(all, "nope", Dimensions.OVERWORLD, false).isEmpty());
    }

    @Test
    void reportsTheOtherDimension() {
        assertEquals(Dimensions.OVERWORLD, LumenWaypointsApi.dimensionOfOther(all, "Home", Dimensions.NETHER, false));
        assertNull(LumenWaypointsApi.dimensionOfOther(all, "Home", Dimensions.OVERWORLD, false));
        assertNull(LumenWaypointsApi.dimensionOfOther(all, "nope", Dimensions.OVERWORLD, false));
    }

    @Test
    void conversionOnlyWhenEnabled() {
        // Overworld (100, -200) seen from the Nether is (12, -25) with x8 conversion.
        var p = LumenWaypointsApi.find(all, "Home", Dimensions.NETHER, true).orElseThrow();
        assertEquals(12, p.x());
        assertEquals(-25, p.z());
        assertEquals(Dimensions.OVERWORLD, p.dimension());
        // The End never converts.
        assertTrue(LumenWaypointsApi.find(all, "Dragon", Dimensions.OVERWORLD, true).isEmpty());
    }
}
