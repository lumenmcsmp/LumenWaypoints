package dev.lumenmc.waypoints.gui;

import dev.lumenmc.ui.screen.ListScreen;
import dev.lumenmc.ui.widget.ListView;
import dev.lumenmc.waypoints.Tr;
import dev.lumenmc.waypoints.client.ClientNet;
import dev.lumenmc.waypoints.remote.PendingShares;
import dev.lumenmc.waypoints.remote.RemoteWaypoints;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * The "Server" tab: remote waypoint sources (one toggle each) and the waypoints other players shared with you that wait
 * for Accept or Reject. A LumenUI {@link ListScreen} with two groups.
 */
public final class ServerScreen {
    private ServerScreen() {
    }

    /** One row: a source ({@code kind "source"}) or a pending share ({@code "pending"}). */
    private record Row(String kind, String id, String title, String subtitle, boolean hidden) {
        String key() {
            return kind + ":" + id;
        }
    }

    /** Readable name of a source id; network sources are translated, API sources bring their own name. */
    public static String sourceName(String sourceId, @Nullable String given) {
        return switch (sourceId) {
            case "server:places" -> Tr.s("ui.source_places");
            case "server:shared" -> Tr.s("ui.source_shared");
            default -> given != null ? given : sourceId;
        };
    }

    private static List<Row> rows() {
        List<Row> out = new ArrayList<>();
        for (RemoteWaypoints.SourceInfo s : RemoteWaypoints.get().sourceInfos()) {
            out.add(new Row("source", s.id(), sourceName(s.id(), s.name()), Tr.s("ui.n_waypoints", s.count()), s.hidden()));
        }
        for (PendingShares.Pending p : PendingShares.get().all()) {
            var w = p.waypoint();
            out.add(new Row("pending", p.id(), w.name(), Tr.s("ui.from_player", p.from()) + "  " + w.x() + ", " + w.y() + ", "
                    + w.z() + "  [" + w.dimension().replaceFirst("^minecraft:", "") + "]", false));
        }
        return out;
    }

    public static Screen create(Screen parent) {
        ListScreen.Builder<Row> b = ListScreen.builder(Component.literal(Tr.s("ui.server")), ServerScreen::rows, Row::key, Row::title);
        b.title(r -> Component.literal(r.title() + (r.hidden() ? " ×" : "")).withColor(r.hidden() ? 0xFF888888 : 0xFF55AAFF))
                .subtitle(r -> Component.literal(r.subtitle()))
                .sort(Component.literal(Tr.s("ui.name_a_z")), Comparator.comparing((Row r) -> r.title().toLowerCase()))
                .groupBy(Row::kind, k -> Component.literal(Tr.s(k.equals("source") ? "ui.sources" : "ui.received")),
                        Comparator.comparing((String k) -> k.equals("source") ? 0 : 1))
                .action(new ListView.RowAction<>(r -> Component.literal(Tr.s(r.hidden() ? "ui.show" : "ui.hide")), 36,
                        r -> r.kind().equals("source"), r -> {
                    RemoteWaypoints.get().setSourceHidden(r.id(), !r.hidden());
                    refresh();
                }))
                .action(new ListView.RowAction<>(r -> Component.literal(Tr.s("ui.accept")), 48,
                        r -> r.kind().equals("pending"), r -> {
                    ClientNet.accept(r.id());
                    refresh();
                }))
                .action(new ListView.RowAction<>(r -> Component.literal(Tr.s("ui.reject")), 48,
                        r -> r.kind().equals("pending"), r -> {
                    ClientNet.reject(r.id());
                    refresh();
                }))
                .emptyText(Component.literal(Tr.s("ui.server_empty")));
        return b.build(parent);
    }

    private static void refresh() {
        if (Minecraft.getInstance().gui.screen() instanceof ListScreen<?> s) s.refresh();
    }
}
