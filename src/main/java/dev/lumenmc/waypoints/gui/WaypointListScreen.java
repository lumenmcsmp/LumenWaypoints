package dev.lumenmc.waypoints.gui;

import dev.lumenmc.waypoints.Tr;
import dev.lumenmc.waypoints.LumenWaypointsClient;
import dev.lumenmc.waypoints.api.FlightController;
import dev.lumenmc.waypoints.api.FlightControllers;
import dev.lumenmc.waypoints.api.FlyTargets;
import dev.lumenmc.waypoints.command.WaypointCommands;
import dev.lumenmc.waypoints.data.CoordParser;
import dev.lumenmc.waypoints.data.Dimensions;
import dev.lumenmc.waypoints.data.Folder;
import dev.lumenmc.waypoints.data.ModConfig;
import dev.lumenmc.waypoints.data.Waypoint;
import dev.lumenmc.waypoints.data.WaypointStore;
import dev.lumenmc.waypoints.client.ClientNet;
import dev.lumenmc.waypoints.remote.PendingShares;
import dev.lumenmc.waypoints.remote.RemoteWaypoints;
import dev.lumenmc.waypoints.render.WaypointRenderer;
import dev.lumenmc.waypoints.share.ChatShare;
import dev.lumenmc.ui.dialog.ChoiceDialog;
import dev.lumenmc.ui.dialog.ConfirmDialog;
import dev.lumenmc.ui.screen.ListScreen;
import dev.lumenmc.ui.widget.Dropdown;
import dev.lumenmc.ui.widget.ListView;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.world.item.ItemStack;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;

/** Main screen: searchable, sortable, folder-filtered waypoint list. A LumenUI {@link ListScreen}. */
public final class WaypointListScreen {
    private WaypointListScreen() {
    }

    private static final String[] SORT_NAMES = {"NAME", "DISTANCE", "DATE"};
    private static final String[] DIMS = {"here", Dimensions.OVERWORLD, Dimensions.NETHER, Dimensions.END, "all"};

