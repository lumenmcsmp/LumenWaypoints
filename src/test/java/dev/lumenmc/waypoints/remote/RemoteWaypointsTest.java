package dev.lumenmc.waypoints.remote;

import dev.lumenmc.waypoints.api.LumenWaypointsApi;
import dev.lumenmc.waypoints.api.remote.Remote;
import dev.lumenmc.waypoints.api.remote.RemoteWaypointSource;
import dev.lumenmc.waypoints.data.Dimensions;
import dev.lumenmc.waypoints.data.Waypoint;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class RemoteWaypointsTest {
    private static Remote r(String id, String name, String dim) {
        return new Remote(id, name, 10, 64, 20, dim, 0x55FF55, "★");
    }

    private final List<Waypoint> local = List.of(new Waypoint("Home", 100, 64, -200, Dimensions.OVERWORLD));

    @Test
    void remotesMergeAfterLocalsAndAreFlagged() {
        RemoteWaypoints store = new RemoteWaypoints();
        store.applySync("places", true, List.of(r("a", "Spawn", Dimensions.OVERWORLD), r("b", "Fortress", Dimensions.NETHER)));
        var points = LumenWaypointsApi.flyable(LumenWaypointsApi.merge(local, store.visibleAsWaypoints()), Dimensions.OVERWORLD, false);
        assertEquals(List.of("Home", "Spawn"), points.stream().map(LumenWaypointsApi.Point::name).toList());
        assertFalse(points.get(0).remote());
        assertNull(points.get(0).sourceId());
        assertTrue(points.get(1).remote());
        assertEquals("server:places", points.get(1).sourceId());
    }

    @Test
    void localNameWinsOnFind() {
        RemoteWaypoints store = new RemoteWaypoints();
        store.applySync("places", true, List.of(new Remote("a", "home", 1, 2, 3, Dimensions.OVERWORLD, 0, "")));
        var p = LumenWaypointsApi.find(LumenWaypointsApi.merge(local, store.visibleAsWaypoints()), "HOME", Dimensions.OVERWORLD, false);
        assertFalse(p.orElseThrow().remote());
        assertEquals(100, p.get().x());
    }

    @Test
    void hidingASourceOrAWaypointRemovesItFromTheApiButNotFromTheList() {
        RemoteWaypoints store = new RemoteWaypoints();
        store.applySync("places", true, List.of(r("a", "Spawn", Dimensions.OVERWORLD), r("b", "Mine", Dimensions.OVERWORLD)));
        store.setWaypointHidden("server:places", "a", true);
        assertEquals(List.of("Mine"), store.visibleAsWaypoints().stream().map(w -> w.name).toList());
        assertEquals(2, store.allAsWaypoints().size());
        assertFalse(store.allAsWaypoints().get(0).visible);
        store.setSourceHidden("server:places", true);
        assertTrue(store.visibleAsWaypoints().isEmpty());
        assertEquals(2, store.allAsWaypoints().size());
        store.setSourceHidden("server:places", false);
        store.setWaypointHidden("server:places", "a", false);
        assertEquals(2, store.visibleAsWaypoints().size());
    }

    @Test
    void preferencesArePersistedThroughTheHook() {
        int[] saves = {0};
        RemoteWaypoints store = new RemoteWaypoints(() -> saves[0]++);
        store.setSourceHidden("x", true);
        store.setSourceHidden("x", true); // no change, no save
        store.setWaypointHidden("x", "1", true);
        assertEquals(2, saves[0]);
    }

    @Test
    void syncFullReplacesAndPartialUpserts() {
        RemoteWaypoints store = new RemoteWaypoints();
        store.applySync("places", true, List.of(r("a", "A", Dimensions.OVERWORLD), r("b", "B", Dimensions.OVERWORLD)));
        store.applySync("places", false, List.of(new Remote("b", "B2", 1, 1, 1, Dimensions.OVERWORLD, 0, ""), r("c", "C", Dimensions.OVERWORLD)));
        assertEquals(List.of("A", "B2", "C"), store.entries().stream().map(e -> e.remote().name()).toList());
        store.applySync("places", true, List.of(r("z", "Z", Dimensions.OVERWORLD)));
        assertEquals(1, store.entries().size());
        store.applySync("places", true, List.of());
        assertTrue(store.isEmpty());
    }

    @Test
    void disconnectClearsNetworkButKeepsApiSources() {
        RemoteWaypoints store = new RemoteWaypoints();
        store.applySync("places", true, List.of(r("a", "A", Dimensions.OVERWORLD)));
        store.register(new RemoteWaypointSource() {
            public String id() { return "mod:camps"; }
            public String displayName() { return "Camps"; }
            public List<Remote> waypoints() { return List.of(r("c1", "Camp", Dimensions.OVERWORLD)); }
        });
        store.clearNetwork();
        assertEquals(List.of("mod:camps"), store.entries().stream().map(RemoteWaypoints.Entry::sourceId).distinct().toList());
        assertEquals("Camps", store.entries().getFirst().sourceName());
        store.unregister("mod:camps");
        assertTrue(store.isEmpty());
    }

    @Test
    void brokenSourceDoesNotBreakTheRest() {
        RemoteWaypoints store = new RemoteWaypoints();
        store.register(new RemoteWaypointSource() {
            public String id() { return "bad"; }
            public String displayName() { return "Bad"; }
            public List<Remote> waypoints() { throw new IllegalStateException("boom"); }
        });
        store.applySync("shared", true, List.of(r("a", "A", Dimensions.OVERWORLD)));
        assertEquals(1, store.entries().size());
        assertEquals(2, store.sourceInfos().size());
    }

    @Test
    void sourceIsCappedAndConvertedLikeLocals() {
        RemoteWaypoints store = new RemoteWaypoints();
        List<Remote> many = new ArrayList<>();
        for (int i = 0; i < 600; i++) many.add(r("id" + i, "N" + i, Dimensions.OVERWORLD));
        store.applySync("places", true, many);
        assertEquals(RemoteWaypoints.MAX_PER_SOURCE, store.entries().size());
        store.applySync("places", true, List.of(new Remote("o", "Over", 80, 64, -16, Dimensions.OVERWORLD, 0, "")));
        var p = LumenWaypointsApi.flyable(store.visibleAsWaypoints(), Dimensions.NETHER, true).getFirst();
        assertEquals(10, p.x());
        assertEquals(-2, p.z());
    }
}
