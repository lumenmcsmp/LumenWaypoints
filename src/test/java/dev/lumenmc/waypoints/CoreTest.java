package dev.lumenmc.waypoints;

import dev.lumenmc.waypoints.data.Dimensions;
import dev.lumenmc.waypoints.data.Folder;
import dev.lumenmc.waypoints.data.Waypoint;
import dev.lumenmc.waypoints.data.WaypointStore;
import dev.lumenmc.waypoints.share.ChatShare;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class CoreTest {
    @Test
    void chatTokenRoundTrip() {
        Waypoint w = new Waypoint("Base | [home]", 123, -64, -4567, Dimensions.NETHER);
        w.color = 0x55FF55;
        w.icon = "★";
        String token = ChatShare.encode(w);
        assertEquals(token, ChatShare.findToken("hey look " + token + " cool"));
        Waypoint back = ChatShare.decode(token);
        assertNotNull(back);
        assertEquals("Base _ _home_", back.name);
        assertEquals(123, back.x);
        assertEquals(-64, back.y);
        assertEquals(-4567, back.z);
        assertEquals(Dimensions.NETHER, back.dimension);
        assertEquals(0x55FF55, back.color);
        assertEquals("★", back.icon);
    }

    @Test
    void garbageIsRejected() {
        assertNull(ChatShare.decode("[wp:x|a|b|c|d|e|f]"));
        assertNull(ChatShare.findToken("hello"));
    }

    @Test
    void netherConversion() {
        Waypoint w = new Waypoint("a", 80, 64, -17, Dimensions.OVERWORLD);
        assertArrayEquals(new int[]{10, -3}, Dimensions.project(w, Dimensions.NETHER, true));
        Waypoint n = new Waypoint("b", 10, 64, -3, Dimensions.NETHER);
        assertArrayEquals(new int[]{80, -24}, Dimensions.project(n, Dimensions.OVERWORLD, true));
        assertArrayEquals(new int[]{80, -17}, Dimensions.project(w, Dimensions.OVERWORLD, true));
        assertNull(Dimensions.project(w, Dimensions.END, true));
        // Default behaviour: each dimension only sees its own waypoints.
        assertNull(Dimensions.project(w, Dimensions.NETHER, false));
        assertNull(Dimensions.project(n, Dimensions.OVERWORLD, false));
        assertArrayEquals(new int[]{80, -17}, Dimensions.project(w, Dimensions.OVERWORLD, false));
    }

    @Test
    void exportImportRoundTrip(@TempDir Path dir) throws Exception {
        WaypointStore store = WaypointStore.get();
        store.unload();
        Folder f = store.addFolder("Bases", Dimensions.OVERWORLD);
        Waypoint w = new Waypoint("Home", 1, 2, 3, Dimensions.OVERWORLD);
        w.folderId = f.id;
        store.add(w);
        Path file = dir.resolve("out.json");
        store.export(List.copyOf(store.waypoints()), file);

        store.unload();
        assertEquals(1, store.importFrom(file));
        assertEquals(0, store.importFrom(file), "second import must skip duplicates");
        assertEquals("Home", store.waypoints().getFirst().name);
        assertNotNull(store.folder(store.waypoints().getFirst().folderId));
    }

    @Test
    void distanceFormat() {
        assertEquals("999m", dev.lumenmc.waypoints.data.Format.distance(999.4, dev.lumenmc.waypoints.data.ModConfig.DistanceFormat.AUTO));
        assertEquals("1.5km", dev.lumenmc.waypoints.data.Format.distance(1500, dev.lumenmc.waypoints.data.ModConfig.DistanceFormat.AUTO));
        assertEquals("1500m", dev.lumenmc.waypoints.data.Format.distance(1500, dev.lumenmc.waypoints.data.ModConfig.DistanceFormat.METERS));
    }

    @Test
    void itemIconSurvivesExportImport(@TempDir Path dir) throws Exception {
        WaypointStore store = WaypointStore.get();
        store.unload();
        Waypoint w = new Waypoint("Loot", 5, 6, 7, Dimensions.OVERWORLD);
        w.item = "minecraft:diamond";
        store.add(w);
        Path file = dir.resolve("items.json");
        store.export(List.copyOf(store.waypoints()), file);
        store.unload();
        store.importFrom(file);
        assertEquals("minecraft:diamond", store.waypoints().getFirst().item);
        assertEquals("minecraft:diamond", w.copy().item);
    }

    @Test
    void duplicateIdsFromOtherSourcesAreKept(@TempDir Path dir) throws Exception {
        WaypointStore store = WaypointStore.get();
        store.unload();
        Waypoint a = new Waypoint("Mansion", 3017, 127, -4431, Dimensions.OVERWORLD);
        Waypoint b = new Waypoint("Mansion", 377, 127, -553, Dimensions.NETHER);
        b.id = a.id; // wWaypoints data had two waypoints sharing one id
        store.export(List.of(a, b), dir.resolve("dup.json"));
        assertEquals(2, store.importFrom(dir.resolve("dup.json")));
        assertEquals(2, store.waypoints().stream().map(w -> w.id).distinct().count());
        assertEquals(0, store.importFrom(dir.resolve("dup.json")), "re-import is a no-op");
    }

    @Test
    void labelTextOptions() {
        var config = new dev.lumenmc.waypoints.data.ModConfig();
        Waypoint w = new Waypoint("Base", 10, 64, -20, Dimensions.OVERWORLD);
        w.icon = "★";
        assertEquals("★ Base · 50m", dev.lumenmc.waypoints.render.LabelText.build(w, true, 50, 10, -20, config));
        config.showDistance = false;
        assertEquals("★ Base", dev.lumenmc.waypoints.render.LabelText.build(w, true, 50, 10, -20, config));
        assertEquals("Base", dev.lumenmc.waypoints.render.LabelText.build(w, false, 50, 10, -20, config));
        config.showCoordsInLabel = true;
        assertEquals("Base (10, 64, -20)", dev.lumenmc.waypoints.render.LabelText.build(w, false, 50, 10, -20, config));
    }

    @Test
    void configDefaults() {
        var c = new dev.lumenmc.waypoints.data.ModConfig();
        assertTrue(c.showDistance);
        assertEquals(1.0f, c.labelScale);
        assertEquals(1.0f, c.iconScale);
        assertEquals(dev.lumenmc.waypoints.data.ModConfig.Boldness.NORMAL, c.textBoldness);
        assertFalse(c.convertDimensions);
        assertFalse(c.iconThroughBlocks);
    }

    @Test
    void coordParser() {
        var r = dev.lumenmc.waypoints.data.CoordParser.parse("120 64 -300");
        assertEquals(-300, r.z());
        r = dev.lumenmc.waypoints.data.CoordParser.parse("120, 64, -300");
        assertEquals(120, r.x());
        r = dev.lumenmc.waypoints.data.CoordParser.parse("x: 1 y: 2 z: -3");
        assertEquals(2, r.y());
        r = dev.lumenmc.waypoints.data.CoordParser.parse("XYZ: -12.5 / 64.0 / 7.9");
        assertEquals(-13, r.x());
        assertEquals(7, r.z());
        r = dev.lumenmc.waypoints.data.CoordParser.parse("/execute in minecraft:the_nether run tp @s 12.5 64.0 -7.9 0.00 0.00");
        assertEquals(12, r.x());
        assertEquals(-8, r.z());
        assertEquals("minecraft:the_nether", r.dimension());
        assertEquals(null, dev.lumenmc.waypoints.data.CoordParser.parse("hello world"));
        assertEquals(null, dev.lumenmc.waypoints.data.CoordParser.parse(null));
    }

    @Test
    void oldFoldersAreSplitPerDimension(@TempDir Path dir) throws Exception {
        WaypointStore store = WaypointStore.get();
        store.unload();
        // A pre-1.6 file: one folder without a dimension holding 2 Overworld and 1 Nether waypoint.
        String json = """
                {"folders":[{"id":"f1","name":"Bases"},{"id":"f2","name":"Empty"}],
                 "waypoints":[
                  {"id":"a","name":"A","x":1,"y":2,"z":3,"dimension":"minecraft:overworld","folderId":"f1"},
                  {"id":"b","name":"B","x":4,"y":5,"z":6,"dimension":"minecraft:overworld","folderId":"f1"},
                  {"id":"c","name":"C","x":7,"y":8,"z":9,"dimension":"minecraft:the_nether","folderId":"f1"}]}""";
        Path file = dir.resolve("old.json");
        java.nio.file.Files.writeString(file, json);
        assertEquals(3, store.importFrom(file));
        assertEquals(Dimensions.OVERWORLD, store.folder("f1").dimension);
        assertEquals(Dimensions.OVERWORLD, store.folder("f2").dimension, "empty folders default to the Overworld");
        var nether = store.foldersIn(Dimensions.NETHER);
        assertEquals(1, nether.size());
        assertEquals("Bases", nether.getFirst().name);
        var c = store.waypoints().stream().filter(w -> w.name.equals("C")).findFirst().get();
        assertEquals(nether.getFirst().id, c.folderId);
    }

    @Test
    void folderOperations() {
        WaypointStore store = WaypointStore.get();
        store.unload();
        Folder a = store.addFolder("A", Dimensions.NETHER);
        Folder b = store.addFolder("B", Dimensions.NETHER);
        Folder o = store.addFolder("O", Dimensions.OVERWORLD);
        store.moveFolder(b, -1, store.foldersIn(Dimensions.NETHER));
        assertEquals(List.of("B", "A"), store.foldersIn(Dimensions.NETHER).stream().map(f -> f.name).toList());
        store.moveFolder(b, -1, store.foldersIn(Dimensions.NETHER)); // already first: no-op
        assertEquals("B", store.foldersIn(Dimensions.NETHER).getFirst().name);
        store.renameFolder(o, "Overworld stuff");
        store.setFolderColor(o, 0xFF0000);
        assertEquals("Overworld stuff", store.folder(o.id).name);
        assertEquals(0xFF0000, store.folder(o.id).color);
        Waypoint w1 = new Waypoint("W1", 0, 0, 0, Dimensions.NETHER);
        store.add(w1);
        store.setFolder(List.of(w1), a);
        assertEquals(a.id, w1.folderId);
        store.setFolder(List.of(w1), null);
        assertNull(w1.folderId);
    }
}
