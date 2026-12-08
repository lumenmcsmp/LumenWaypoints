package dev.lumenmc.waypoints.net;

import dev.lumenmc.waypoints.api.remote.Remote;
import io.netty.buffer.Unpooled;
import net.minecraft.core.RegistryAccess;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class PayloadCodecTest {
    private static final Remote R = new Remote("place-1", "Base ñandú", -123456, -60, 29999999, "minecraft:the_nether", 0xFFAA00, "⚑");

    private static <T> T roundTrip(StreamCodec<RegistryFriendlyByteBuf, T> codec, T value) {
        RegistryFriendlyByteBuf buf = new RegistryFriendlyByteBuf(Unpooled.buffer(), RegistryAccess.EMPTY);
        codec.encode(buf, value);
        T back = codec.decode(buf);
        assertEquals(0, buf.readableBytes(), "no trailing bytes");
        return back;
    }

    @Test
    void sync() {
        var p = new RemoteWaypointsSyncPayload(RemoteWaypointsSyncPayload.VERSION, "places", true, List.of(R, R));
        assertEquals(p, roundTrip(RemoteWaypointsSyncPayload.CODEC, p));
        var empty = new RemoteWaypointsSyncPayload(1, "shared", false, List.of());
        assertEquals(empty, roundTrip(RemoteWaypointsSyncPayload.CODEC, empty));
    }

    @Test
    void share() {
        var p = new ShareWaypointPayload(R, List.of("Lei", "Ana_2"));
        assertEquals(p, roundTrip(ShareWaypointPayload.CODEC, p));
    }

    @Test
    void shared() {
        var p = new SharedWaypointPayload("Lei", R);
        assertEquals(p, roundTrip(SharedWaypointPayload.CODEC, p));
    }

    @Test
    void oversizedStringsAreRejectedOnDecode() {
        var longName = new Remote("a", "x".repeat(33), 0, 0, 0, "minecraft:overworld", 0, "");
        RegistryFriendlyByteBuf buf = new RegistryFriendlyByteBuf(Unpooled.buffer(), RegistryAccess.EMPTY);
        assertThrows(RuntimeException.class, () -> ShareWaypointPayload.CODEC.encode(buf, new ShareWaypointPayload(longName, List.of("a"))));
    }

    @Test
    void channelsAndTypeIds() {
        assertTrue(RemoteWaypointsSyncPayload.validChannel("places"));
        assertTrue(RemoteWaypointsSyncPayload.validChannel("shared"));
        assertFalse(RemoteWaypointsSyncPayload.validChannel("other"));
        assertEquals("lumenwaypoints:sync_v1", RemoteWaypointsSyncPayload.TYPE.id().toString());
        assertEquals("lumenwaypoints:share_v1", ShareWaypointPayload.TYPE.id().toString());
        assertEquals("lumenwaypoints:shared_v1", SharedWaypointPayload.TYPE.id().toString());
    }
}
