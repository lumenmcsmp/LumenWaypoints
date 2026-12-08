package dev.lumenmc.waypoints;

import dev.lumenmc.waypoints.api.ServerWaypointsApi;
import dev.lumenmc.waypoints.net.RemoteWaypointsSyncPayload;
import dev.lumenmc.waypoints.net.ShareWaypointPayload;
import dev.lumenmc.waypoints.net.SharedWaypointPayload;
import dev.lumenmc.waypoints.server.ServerConfig;
import dev.lumenmc.waypoints.server.ShareLogic;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

import java.util.ArrayList;
import java.util.List;

/**
 * Common entrypoint (runs on dedicated servers, in single player and on clients): registers the network channel and the
 * lightweight server logic. Nothing here touches client-only classes, so a dedicated server can run this jar.
 */
public class LumenWaypointsMain implements ModInitializer {
    private static final ShareLogic SHARING = new ShareLogic(
            () -> ServerConfig.get().waypointSharing, () -> ServerConfig.get().maxSharesPerHour, () -> System.nanoTime() / 1_000_000L); // monotonic: a wall clock jump must not freeze the limit

    @Override
    public void onInitialize() {
        PayloadTypeRegistry.clientboundPlay().register(RemoteWaypointsSyncPayload.TYPE, RemoteWaypointsSyncPayload.CODEC);
        PayloadTypeRegistry.clientboundPlay().register(SharedWaypointPayload.TYPE, SharedWaypointPayload.CODEC);
        PayloadTypeRegistry.serverboundPlay().register(ShareWaypointPayload.TYPE, ShareWaypointPayload.CODEC);

        ServerLifecycleEvents.SERVER_STARTING.register(server -> {
            ServerConfig.load();
            // The receiver is only registered when sharing is on, so clients see the channel as missing and hide the
            // "Share with..." button (Fabric's canSend reflects the receivers a server registered).
            if (ServerConfig.get().waypointSharing) {
                ServerPlayNetworking.registerGlobalReceiver(ShareWaypointPayload.TYPE,
                        (payload, ctx) -> ctx.server().execute(() -> handleShare(ctx.server(), ctx.player(), payload)));
            }
        });
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> SHARING.forget(handler.getPlayer().getUUID()));
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> SHARING.pruneExpired());
    }

    /** Validates a share request and delivers it to the online targets that have the mod. */
    public static void handleShare(MinecraftServer server, ServerPlayer sender, ShareWaypointPayload payload) {
        List<String> withoutMod = new ArrayList<>();
        ShareLogic.Outcome out = SHARING.process(sender.getUUID(), sender.getGameProfile().name(), payload,
                typed -> {
                    ServerPlayer target = server.getPlayerList().getPlayerByName(typed);
                    if (target == null) return null;
                    // Players without the mod cannot receive it, so they must not eat the sender's hourly budget.
                    if (!ServerPlayNetworking.canSend(target, SharedWaypointPayload.TYPE)) {
                        withoutMod.add(target.getGameProfile().name());
                        return null;
                    }
                    return target.getGameProfile().name();
                }, dim -> ServerWaypointsApi.dimensionExists(server, dim));
        if (out.result() == ShareLogic.Result.NO_TARGETS && !withoutMod.isEmpty()) {
            sender.sendSystemMessage(Component.translatableWithFallback("lumenwaypoints.server.share_no_mod",
                    "Those players do not have LumenWaypoints, so they cannot receive it."));
            return;
        }
        if (out.result() != ShareLogic.Result.OK) {
            sender.sendSystemMessage(Component.translatableWithFallback("lumenwaypoints.server.share_" + out.result().name().toLowerCase(),
                    switch (out.result()) {
                        case DISABLED -> "Waypoint sharing is turned off on this server.";
                        case INVALID -> "That waypoint cannot be shared.";
                        case NO_TARGETS -> "None of those players is online.";
                        default -> "You are sharing too many waypoints. Try again later.";
                    }));
            return;
        }
        List<String> sent = new ArrayList<>();
        for (String name : out.delivered()) {
            ServerPlayer target = server.getPlayerList().getPlayerByName(name);
            if (target != null && ServerPlayNetworking.canSend(target, SharedWaypointPayload.TYPE)) {
                ServerPlayNetworking.send(target, new SharedWaypointPayload(sender.getGameProfile().name(), out.waypoint()));
                sent.add(name);
            }
        }
        sender.sendSystemMessage(sent.isEmpty()
                ? Component.translatableWithFallback("lumenwaypoints.server.share_no_mod",
                "Those players do not have LumenWaypoints, so they cannot receive it.")
                : Component.translatableWithFallback("lumenwaypoints.server.share_sent", "Waypoint sent to %s.", String.join(", ", sent)));
    }
}
