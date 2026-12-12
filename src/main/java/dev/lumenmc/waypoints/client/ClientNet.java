package dev.lumenmc.waypoints.client;

import dev.lumenmc.waypoints.Tr;
import dev.lumenmc.waypoints.api.remote.Remote;
import dev.lumenmc.waypoints.data.Waypoint;
import dev.lumenmc.waypoints.data.WaypointStore;
import dev.lumenmc.waypoints.net.RemoteWaypointsSyncPayload;
import dev.lumenmc.waypoints.net.ShareWaypointPayload;
import dev.lumenmc.waypoints.net.SharedWaypointPayload;
import dev.lumenmc.waypoints.remote.PendingShares;
import dev.lumenmc.waypoints.remote.RemoteWaypoints;
import dev.lumenmc.waypoints.server.ShareLogic;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.Identifier;

import java.util.List;

/** Client side of the LumenWaypoints channel: receives pushed waypoints and shares, sends share requests. */
public final class ClientNet {
    private ClientNet() {
    }

    public static void init() {
        ClientPlayNetworking.registerGlobalReceiver(RemoteWaypointsSyncPayload.TYPE, (payload, ctx) ->
                ctx.client().execute(() -> onSync(payload)));
        ClientPlayNetworking.registerGlobalReceiver(SharedWaypointPayload.TYPE, (payload, ctx) ->
                ctx.client().execute(() -> onShared(payload)));
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> {
            RemoteWaypoints.get().clearNetwork();
            PendingShares.get().clear();
        });
    }

    /** True if the connected server runs LumenWaypoints with sharing on (so "Share with..." makes sense). */
    public static boolean canShare() {
        return ClientPlayNetworking.canSend(ShareWaypointPayload.TYPE);
    }

    private static Remote clean(Remote r) {
        return ShareLogic.sanitize(r, d -> Identifier.tryParse(d) != null);
    }

    static void onSync(RemoteWaypointsSyncPayload p) {
        if (p.version() > RemoteWaypointsSyncPayload.VERSION || !RemoteWaypointsSyncPayload.validChannel(p.channel())) return;
        List<Remote> ok = p.waypoints().stream().map(ClientNet::clean).filter(java.util.Objects::nonNull).toList();
        RemoteWaypoints.get().applySync(p.channel(), p.full(), ok);
    }

    static void onShared(SharedWaypointPayload p) {
        Remote r = clean(p.waypoint());
        Minecraft mc = Minecraft.getInstance();
        if (r == null || mc.player == null) return;
        String from = p.from().replaceAll("[^A-Za-z0-9_]", "").isEmpty() ? "?" : p.from().replaceAll("[^A-Za-z0-9_]", "");
        PendingShares.Pending pending = PendingShares.get().add(from, r);
        Component accept = Component.literal("[" + Tr.s("ui.accept") + "]").withStyle(Style.EMPTY.withColor(0x55FF55)
                .withClickEvent(new ClickEvent.RunCommand("lumenui waypoints sharedaccept " + pending.id()))
                .withHoverEvent(new HoverEvent.ShowText(Component.literal(Tr.s("ui.save_this_waypoint")))));
        Component reject = Component.literal("[" + Tr.s("ui.reject") + "]").withStyle(Style.EMPTY.withColor(0xFF5555)
                .withClickEvent(new ClickEvent.RunCommand("lumenui waypoints sharedreject " + pending.id())));
        mc.player.sendSystemMessage(Component.literal("[LumenWaypoints] ").withStyle(Style.EMPTY.withColor(0xAAAAAA))
                .append(Component.literal(Tr.s("ui.shares_with_you", from, r.name())))
                .append(Component.literal(" ")).append(accept).append(Component.literal(" ")).append(reject));
    }

    /** Sends a share request to the server (it validates and delivers it). */
    public static boolean share(Waypoint w, List<String> players) {
        Remote r = ShareLogic.forSending(w.name, w.x, w.y, w.z, w.dimension, w.color, w.icon);
        if (r == null || !canShare()) return false;
        List<String> targets = players.stream().filter(p -> p != null && p.length() <= 32).limit(8).toList();
        if (targets.isEmpty()) return false;
        ClientPlayNetworking.send(new ShareWaypointPayload(r, targets));
        return true;
    }

    /** Accepting turns the share into an ordinary local waypoint. Returns false if the share is gone. */
    public static boolean accept(String id) {
        var found = PendingShares.get().find(id);
        if (found.isEmpty()) return false;
        Remote r = found.get().waypoint();
        Waypoint w = new Waypoint(r.name(), r.x(), r.y(), r.z(), r.dimension());
        w.color = r.color();
        w.icon = r.icon().isEmpty() ? Waypoint.ICONS[0] : r.icon();
        PendingShares.get().remove(id);
        if (WaypointStore.get().isLoaded()) WaypointStore.get().addIfMissing(w);
        return true;
    }

    public static void reject(String id) {
        PendingShares.get().remove(id);
    }
}
