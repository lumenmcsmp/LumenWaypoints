package dev.lumenmc.waypoints.gui;

import dev.lumenmc.waypoints.Tr;
import dev.lumenmc.ui.dialog.ChoiceDialog;
import dev.lumenmc.waypoints.client.ClientNet;
import dev.lumenmc.waypoints.data.CoordParser;
import dev.lumenmc.waypoints.data.Folder;
import dev.lumenmc.waypoints.data.Waypoint;
import dev.lumenmc.waypoints.data.WaypointStore;
import dev.lumenmc.waypoints.render.WaypointRenderer;
import dev.lumenmc.ui.dialog.ItemPicker;
import dev.lumenmc.ui.layout.Rect;
import dev.lumenmc.ui.layout.Row;
import dev.lumenmc.ui.layout.UiLayout;
import dev.lumenmc.ui.screen.LumenScreen;
import dev.lumenmc.ui.widget.Dropdown;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.function.IntConsumer;

/** Create/edit one waypoint: name, coordinates, color, icon, folder. Built on LumenUI. */
public class WaypointEditScreen extends LumenScreen {
    private final Waypoint waypoint;
    private final boolean isNew;
    private int itemRowY;

    public WaypointEditScreen(Screen parent, Waypoint waypoint, boolean isNew) {
        super(Component.literal(isNew ? Tr.s("ui.new_waypoint") : Tr.s("ui.edit_waypoint")), parent);
        this.waypoint = waypoint.copy();
        this.isNew = isNew;
    }

    @Override
    protected void init() {
        UiLayout l = layout();
        int bh = theme().buttonHeight();
        int step = bh + 4;
        int left = l.left();
        int w = l.width();
        int y = TITLE_Y + font.lineHeight + 10;

        EditBox name = new EditBox(font, left, y, w, bh, Component.literal(Tr.s("ui.name")));
        name.setMaxLength(32);
        name.setValue(waypoint.name);
        name.setResponder(s -> waypoint.name = s);
        addRenderableWidget(name);
        setInitialFocus(name);
        y += step;

        List<Rect> coords = Row.weighted(new Rect(left, y, w, bh), theme().gap(), 3, 3, 3, 2);
        coordBox(coords.get(0), "X", waypoint.x, v -> waypoint.x = v);
        coordBox(coords.get(1), "Y", waypoint.y, v -> waypoint.y = v);
        coordBox(coords.get(2), "Z", waypoint.z, v -> waypoint.z = v);
        addRenderableWidget(Button.builder(Component.literal(Tr.s("ui.paste_coords")), b -> pasteCoords())
                .bounds(coords.get(3).x(), y, coords.get(3).w(), bh).build());
        y += step;

        List<Rect> swatches = Row.split(new Rect(left, y, w, bh), Waypoint.COLORS.length, 2);
        for (int i = 0; i < Waypoint.COLORS.length; i++) {
            int color = Waypoint.COLORS[i];
            Rect r = swatches.get(i);
            Component glyph = Component.literal(color == waypoint.color ? "[■]" : "■").withStyle(Style.EMPTY.withColor(color));
            addRenderableWidget(Button.builder(glyph, b -> {
                waypoint.color = color;
                rebuildWidgets();
            }).bounds(r.x(), y, r.w(), bh).build());
        }
        y += step;

        addRenderableWidget(Dropdown.button(this, left, y, w, bh, Component.literal(Tr.s("ui.dimension_prefix")),
                DimensionChoice.options(false), waypoint.dimension, v -> waypoint.dimension = v));
        y += step;

        // A folder only holds waypoints of its own dimension.
        Folder current = WaypointStore.get().folder(waypoint.folderId);
        if (current == null || !waypoint.dimension.equals(current.dimension)) {
            waypoint.folderId = null;
            current = null;
        }
        List<Rect> pair = Row.split(new Rect(left, y, w, bh), 2, theme().gap());
        List<Dropdown.Option<String>> icons = new ArrayList<>();
        for (String icon : Waypoint.ICONS) icons.add(new Dropdown.Option<>(Component.literal(icon), icon));
        addRenderableWidget(Dropdown.button(this, pair.get(0).x(), y, pair.get(0).w(), bh, Component.literal(Tr.s("ui.symbol_prefix")),
                icons, waypoint.icon, v -> waypoint.icon = v));
        List<Dropdown.Option<String>> folders = new ArrayList<>();
        folders.add(new Dropdown.Option<>(Component.literal(Tr.s("ui.no_folder")), ""));
        for (Folder f : WaypointStore.get().foldersIn(waypoint.dimension)) {
            folders.add(new Dropdown.Option<>(Component.literal(f.name), f.id));
        }
        addRenderableWidget(Dropdown.button(this, pair.get(1).x(), y, pair.get(1).w(), bh, Component.literal(Tr.s("ui.folder_prefix")), folders,
                waypoint.folderId == null ? "" : waypoint.folderId, v -> waypoint.folderId = v.isEmpty() ? null : v));
        y += step;

        itemRowY = y;
        List<Rect> items = Row.split(new Rect(left, y, w, bh), 2, theme().gap());
        addRenderableWidget(Button.builder(Component.literal(Tr.s("ui.choose_item_icon")),
                b -> minecraft.setScreenAndShow(new ItemPicker(this, id -> waypoint.item = id)))
                .bounds(items.get(0).x(), y, items.get(0).w() - 20, bh).build());
        addRenderableWidget(Button.builder(Component.literal(Tr.s("ui.remove_item_icon")), b -> {
            waypoint.item = null;
            rebuildWidgets();
        }).bounds(items.get(1).x(), y, items.get(1).w(), bh).build());
        y += step;
        if (!isNew && ClientNet.canShare()) {
            addRenderableWidget(Button.builder(Component.literal(Tr.s("ui.share_with")), b -> shareWith())
                    .bounds(left, y, w, bh).build());
            y += step;
        }
        y += 4;

        List<Rect> actions = Row.split(new Rect(left, y, w, bh), 3, theme().gap());
        addRenderableWidget(Button.builder(Component.literal(Tr.s("ui.save")), b -> save())
                .bounds(actions.get(0).x(), y, actions.get(0).w(), bh).build());
        Button dup = addRenderableWidget(Button.builder(Component.literal(Tr.s("ui.duplicate")), b -> duplicate())
                .bounds(actions.get(1).x(), y, actions.get(1).w(), bh).build());
        dup.active = !isNew;
        addRenderableWidget(Button.builder(Component.literal(Tr.s("ui.cancel")), b -> minecraft.setScreenAndShow(parent))
                .bounds(actions.get(2).x(), y, actions.get(2).w(), bh).build());
    }