    public static ListScreen<Waypoint> create() {
        int sortStart = 0;
        for (int i = 0; i < SORT_NAMES.length; i++) if (SORT_NAMES[i].equals(ModConfig.get().listSort)) sortStart = i;

        ListScreen.Builder<Waypoint> b = ListScreen.builder(Component.literal(Tr.s("ui.waypoints")),
                WaypointListScreen::allWaypoints, w -> w.id, w -> w.name);
        b.title(WaypointListScreen::title).subtitle(WaypointListScreen::subtitle)
                .icon(WaypointRenderer::stackFor)
                .rowHeight(22)
                .sort(Component.literal(Tr.s("ui.name_a_z")), Comparator.comparing((Waypoint w) -> w.name.toLowerCase()))
                .sort(Component.literal(Tr.s("ui.nearest_first")), Comparator.comparingDouble(WaypointListScreen::distanceTo))
                .sort(Component.literal(Tr.s("ui.newest_first")), Comparator.comparingLong((Waypoint w) -> w.createdAt).reversed())
                .sortState(sortStart, i -> {
                    ModConfig.get().listSort = SORT_NAMES[i];
                    ModConfig.save();
                })
                .filter(Component.literal(Tr.s("ui.dimension")), WaypointListScreen::dimensionChoices)
                .filter(Component.literal(Tr.s("ui.folder")), WaypointListScreen::folderChoices)
                .groupBy(WaypointListScreen::groupOf, WaypointListScreen::groupLabel,
                        Comparator.comparingInt(WaypointListScreen::groupIndex))
                .collapsed(ModConfig.get().collapsedFolders, ids -> {
                    ModConfig.get().collapsedFolders.clear();
                    ModConfig.get().collapsedFolders.addAll(ids);
                    ModConfig.save();
                })
                .action(new ListView.RowAction<>(
                        w -> Component.literal(Tr.s(flightActive() ? "ui.stop" : "ui.fly")), 34,
                        w -> FlightControllers.get().isPresent() && w.dimension.equals(currentDimension()),
                        w -> FlightControllers.get().ifPresent(fc -> {
                            if (fc.isActive()) {
                                fc.stop();
                            } else {
                                fc.flyTo(w.name, w.x, w.z);
                                minecraft().execute(() -> minecraft().setScreenAndShow(null));
                            }
                        })))
                .action(new ListView.RowAction<>(w -> Component.literal(w.visible ? Tr.s("ui.hide") : Tr.s("ui.show")), 36, w -> true, w -> {
                    setVisible(w, !w.visible);
                    WaypointStore.get().save();
                }))
                .action(new ListView.RowAction<>(w -> Component.literal(Tr.s("ui.edit")), 32, w -> !w.remote, w -> minecraft().setScreenAndShow(
                        new WaypointEditScreen(minecraft().gui.screen(), w, false))))
                .action(new ListView.RowAction<>(w -> Component.literal(Tr.s("ui.share")), 38, w -> !w.remote, w -> {
                    ChatShare.send(w, null);
                    minecraft().setScreenAndShow(null);
                }))
                .action(new ListView.RowAction<>(w -> Component.literal(Tr.s("ui.delete")), 44, w -> !w.remote, w -> ConfirmDialog.open(minecraft().gui.screen(), Tr.s("ui.delete_waypoint"),
                        Tr.s("ui.delete_waypoint_confirm", w.name), Tr.s("ui.delete"), true, () -> WaypointStore.get().remove(w))))
                .groupAction(new ListView.GroupAction<>(members -> Component.literal(
                        members.stream().anyMatch(w -> w.visible) ? Tr.s("ui.hide_all") : Tr.s("ui.show_all")), 60, (id, members) -> {
                    boolean anyVisible = members.stream().anyMatch(w -> w.visible);
                    for (Waypoint w : members) setVisible(w, !anyVisible);
                    WaypointStore.get().save();
                }))
                .bulk(Component.literal(Tr.s("ui.move")), WaypointListScreen::moveTo)
                .extra(Component.literal(Tr.s("ui.add_here")), () -> minecraft().setScreenAndShow(
                        new WaypointEditScreen(minecraft().gui.screen(), LumenWaypointsClient.createHere(Tr.s("ui.waypoint")), true)))
                .extra(Component.literal(Tr.s("ui.add_at_coords")), WaypointListScreen::atCoords)
                .extra(Component.literal(Tr.s("ui.folders")), () -> minecraft().setScreenAndShow(
                        FolderManagerScreen.create(minecraft().gui.screen())))
                .extra(Component.literal(Tr.s("ui.options")), () -> minecraft().setScreenAndShow(
                        OptionsScreen.create(minecraft().gui.screen())))
                .extra(Component.literal(Tr.s("ui.export_shown")), WaypointListScreen::export)
                .extra(Component.literal(Tr.s("ui.import_files")), WaypointListScreen::importAll)
                .extra(Component.literal(Tr.s("ui.show_shown")), () -> setAllVisible(true))
                .extra(Component.literal(Tr.s("ui.hide_shown")), () -> setAllVisible(false));
        Optional<FlightController> flight = FlightControllers.get();
        if (flight.isPresent()) {
            FlightController fc = flight.get();
            b.extra(Component.literal(Tr.s("ui.fly_to")), () -> openFlyMenu(fc));
            b.extra(Component.literal(Tr.s("ui.stop_flying")), fc::stop);
        }
        if (!RemoteWaypoints.get().isEmpty() || !PendingShares.get().all().isEmpty() || ClientNet.canShare()) {
            b.extra(Component.literal(Tr.s("ui.server")), () -> minecraft().setScreenAndShow(
                    ServerScreen.create(minecraft().gui.screen())));
        }
        b.emptyText(Component.literal(Tr.s("ui.no_waypoints_here_use_add_here_add_at_coords_or_")));
        return b.extrasPerRow(4).build(null);
    }

    /** The player's own waypoints followed by the remote ones (hidden remotes included, flagged not visible). */
    private static List<Waypoint> allWaypoints() {
        List<Waypoint> out = new ArrayList<>(WaypointStore.get().waypoints());
        out.addAll(RemoteWaypoints.get().allAsWaypoints());
        return out;
    }

    /** Shows or hides a waypoint; for a remote one it is the player's local preference for that single waypoint. */
    private static void setVisible(Waypoint w, boolean visible) {
        if (w.remote) {
            RemoteWaypoints.get().setWaypointHidden(w.sourceId, w.remoteId, !visible);
            w.visible = visible;
        } else {
            w.visible = visible;
        }
    }

    private static boolean flightActive() {
        return FlightControllers.get().map(FlightController::isActive).orElse(false);
    }

    private static Minecraft minecraft() {
        return Minecraft.getInstance();
    }

    @SuppressWarnings("unchecked")
    private static List<Waypoint> shown() {
        return minecraft().gui.screen() instanceof ListScreen<?> s ? (List<Waypoint>) s.shownItems() : List.of();
    }

    private static String currentDimension() {
        Minecraft mc = minecraft();
        return mc.level != null ? mc.level.dimension().identifier().toString() : "";
    }

    // ---- rows ------------------------------------------------------------------------------------------------

