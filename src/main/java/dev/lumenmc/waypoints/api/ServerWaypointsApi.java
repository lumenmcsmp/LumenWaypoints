package dev.lumenmc.waypoints.api;

import dev.lumenmc.waypoints.api.remote.Remote;
import dev.lumenmc.waypoints.net.RemoteWaypointsSyncPayload;
import dev.lumenmc.waypoints.server.ServerConfig;
import dev.lumenmc.waypoints.server.ShareLogic;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.server.level.ServerPlayer;

import java.util.ArrayList;
import java.util.List;

/**
 * Server-side API for other mods (for example SlayCraft pushing its Places): send waypoints to a player's client, where
 * they show up as read-only "server" waypoints the player can hide. Call from the server thread. A client without
 * LumenWaypoints (or an older one) is simply skipped.
 */
public final class ServerWaypointsApi {
    private ServerWaypointsApi() {
    }

    /**
     * Replaces everything this server previously pushed to the player on {@code channel} with {@code waypoints}
     * (an empty list clears it). Invalid entries (see {@link ShareLogic#sanitize}) are dropped; at most 512 are sent.
     *
     * @param channel {@code "places"} (server places; needs {@code placesAsWaypoints=true}) or {@code "shared"}
     * @return true if a packet was sent; false if the channel is unknown, disabled in the server config, or the player's
     *         client does not have LumenWaypoints
     */
    public static boolean push(ServerPlayer player, String channel, List<Remote> waypoints) {
        return send(player, channel, true, waypoints);
    }

    /** Like {@link #push} but only adds or replaces the given entries (by {@link Remote#id()}); nothing is removed. */
    public static boolean pushUpdate(ServerPlayer player, String channel, List<Remote> waypoints) {
        return send(player, channel, false, waypoints);
    }

    /** True if this player's client can receive pushed waypoints. */
    public static boolean canPush(ServerPlayer player) {
        return ServerPlayNetworking.canSend(player, RemoteWaypointsSyncPayload.TYPE);
    }

    private static boolean send(ServerPlayer player, String channel, boolean full, List<Remote> waypoints) {
        if (!RemoteWaypointsSyncPayload.validChannel(channel)) return false;
        if (RemoteWaypointsSyncPayload.PLACES.equals(channel) && !ServerConfig.get().placesAsWaypoints) return false;
        if (waypoints == null || !canPush(player)) return false;
        var server = player.level().getServer();
        List<Remote> clean = new ArrayList<>();
        for (Remote r : waypoints) {
            if (clean.size() >= 512) break;
            Remote c = ShareLogic.sanitize(r, d -> dimensionExists(server, d));
            if (c != null) clean.add(c);
        }
        ServerPlayNetworking.send(player, new RemoteWaypointsSyncPayload(RemoteWaypointsSyncPayload.VERSION, channel, full, clean));
        return true;
    }

    public static boolean dimensionExists(net.minecraft.server.MinecraftServer server, String dimension) {
        var id = net.minecraft.resources.Identifier.tryParse(dimension);
        return id != null && server.getLevel(net.minecraft.resources.ResourceKey.create(
                net.minecraft.core.registries.Registries.DIMENSION, id)) != null;
    }
}
