package dev.lumenmc.waypoints.data;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import org.jspecify.annotations.Nullable;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/** Waypoints of the world/server currently joined, persisted as one JSON file per world. */
public final class WaypointStore {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final WaypointStore INSTANCE = new WaypointStore();

    /** Serialized shape; also used for import/export files. */
    public static class Data {
        public List<Folder> folders = new ArrayList<>();
        public List<Waypoint> waypoints = new ArrayList<>();
    }

    private Data data = new Data();
    private @Nullable String key;
    private @Nullable Path path;

    public static WaypointStore get() {
        return INSTANCE;
    }

    public List<Waypoint> waypoints() {
        return this.data.waypoints;
    }

    public List<Folder> folders() {
        return this.data.folders;
    }

    public void load(String key) {
        load(key, ModConfig.dir().resolve("worlds").resolve(key + ".json"));
    }

    /** Loads (and from now on saves to) {@code file}; the key only marks the store as loaded. */
    public void load(String key, Path file) {
        this.key = key;
        this.path = file;
        this.data = new Data();
        try {
            if (Files.exists(file)) {
                Data loaded = GSON.fromJson(Files.readString(file), Data.class);
                if (loaded != null) {
                    if (loaded.folders == null) loaded.folders = new ArrayList<>();
                    if (loaded.waypoints == null) loaded.waypoints = new ArrayList<>();
                    loaded.waypoints.removeIf(java.util.Objects::isNull);
                    loaded.folders.removeIf(java.util.Objects::isNull);
                    for (Waypoint w : loaded.waypoints) normalize(w);
                    for (Folder f : loaded.folders) {
                        if (f.id == null) f.id = java.util.UUID.randomUUID().toString();
                        if (f.name == null) f.name = "Folder";
                    }
                    this.data = loaded;
                    repairDuplicateIds();
                    migrateFolders();
                }
            }
        } catch (IOException | RuntimeException e) {
            System.err.println("[LumenWaypoints] Could not read " + file + ": " + e);
            if (Files.exists(file)) SafeFiles.keepBroken(file);
        }
    }

    /** Fills in what a hand-edited or foreign file can leave null, so nothing downstream needs a null check. */
    static void normalize(Waypoint w) {
        if (w.name == null) w.name = "Waypoint";
        if (w.dimension == null || w.dimension.isBlank()) w.dimension = Dimensions.OVERWORLD;
        if (w.icon == null || w.icon.isEmpty()) w.icon = Waypoint.ICONS[0];
        if (w.id == null) w.id = java.util.UUID.randomUUID().toString();
    }

    /** Files written by older versions or imported from other mods can contain duplicate ids; give them new ones. */
    private void repairDuplicateIds() {
        Set<String> seen = new HashSet<>();
        for (Waypoint w : this.data.waypoints) {
            if (w.id == null || !seen.add(w.id)) {
                w.id = java.util.UUID.randomUUID().toString();
                seen.add(w.id);
            }
        }
    }

    public void unload() {
        this.key = null;
        this.path = null;
        this.data = new Data();
    }

    public boolean isLoaded() {
        return this.key != null;
    }

    public void save() {
        if (this.key == null) {
            return;
        }
        try {
            SafeFiles.write(file(), GSON.toJson(this.data));
        } catch (IOException e) {
            System.err.println("[LumenWaypoints] Could not save waypoints: " + e);
        }
    }

    private Path file() {
        return this.path;
    }

    public void add(Waypoint waypoint) {
        this.data.waypoints.add(waypoint);
        save();
    }

    public void replace(Waypoint edited) {
        for (int i = 0; i < this.data.waypoints.size(); i++) {
            if (this.data.waypoints.get(i).id.equals(edited.id)) {
                this.data.waypoints.set(i, edited);
                save();
                return;
            }
        }
        add(edited);
    }

    public void remove(Waypoint waypoint) {
        this.data.waypoints.removeIf(w -> w.id.equals(waypoint.id));
        save();
    }

    public Optional<Waypoint> findByName(String name) {
        return this.data.waypoints.stream().filter(w -> w.name.equalsIgnoreCase(name)).findFirst();
    }

    public Folder addFolder(String name, String dimension) {
        Folder folder = new Folder(name, dimension);
        this.data.folders.add(folder);
        save();
        return folder;
    }

    public void renameFolder(Folder folder, String name) {
        folder.name = name;
        save();
    }

    public void setFolderColor(Folder folder, int rgb) {
        folder.color = rgb;
        save();
    }

    /** Moves a folder one step up (-1) or down (+1) among {@code siblings} (the folders currently shown). */
    public void moveFolder(Folder folder, int delta, List<Folder> siblings) {
        int i = siblings.indexOf(folder);
        int j = i + delta;
        if (i < 0 || j < 0 || j >= siblings.size()) return;
        int a = this.data.folders.indexOf(siblings.get(i));
        int b = this.data.folders.indexOf(siblings.get(j));
        java.util.Collections.swap(this.data.folders, a, b);
        save();
    }

