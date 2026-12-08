package dev.lumenmc.waypoints.server;

import dev.lumenmc.waypoints.api.remote.Remote;
import dev.lumenmc.waypoints.net.ShareWaypointPayload;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;

import static org.junit.jupiter.api.Assertions.*;

class ShareLogicTest {
    private final AtomicLong now = new AtomicLong(1_000_000);
    private boolean enabled = true;
    private int max = 3;
    private final ShareLogic logic = new ShareLogic(() -> enabled, () -> max, now::get);
    private final UUID me = UUID.randomUUID();
    private final Map<String, String> online = Map.of("ana", "Ana", "bob", "Bob", "lei", "Lei", "cy", "Cy");

    private static Remote wp(String name, int x, int y, int z, String dim) {
        return new Remote("share", name, x, y, z, dim, 0xFF0000, "●");
    }

    private ShareLogic.Outcome share(Remote w, String... targets) {
        return logic.process(me, "Lei", new ShareWaypointPayload(w, List.of(targets)),
                t -> online.get(t.toLowerCase()), d -> d.equals("minecraft:overworld") || d.equals("minecraft:the_nether"));
    }

    private final Remote good = wp("Base", 100, 64, -200, "minecraft:overworld");

    @Test
    void validShareDeliversWithAFreshId() {
        var o = share(good, "ana", "BOB");
        assertEquals(ShareLogic.Result.OK, o.result());
        assertEquals(List.of("Ana", "Bob"), o.delivered());
        assertNotEquals("share", o.waypoint().id());
        assertEquals("Base", o.waypoint().name());
    }

    @Test
    void rejectsBadWaypoints() {
        assertEquals(ShareLogic.Result.INVALID, share(wp("x".repeat(33), 0, 0, 0, "minecraft:overworld"), "ana").result());
        assertEquals(ShareLogic.Result.INVALID, share(wp("   ", 0, 0, 0, "minecraft:overworld"), "ana").result());
        assertEquals(ShareLogic.Result.INVALID, share(wp("bad\nname", 0, 0, 0, "minecraft:overworld"), "ana").result());
        assertEquals(ShareLogic.Result.INVALID, share(wp("A", 30_000_001, 0, 0, "minecraft:overworld"), "ana").result());
        assertEquals(ShareLogic.Result.INVALID, share(wp("A", 0, 0, -30_000_001, "minecraft:overworld"), "ana").result());
        assertEquals(ShareLogic.Result.INVALID, share(wp("A", 0, 0, 0, "minecraft:nope"), "ana").result());
        assertEquals(ShareLogic.Result.INVALID, share(wp("A", 0, 0, 0, "Not A Dim!"), "ana").result());
        assertEquals(ShareLogic.Result.OK, share(wp("A", 30_000_000, 0, -30_000_000, "minecraft:the_nether"), "ana").result());
    }

    @Test
    void onlyConnectedPlayersAndNotYourself() {
        var o = share(good, "ghost", "lei");
        assertEquals(ShareLogic.Result.NO_TARGETS, o.result());
        assertEquals(List.of("ghost", "lei"), o.missing());
        var mixed = share(good, "ghost", "ana", "ANA");
        assertEquals(ShareLogic.Result.OK, mixed.result());
        assertEquals(List.of("Ana"), mixed.delivered());
        assertEquals(ShareLogic.Result.INVALID, share(good).result());
        assertEquals(ShareLogic.Result.INVALID,
                share(good, "1", "2", "3", "4", "5", "6", "7", "8", "9").result());
    }

    @Test
    void rateLimitPerHourCountsEachDelivery() {
        assertEquals(ShareLogic.Result.OK, share(good, "ana", "bob").result());   // 2 of 3
        assertEquals(ShareLogic.Result.RATE_LIMITED, share(good, "ana", "bob").result()); // would be 4
        assertEquals(ShareLogic.Result.OK, share(good, "cy").result());            // 3 of 3
        assertEquals(ShareLogic.Result.RATE_LIMITED, share(good, "ana").result());
        now.addAndGet(3_599_000);
        assertEquals(ShareLogic.Result.RATE_LIMITED, share(good, "ana").result());
        now.addAndGet(2_000); // all entries are older than an hour now
        assertEquals(ShareLogic.Result.OK, share(good, "ana", "bob", "cy").result());
        logic.forget(me); // a disconnect must not reset the limit
        assertEquals(ShareLogic.Result.RATE_LIMITED, share(good, "ana").result());
        now.addAndGet(3_600_000);
        logic.forget(me);
        assertEquals(ShareLogic.Result.OK, share(good, "ana").result());
    }

    @Test
    void invalidRequestsDoNotConsumeTheLimit() {
        for (int i = 0; i < 10; i++) share(wp("", 0, 0, 0, "minecraft:overworld"), "ana");
        for (int i = 0; i < 10; i++) share(good, "ghost");
        assertEquals(ShareLogic.Result.OK, share(good, "ana", "bob", "cy").result());
    }

    @Test
    void sharingCanBeTurnedOff() {
        enabled = false;
        assertEquals(ShareLogic.Result.DISABLED, share(good, "ana").result());
    }

    @Test
    void sanitizeCleansColorAndTrimsName() {
        Remote c = ShareLogic.sanitize(new Remote("a-1", "  Hola  ", 1, 2, 3, "minecraft:overworld", 0xFF123456, "★"), d -> true);
        assertEquals("Hola", c.name());
        assertEquals(0x123456, c.color());
        assertNull(ShareLogic.sanitize(new Remote("bad id!", "A", 0, 0, 0, "minecraft:overworld", 0, ""), d -> true));
        assertNull(ShareLogic.sanitize(new Remote("a", "A", 0, 5000, 0, "minecraft:overworld", 0, ""), d -> true));
        assertNull(ShareLogic.sanitize(new Remote("a", "A", 0, 0, 0, "minecraft:overworld", 0, "toolong"), d -> true));
        assertNull(ShareLogic.sanitize(null, d -> true));
    }
}
