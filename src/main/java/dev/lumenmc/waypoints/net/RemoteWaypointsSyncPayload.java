package dev.lumenmc.waypoints.net;

import dev.lumenmc.waypoints.api.remote.Remote;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

import java.util.List;

/**
 * S2C: waypoints a server pushes to a client. {@code channel} is {@code places} or {@code shared}. {@code full=true}
 * replaces everything the server previously sent on that channel; {@code full=false} adds or replaces entries by id
 * (to remove one, send a full list without it).
 */
public record RemoteWaypointsSyncPayload(int version, String channel, boolean full, List<Remote> waypoints)
        implements CustomPacketPayload {
    public static final int VERSION = 1;
    public static final String PLACES = "places";
    public static final String SHARED = "shared";

    public static final Type<RemoteWaypointsSyncPayload> TYPE =
            new Type<>(Identifier.fromNamespaceAndPath("lumenwaypoints", "sync_v1"));
    public static final StreamCodec<net.minecraft.network.RegistryFriendlyByteBuf, RemoteWaypointsSyncPayload> CODEC =
            StreamCodec.composite(
                    ByteBufCodecs.VAR_INT, RemoteWaypointsSyncPayload::version,
                    ByteBufCodecs.stringUtf8(16), RemoteWaypointsSyncPayload::channel,
                    ByteBufCodecs.BOOL, RemoteWaypointsSyncPayload::full,
                    WireCodecs.REMOTE_LIST, RemoteWaypointsSyncPayload::waypoints,
                    RemoteWaypointsSyncPayload::new);

    public static boolean validChannel(String channel) {
        return PLACES.equals(channel) || SHARED.equals(channel);
    }

    @Override
    public Type<RemoteWaypointsSyncPayload> type() {
        return TYPE;
    }
}
