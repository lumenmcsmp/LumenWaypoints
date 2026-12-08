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
        try (var walk = Files.walk(old)) {
            for (Path src : (Iterable<Path>) walk::iterator) {
                Path dst = neu.resolve(old.relativize(src).toString());
                if (Files.isDirectory(src)) {
                    Files.createDirectories(dst);
                } else {
                    Files.copy(src, dst);
                }
            }
        }
        return true;
    }

    public static void save() {
        try {
            Files.createDirectories(dir());
            Files.writeString(dir().resolve("config.json"), GSON.toJson(instance));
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
                    instance = loaded;
                }
            }
            Files.createDirectories(dir());
            Files.writeString(file, GSON.toJson(instance));
        } catch (IOException | RuntimeException e) {
            System.err.println("[LumenWaypoints] Could not read config: " + e);
        }
    }
}
