package dev.lumenmc.waypoints.net;

import dev.lumenmc.waypoints.api.remote.Remote;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

import java.util.List;

/** C2S: share a waypoint with these online players (by name). The server validates everything. */
public record ShareWaypointPayload(Remote waypoint, List<String> targets) implements CustomPacketPayload {
    public static final Type<ShareWaypointPayload> TYPE =
            new Type<>(Identifier.fromNamespaceAndPath("lumenwaypoints", "share_v1"));
    public static final StreamCodec<RegistryFriendlyByteBuf, ShareWaypointPayload> CODEC = StreamCodec.composite(
            WireCodecs.REMOTE, ShareWaypointPayload::waypoint,
            ByteBufCodecs.stringUtf8(32).apply(ByteBufCodecs.list(16)), ShareWaypointPayload::targets,
            ShareWaypointPayload::new);

    @Override
    public Type<ShareWaypointPayload> type() {
        return TYPE;
    }
}
