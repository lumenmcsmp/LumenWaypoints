package dev.lumenmc.waypoints.gui;

import dev.lumenmc.waypoints.Tr;
import dev.lumenmc.waypoints.data.Dimensions;
import dev.lumenmc.waypoints.data.Folder;
import dev.lumenmc.waypoints.data.Waypoint;
import dev.lumenmc.waypoints.data.WaypointStore;
import dev.lumenmc.ui.dialog.ConfirmDialog;
import dev.lumenmc.ui.dialog.TextPrompt;
import dev.lumenmc.ui.screen.ListScreen;
import dev.lumenmc.ui.widget.Dropdown;
import dev.lumenmc.ui.widget.ListView;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;

import java.util.ArrayList;
import java.util.List;

/** Create, rename, recolour, reorder, hide/show and delete folders. Every folder belongs to one dimension. */
public final class FolderManagerScreen {
    static final String[] COLOR_NAMES = {Tr.s("ui.red"), Tr.s("ui.orange"), Tr.s("ui.yellow"), Tr.s("ui.green"), Tr.s("ui.cyan"), Tr.s("ui.blue"), Tr.s("ui.magenta"), Tr.s("ui.white")};
    private static final String[] DIMS = {"here", Dimensions.OVERWORLD, Dimensions.NETHER, Dimensions.END, "all"};

    private FolderManagerScreen() {
    }

    private static Minecraft mc() {
        return Minecraft.getInstance();
    }

    private static String currentDimension() {
        return mc().level != null ? mc().level.dimension().identifier().toString() : Dimensions.OVERWORLD;
    }

    @SuppressWarnings("unchecked")
    private static List<Folder> shown() {
        return mc().gui.screen() instanceof ListScreen<?> s ? (List<Folder>) s.shownItems() : List.of();
    }

    private static List<Waypoint> members(Folder f) {
        return WaypointStore.get().waypoints().stream().filter(w -> f.id.equals(w.folderId)).toList();
    }

    /** Folder list; the waypoint list under it re-reads its folder choices when it is shown again. */
    public static ListScreen<Folder> create(Screen parent) {
        ListScreen.Builder<Folder> b = ListScreen.builder(Component.literal(Tr.s("ui.folders")),
                () -> List.copyOf(WaypointStore.get().folders()), f -> f.id, f -> f.name);
        b.emptyText(Component.literal(Tr.s("ui.no_folders_here_press_new_folder")));
        b.title(f -> {
            MutableComponent t = Component.literal(f.name);
            return f.color != 0 ? t.withColor(0xFF000000 | f.color) : t;
        }).subtitle(f -> Component.literal(Tr.s(members(f).size() == 1 ? "ui.folder_sub_one" : "ui.folder_sub_many", members(f).size(), Dimensions.shortName(f.dimension))))
                .filter(Component.literal(Tr.s("ui.dimension")), () -> {
                    List<ListScreen.FilterChoice<Folder>> out = new ArrayList<>();
                    for (String d : DIMS) {
                        out.add(new ListScreen.FilterChoice<>(Component.literal(DimensionChoice.label(d)), f -> switch (d) {
                            case "all" -> true;
                            case "here" -> f.dimension.equals(currentDimension());
                            default -> f.dimension.equals(d);
                        }));
                    }
                    return out;
                })
                .action(ListView.RowAction.of("↑", 20, f -> WaypointStore.get().moveFolder(f, -1, shown())))
                .action(ListView.RowAction.of("↓", 20, f -> WaypointStore.get().moveFolder(f, 1, shown())))
                .action(ListView.RowAction.of(Tr.s("ui.rename"), 44, f -> mc().setScreenAndShow(new TextPrompt(mc().gui.screen(),
                        Component.literal(Tr.s("ui.folder_name")), f.name, 32, s -> true, name -> WaypointStore.get().renameFolder(f, name)))))
                .action(ListView.RowAction.of(Tr.s("ui.color"), 34, f -> mc().setScreenAndShow(new Dropdown<>(mc().gui.screen(),
                        mc().getWindow().getGuiScaledWidth() / 2, mc().getWindow().getGuiScaledHeight() / 2, 90, 20,
                        colorOptions(), f.color, c -> WaypointStore.get().setFolderColor(f, c)))))
                .action(new ListView.RowAction<>(f -> Component.literal(members(f).stream().anyMatch(w -> w.visible) ? Tr.s("ui.hide") : Tr.s("ui.show")),
                        34, f -> true, f -> {
                    boolean any = members(f).stream().anyMatch(w -> w.visible);
                    for (Waypoint w : members(f)) w.visible = !any;
                    WaypointStore.get().save();
                }))
                .action(ListView.RowAction.of(Tr.s("ui.delete"), 44, f -> ConfirmDialog.open(mc().gui.screen(), Tr.s("ui.delete_folder"),
                        Tr.s("ui.delete_folder_confirm", f.name), Tr.s("ui.delete"), true,
                        () -> WaypointStore.get().deleteFolder(f))))
                .extra(Component.literal(Tr.s("ui.new_folder")), () -> mc().setScreenAndShow(new TextPrompt(mc().gui.screen(),
                        Component.literal(Tr.s("ui.folder_name")), "", 32, s -> true,
                        name -> WaypointStore.get().addFolder(name, currentDimension()))));
        return b.build(parent);
    }

    static List<Dropdown.Option<Integer>> colorOptions() {
        List<Dropdown.Option<Integer>> out = new ArrayList<>();
        out.add(new Dropdown.Option<>(Component.literal(Tr.s("ui.default")), 0));
        for (int i = 0; i < Waypoint.COLORS.length; i++) {
            out.add(new Dropdown.Option<>(Component.literal("■ " + COLOR_NAMES[i % COLOR_NAMES.length])
                    .withStyle(Style.EMPTY.withColor(Waypoint.COLORS[i])), Waypoint.COLORS[i]));
        }
        return out;
    }
}