    /** Folders of one dimension, in display order. */
    public List<Folder> foldersIn(String dimension) {
        return this.data.folders.stream().filter(f -> dimension.equals(f.dimension)).toList();
    }

    /** Puts waypoints into a folder (null = no folder). The caller makes sure the dimensions match. */
    public void setFolder(List<Waypoint> waypoints, @Nullable Folder folder) {
        for (Waypoint w : waypoints) {
            w.folderId = folder == null ? null : folder.id;
        }
        save();
    }

    /**
     * Folders belong to one dimension since 1.6. Older folders take the dimension where most of their waypoints are;
     * a folder that mixes dimensions is split into one copy per dimension.
     */
    private void migrateFolders() {
        List<Folder> extra = new ArrayList<>();
        for (Folder f : this.data.folders) {
            if (f.dimension != null) continue;
            java.util.Map<String, List<Waypoint>> byDim = new java.util.LinkedHashMap<>();
            for (Waypoint w : this.data.waypoints) {
                if (f.id.equals(w.folderId)) byDim.computeIfAbsent(w.dimension, k -> new ArrayList<>()).add(w);
            }
            if (byDim.isEmpty()) {
                f.dimension = Dimensions.OVERWORLD;
                continue;
            }
            String main = byDim.entrySet().stream().max(java.util.Map.Entry.comparingByValue(
                    java.util.Comparator.comparingInt(List::size))).get().getKey();
            f.dimension = main;
            for (var entry : byDim.entrySet()) {
                if (entry.getKey().equals(main)) continue;
                Folder copy = new Folder(f.name, entry.getKey());
                copy.color = f.color;
                extra.add(copy);
                for (Waypoint w : entry.getValue()) w.folderId = copy.id;
            }
        }
        this.data.folders.addAll(extra);
    }

    public void deleteFolder(Folder folder) {
        this.data.folders.removeIf(f -> f.id.equals(folder.id));
        for (Waypoint w : this.data.waypoints) {
            if (folder.id.equals(w.folderId)) {
                w.folderId = null;
            }
        }
        save();
    }

    public @Nullable Folder folder(@Nullable String id) {
        if (id == null) return null;
        return this.data.folders.stream().filter(f -> f.id.equals(id)).findFirst().orElse(null);
    }

    // ---- JSON import / export -------------------------------------------------------------------------------

    /** Writes the given waypoints (and the folders they use) to a JSON file. */
    public void export(List<Waypoint> waypoints, Path target) throws IOException {
        Data out = new Data();
        Set<String> usedFolders = new HashSet<>();
        for (Waypoint w : waypoints) {
            out.waypoints.add(w);
            if (w.folderId != null) usedFolders.add(w.folderId);
        }
        for (Folder f : this.data.folders) {
            if (usedFolders.contains(f.id)) out.folders.add(f);
        }
        Files.createDirectories(target.getParent());
        Files.writeString(target, GSON.toJson(out));
    }

    /**
     * Merges waypoints from a JSON file. Waypoints with the same name and position that already exist are skipped. Returns the number of imported waypoints.
     */
    public int importFrom(Path source) throws IOException {
        Data in = GSON.fromJson(Files.readString(source), Data.class);
        if (in == null || in.waypoints == null) {
            return 0;
        }
        if (in.folders != null) {
            for (Folder f : in.folders) {
                if (f == null) continue;
                if (f.id == null) f.id = java.util.UUID.randomUUID().toString();
                if (f.name == null) f.name = "Folder";
                if (folder(f.id) == null) this.data.folders.add(f);
            }
        }
        int imported = 0;
        for (Waypoint w : in.waypoints) {
            if (w == null) continue;
            normalize(w);
            if (!exists(w)) {
                if (w.id == null || this.data.waypoints.stream().anyMatch(o -> o.id.equals(w.id))) {
                    w.id = java.util.UUID.randomUUID().toString();
                }
                if (w.folderId != null && folder(w.folderId) == null) w.folderId = null;
                this.data.waypoints.add(w);
                imported++;
            }
        }
        migrateFolders();
        save();
        return imported;
    }

    /** Adds a waypoint unless an equivalent one exists. */
    public boolean addIfMissing(Waypoint waypoint) {
        if (exists(waypoint)) {
            return false;
        }
        add(waypoint);
        return true;
    }

    private boolean exists(Waypoint candidate) {
        for (Waypoint w : this.data.waypoints) {
            if (w.name.equals(candidate.name) && w.x == candidate.x && w.y == candidate.y
                    && w.z == candidate.z && w.dimension.equals(candidate.dimension)) {
                return true;
            }
        }
        return false;
    }
}