    private static Component title(Waypoint w) {
        boolean hasItem = !WaypointRenderer.stackFor(w).isEmpty();
        MutableComponent text = Component.literal(hasItem ? w.name : w.icon + " " + w.name).withColor(0xFF000000 | w.color);
        if (w.remote) text.append(Component.literal(" [" + Tr.s("ui.server_tag") + "]").withColor(0xFF55AAFF));
        if (!w.visible) text.append(Component.literal(" ×").withColor(0xFF888888));
        return text;
    }

    private static Component subtitle(Waypoint w) {
        String where = w.x + ", " + w.y + ", " + w.z;
        if (!w.dimension.equals(currentDimension())) where += "  [" + Dimensions.shortName(w.dimension) + "]";
        double d = distanceTo(w);
        return Component.literal(where + (d == Double.MAX_VALUE ? "" : "  " + Math.round(d) + "m"));
    }

    /** Horizontal distance from the player, converting between Overworld and Nether; far away if not comparable. */
    private static double distanceTo(Waypoint w) {
        Minecraft mc = minecraft();
        var player = mc.player;
        if (player == null || mc.level == null) return Double.MAX_VALUE;
        int[] xz = Dimensions.project(w, currentDimension(), ModConfig.get().convertDimensions);
        if (xz == null) return Double.MAX_VALUE;
        double dx = xz[0] + 0.5 - player.getX();
        double dz = xz[1] + 0.5 - player.getZ();
        return Math.sqrt(dx * dx + dz * dz);
    }

    // ---- groups (folders) ---------------------------------------------------------------------------------------

    private static String groupOf(Waypoint w) {
        if (w.remote) return "remote:" + w.sourceId;
        Folder f = WaypointStore.get().folder(w.folderId);
        return f != null && w.dimension.equals(f.dimension) ? f.id : "";
    }

    private static int groupIndex(String id) {
        if (id.isEmpty()) return Integer.MAX_VALUE;
        if (id.startsWith("remote:")) return Integer.MAX_VALUE - 2;
        List<Folder> folders = WaypointStore.get().folders();
        for (int i = 0; i < folders.size(); i++) if (folders.get(i).id.equals(id)) return i;
        return Integer.MAX_VALUE - 1;
    }

    private static Component groupLabel(String id) {
        if (id.startsWith("remote:")) {
            return Component.literal(Tr.s("ui.server_group", ServerScreen.sourceName(id.substring("remote:".length()), null)))
                    .withColor(0xFF55AAFF);
        }
        Folder f = WaypointStore.get().folder(id);
        if (id.isEmpty() || f == null) return Component.literal(Tr.s("ui.no_folder"));
        String name = f.dimension.equals(currentDimension()) ? f.name : f.name + " [" + Dimensions.shortName(f.dimension) + "]";
        MutableComponent text = Component.literal(name);
        return f.color != 0 ? text.withColor(0xFF000000 | f.color) : text;
    }

    // ---- filters -------------------------------------------------------------------------------------------------

    private static boolean inDimension(Waypoint w, String dim) {
        return switch (dim) {
            case "all" -> true;
            case "here" -> Dimensions.project(w, currentDimension(), ModConfig.get().convertDimensions) != null;
            default -> w.dimension.equals(dim);
        };
    }

    private static List<ListScreen.FilterChoice<Waypoint>> dimensionChoices() {
        List<ListScreen.FilterChoice<Waypoint>> out = new ArrayList<>();
        for (String d : DIMS) {
            out.add(new ListScreen.FilterChoice<>(Component.literal(DimensionChoice.label(d)), w -> inDimension(w, d)));
        }
        return out;
    }

    private static List<ListScreen.FilterChoice<Waypoint>> folderChoices() {
        List<ListScreen.FilterChoice<Waypoint>> out = new ArrayList<>();
        out.add(new ListScreen.FilterChoice<>(Component.literal(Tr.s("ui.all_folders")), w -> true));
        out.add(new ListScreen.FilterChoice<>(Component.literal(Tr.s("ui.no_folder")), w -> w.folderId == null));
        for (Folder f : WaypointStore.get().folders()) {
            String name = f.dimension.equals(currentDimension()) ? f.name : f.name + " [" + Dimensions.shortName(f.dimension) + "]";
            out.add(new ListScreen.FilterChoice<>(Component.literal(name), w -> f.id.equals(w.folderId)));
        }
        return out;
    }

    // ---- footer buttons --------------------------------------------------------------------------------------------

    private static void atCoords() {
        Minecraft mc = minecraft();
        Waypoint w = LumenWaypointsClient.createHere(Tr.s("ui.waypoint"));
        // Start from the clipboard if it holds coordinates (e.g. F3+C), otherwise from the player's position.
        CoordParser.Result r = CoordParser.parse(mc.keyboardHandler.getClipboard());
        if (r != null) {
            w.x = r.x();
            w.y = r.y();
            w.z = r.z();
            if (r.dimension() != null) w.dimension = r.dimension();
        }
        mc.setScreenAndShow(new WaypointEditScreen(mc.gui.screen(), w, true));
    }