    private void coordBox(Rect r, String hint, int value, IntConsumer set) {
        EditBox box = new EditBox(font, r.x(), r.y(), r.w(), r.h(), Component.literal(hint));
        box.setMaxLength(9);
        box.setHint(Component.literal(hint));
        box.setValue(Integer.toString(value));
        box.setResponder(s -> {
            try {
                set.accept(Integer.parseInt(s.trim()));
            } catch (NumberFormatException ignored) {
                // half typed: keep the last good value
            }
        });
        addRenderableWidget(box);
    }

    /** Fills X/Y/Z (and the dimension, if the text names one) from the clipboard, e.g. after F3+C. */
    private void pasteCoords() {
        CoordParser.Result r = CoordParser.parse(minecraft.keyboardHandler.getClipboard());
        if (r == null) {
            minecraft.player.sendSystemMessage(Component.literal(Tr.s("ui.lumenwaypoints_no_coordinates_in_the_clipboard_co")));
            return;
        }
        waypoint.x = r.x();
        waypoint.y = r.y();
        waypoint.z = r.z();
        if (r.dimension() != null) waypoint.dimension = r.dimension();
        rebuildWidgets();
    }

    /** Picks one online player and asks the server to hand them this waypoint (they must accept it). */
    private void shareWith() {
        var connection = minecraft.getConnection();
        if (connection == null) return;
        String self = minecraft.player == null ? "" : minecraft.player.getGameProfile().name();
        List<ChoiceDialog.Choice<String>> choices = new ArrayList<>();
        for (var info : connection.getOnlinePlayers()) {
            String name = info.getProfile().name();
            if (!name.equalsIgnoreCase(self)) choices.add(new ChoiceDialog.Choice<>(Component.literal(name), name));
        }
        choices.sort(java.util.Comparator.comparing(c -> c.value().toLowerCase()));
        if (choices.isEmpty()) {
            minecraft.player.sendSystemMessage(Component.literal(Tr.s("ui.no_other_players")));
            return;
        }
        applyName();
        minecraft.setScreenAndShow(new ChoiceDialog<>(this, Component.literal(Tr.s("ui.share_with")),
                Component.literal(Tr.s("ui.share_with_hint", waypoint.name)), choices, player -> {
            boolean sent = ClientNet.share(waypoint, List.of(player));
            minecraft.player.sendSystemMessage(Component.literal(sent ? Tr.s("ui.share_requested", waypoint.name, player)
                    : Tr.s("ui.share_failed", waypoint.name)));
        }));
    }

    private void duplicate() {
        applyName();
        Waypoint copy = waypoint.copy();
        copy.id = java.util.UUID.randomUUID().toString();
        copy.name = copy.name.length() > 26 ? copy.name.substring(0, 26) + Tr.s("ui.copy_suffix") : copy.name + Tr.s("ui.copy_suffix");
        copy.createdAt = System.currentTimeMillis();
        WaypointStore.get().add(copy);
        minecraft.setScreenAndShow(parent);
    }

    private void applyName() {
        String n = waypoint.name.trim();
        waypoint.name = n.isEmpty() ? Tr.s("ui.waypoint") : n;
    }

    private void save() {
        applyName();
        if (isNew) WaypointStore.get().add(waypoint);
        else WaypointStore.get().replace(waypoint);
        minecraft.setScreenAndShow(parent);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
        super.extractRenderState(g, mouseX, mouseY, partialTick);
        ItemStack icon = WaypointRenderer.stackFor(waypoint);
        if (!icon.isEmpty()) {
            UiLayout l = layout();
            int half = (l.width() - theme().gap()) / 2;
            g.item(icon, l.left() + half - 18, itemRowY + 2);
        }
    }
}
