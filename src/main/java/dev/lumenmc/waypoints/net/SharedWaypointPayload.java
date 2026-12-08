package dev.lumenmc.waypoints.net;

import dev.lumenmc.waypoints.api.remote.Remote;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/** S2C: another player shared a waypoint with you; {@code from} is the sender's real name (set by the server). */
public record SharedWaypointPayload(String from, Remote waypoint) implements CustomPacketPayload {
    public static final Type<SharedWaypointPayload> TYPE =
            new Type<>(Identifier.fromNamespaceAndPath("lumenwaypoints", "shared_v1"));
    public static final StreamCodec<RegistryFriendlyByteBuf, SharedWaypointPayload> CODEC = StreamCodec.composite(
            ByteBufCodecs.stringUtf8(32), SharedWaypointPayload::from,
            WireCodecs.REMOTE, SharedWaypointPayload::waypoint,
            SharedWaypointPayload::new);

    @Override
    public Type<SharedWaypointPayload> type() {
        return TYPE;
    }
}
