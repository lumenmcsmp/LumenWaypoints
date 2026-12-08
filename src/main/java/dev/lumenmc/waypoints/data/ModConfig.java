package dev.lumenmc.waypoints.data;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

/** Tiny JSON config at config/lumenwaypoints/config.json. */
public class ModConfig {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static ModConfig instance = new ModConfig();

    public enum DistanceFormat { METERS, AUTO }

    public enum Boldness { NORMAL, BOLD, EXTRA }

    /** Hide waypoints further than this many blocks (0 = never hide). */
    public int renderDistance = 0;
    /** Hide waypoints closer than this many blocks (0 = never hide). */
    public int hideNearbyDistance = 0;
    public boolean showBeam = true;
    public boolean showBlockOutline = true;
    public boolean showLabel = true;
    public boolean showIcon = true;
    /** Draw the block outline through other blocks. */
    public boolean outlineThroughBlocks = true;
    /** Draw the label (and item icon, when possible) through other blocks. */
    public boolean labelThroughBlocks = true;
    public boolean showCoordsInLabel = false;
    /** Also show Overworld waypoints in the Nether (and vice versa), converted x8. */
    public boolean convertDimensions = false;
    public DistanceFormat distanceFormat = DistanceFormat.METERS;
    /** Text size multiplier (stored as labelScale for compatibility). */
    public float labelScale = 1.0f;
    public float iconScale = 1.0f;
    /** Waypoint list UI state, remembered between sessions. */
    public String listSort = "NAME";
    /** "here" (current dimension), "all", or a dimension id such as minecraft:the_nether. */
    public String listDimension = "here";
    public java.util.List<String> collapsedFolders = new java.util.ArrayList<>();
    public boolean iconThroughBlocks = false;
    public boolean showDistance = true;
    /** Remote waypoint sources the player hid (by source id) and single remote waypoints hidden ("sourceId/id"). */
    public java.util.List<String> hiddenRemoteSources = new java.util.ArrayList<>();
    public java.util.List<String> hiddenRemoteWaypoints = new java.util.ArrayList<>();
    public Boldness textBoldness = Boldness.NORMAL;

    public static ModConfig get() {
        return instance;
    }

    public static Path dir() {
        return FabricLoader.getInstance().getConfigDir().resolve("lumenwaypoints");
    }

    /**
     * One-time migration from the old OpenWaypoints folder: if {@code config/openwaypoints} exists and
     * {@code config/lumenwaypoints} does not, copy it over (the old one is left in place).
     *
     * @return true if something was copied
     */
    public static boolean migrateLegacy(Path configDir) throws IOException {
        Path old = configDir.resolve("openwaypoints");
        Path neu = configDir.resolve("lumenwaypoints");
        if (!Files.isDirectory(old) || Files.exists(neu)) {
            return false;
        }
        // Copy into a scratch folder and rename it at the end, so an interrupted copy is retried on the next start
        // instead of leaving a half-copied config/lumenwaypoints that blocks the migration forever.
        Path scratch = configDir.resolve("lumenwaypoints.migrating");
        deleteTree(scratch);
        try (var walk = Files.walk(old)) {
            for (Path src : (Iterable<Path>) walk::iterator) {
                Path dst = scratch.resolve(old.relativize(src).toString());
                if (Files.isDirectory(src)) {
                    Files.createDirectories(dst);
                } else {
                    Files.copy(src, dst);
                }
            }
        }
        Files.createDirectories(scratch);
        Files.move(scratch, neu);
        return true;
    }

    private static void deleteTree(Path dir) throws IOException {
        if (!Files.exists(dir)) return;
        try (var walk = Files.walk(dir)) {
            for (Path p : (Iterable<Path>) walk.sorted(java.util.Comparator.reverseOrder())::iterator) Files.delete(p);
        }
    }

    public static void save() {
        try {
            SafeFiles.write(dir().resolve("config.json"), GSON.toJson(instance));
        } catch (IOException e) {
            System.err.println("[LumenWaypoints] Could not save config: " + e);
        }
    }

    public static void load() {
        try {
            migrateLegacy(FabricLoader.getInstance().getConfigDir());
        } catch (IOException | RuntimeException e) {
            System.err.println("[LumenWaypoints] Could not migrate the old OpenWaypoints config: " + e);
        }
        Path file = dir().resolve("config.json");
        try {
            if (Files.exists(file)) {
                ModConfig loaded = GSON.fromJson(Files.readString(file), ModConfig.class);
                if (loaded != null) {
                    loaded.normalize();
                    instance = loaded;
                }
            }
            SafeFiles.write(file, GSON.toJson(instance));
        } catch (IOException | RuntimeException e) {
            System.err.println("[LumenWaypoints] Could not read config: " + e);
            if (Files.exists(file)) SafeFiles.keepBroken(file);
        }
    }

    /** Replaces what a hand-edited file can leave null or out of range (an unknown enum name reads as null). */
    public void normalize() {
        if (this.distanceFormat == null) this.distanceFormat = DistanceFormat.METERS;
        if (this.textBoldness == null) this.textBoldness = Boldness.NORMAL;
        if (this.collapsedFolders == null) this.collapsedFolders = new java.util.ArrayList<>();
        if (this.hiddenRemoteSources == null) this.hiddenRemoteSources = new java.util.ArrayList<>();
        if (this.hiddenRemoteWaypoints == null) this.hiddenRemoteWaypoints = new java.util.ArrayList<>();
        if (this.listSort == null) this.listSort = "NAME";
        if (this.listDimension == null) this.listDimension = "here";
        if (!(this.labelScale >= 0.1f && this.labelScale <= 10f)) this.labelScale = 1.0f;
        if (!(this.iconScale >= 0.1f && this.iconScale <= 10f)) this.iconScale = 1.0f;
        if (this.renderDistance < 0) this.renderDistance = 0;
        if (this.hideNearbyDistance < 0) this.hideNearbyDistance = 0;
    }
}