    /** Shows or hides everything the current filters match (search, folder, dimension). */
    private static void setAllVisible(boolean visible) {
        for (Waypoint w : shown()) setVisible(w, visible);
        WaypointStore.get().save();
        if (minecraft().gui.screen() instanceof ListScreen<?> s) s.refresh();
    }

    /** Moves the ticked waypoints into a folder; only folders of their dimension are offered. */
    private static void moveTo(List<Waypoint> allPicked) {
        Minecraft mc = minecraft();
        List<Waypoint> picked = allPicked.stream().filter(w -> !w.remote).toList();
        if (picked.isEmpty()) return;
        var dims = picked.stream().map(w -> w.dimension).distinct().toList();
        List<ChoiceDialog.Choice<String>> choices = new ArrayList<>();
        choices.add(new ChoiceDialog.Choice<>(Component.literal(Tr.s("ui.no_folder")), ""));
        if (dims.size() == 1) {
            for (Folder f : WaypointStore.get().foldersIn(dims.get(0))) {
                choices.add(new ChoiceDialog.Choice<>(Component.literal(f.name), f.id));
            }
        } else {
            message(Tr.s("ui.the_selected_waypoints_are_in_different_dimensio"));
        }
        mc.setScreenAndShow(new ChoiceDialog<>(mc.gui.screen(), Component.literal(Tr.s("ui.move_to_folder")),
                Component.literal(Tr.s(picked.size() == 1 ? "ui.move_to_one" : "ui.move_to_many", picked.size())), choices,
                id -> WaypointStore.get().setFolder(picked, id.isEmpty() ? null : WaypointStore.get().folder(id))));
    }

    /** Dropdown of this dimension's waypoints, nearest first; picking one closes the screen and starts the flight. */
    private static void openFlyMenu(FlightController controller) {
        Minecraft mc = minecraft();
        var player = mc.player;
        var targets = FlyTargets.of(WaypointStore.get().waypoints(), currentDimension(),
                player == null ? 0 : player.getX(), player == null ? 0 : player.getZ());
        if (targets.isEmpty()) {
            message(Tr.s("ui.no_waypoints_in_this_dimension_to_fly_to"));
            return;
        }
        List<Dropdown.Option<FlyTargets.Target>> options = new ArrayList<>();
        for (FlyTargets.Target t : targets) {
            options.add(new Dropdown.Option<>(Component.literal(t.name() + "  " + Math.round(t.distance()) + "m"), t));
        }
        Screen from = mc.gui.screen();
        mc.setScreenAndShow(new Dropdown<>(from, mc.getWindow().getGuiScaledWidth() / 2 - 115,
                mc.getWindow().getGuiScaledHeight() - 66, 230, 20, options, null, t -> {
            controller.flyTo(t.name(), t.x(), t.z());
            mc.execute(() -> mc.setScreenAndShow(null));
        }));
    }

    private static void export() {
        List<Waypoint> shown = shown().stream().filter(w -> !w.remote).toList();
        String file = "lumenwaypoints-" + LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss")) + ".json";
        Path target = WaypointCommands.exportDir().resolve(file);
        try {
            WaypointStore.get().export(shown, target);
            message(Tr.s("ui.exported_to", shown.size(), target));
        } catch (IOException e) {
            message(Tr.s("ui.export_failed", e.getMessage()));
        }
    }

    /** Imports every .json file dropped in config/lumenwaypoints/import/, then moves it to imported/. */
    private static void importAll() {
        Path dir = WaypointCommands.importDir();
        int total = 0;
        try {
            Files.createDirectories(dir);
            Path done = dir.resolve("imported");
            Files.createDirectories(done);
            try (Stream<Path> files = Files.list(dir)) {
                for (Path p : files.filter(f -> f.toString().endsWith(".json")).toList()) {
                    total += WaypointStore.get().importFrom(p);
                    Files.move(p, done.resolve(p.getFileName()), java.nio.file.StandardCopyOption.REPLACE_EXISTING);
                }
            }
            message(Tr.s("ui.imported_from", total, dir));
        } catch (IOException | RuntimeException e) {
            message(Tr.s("ui.import_failed", e.getMessage()));
        }
        if (minecraft().gui.screen() instanceof ListScreen<?> s) s.refresh();
    }

    private static void message(String text) {
        minecraft().player.sendSystemMessage(Component.literal("[LumenWaypoints] " + text));
    }
}
