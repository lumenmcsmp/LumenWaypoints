package dev.lumenmc.waypoints;

import dev.lumenmc.waypoints.api.ServerWaypointsApi;
import dev.lumenmc.waypoints.api.remote.Remote;
import dev.lumenmc.waypoints.data.Waypoint;
import dev.lumenmc.waypoints.net.RemoteWaypointsSyncPayload;
import dev.lumenmc.waypoints.net.ShareWaypointPayload;
import dev.lumenmc.waypoints.net.SharedWaypointPayload;
import dev.lumenmc.waypoints.server.ServerConfig;
import dev.lumenmc.waypoints.server.ShareLogic;
import dev.lumenmc.waypoints.share.ShareText;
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
import java.util.function.Consumer;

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

    /** Validates a share request and delivers it to the online targets, with or without the mod. */
    public static void handleShare(MinecraftServer server, ServerPlayer sender, ShareWaypointPayload payload) {
        ShareLogic.Outcome out = SHARING.process(sender.getUUID(), sender.getGameProfile().name(), payload,
                typed -> {
                    ServerPlayer target = server.getPlayerList().getPlayerByName(typed);
                    return target == null ? null : target.getGameProfile().name();
                }, dim -> ServerWaypointsApi.dimensionExists(server, dim));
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
            if (target == null) continue;
            deliver(sender.getGameProfile().name(), out.waypoint(), ServerPlayNetworking.canSend(target, SharedWaypointPayload.TYPE),
                    payloadOut -> ServerPlayNetworking.send(target, payloadOut), target::sendSystemMessage);
            sent.add(name);
        }
        sender.sendSystemMessage(Component.translatableWithFallback("lumenwaypoints.server.share_sent", "Waypoint sent to %s.", String.join(", ", sent)));
    }

    /** Players with the mod get the payload (Accept/Reject); the rest get the readable line as a chat message. */
    static void deliver(String from, Remote waypoint, boolean hasMod, Consumer<SharedWaypointPayload> payload, Consumer<Component> chat) {
        if (hasMod) {
            payload.accept(new SharedWaypointPayload(from, waypoint));
            return;
        }
        Waypoint w = new Waypoint(waypoint.name(), waypoint.x(), waypoint.y(), waypoint.z(), waypoint.dimension());
        w.icon = waypoint.icon();
        String line = ShareText.encode(w);
        if (line != null) chat.accept(Component.literal(from + ": " + line));
    }
}
