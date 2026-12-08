package dev.lumenmc.waypoints.remote;

import dev.lumenmc.waypoints.api.remote.Remote;
import dev.lumenmc.waypoints.api.remote.RemoteWaypointSource;
import dev.lumenmc.waypoints.data.ModConfig;
import dev.lumenmc.waypoints.data.Waypoint;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * In-memory store of remote (server or other-mod) waypoints plus the player's local hide preferences. Never written to
 * the player's waypoint file; only the hide preferences are persisted (in the mod config, by source id).
 *
 * <p>Client thread only. Pure logic: the constructor has no Minecraft state so the tests can build their own.
 */
public final class RemoteWaypoints {
    public static final int MAX_PER_SOURCE = 512;
    public static final String NETWORK_PREFIX = "server:";
    private static RemoteWaypoints instance;

    /** One remote waypoint with where it came from and whether the player hid it (or its whole source). */
    public record Entry(String sourceId, String sourceName, Remote remote, boolean hidden) {
        public String key() {
            return sourceId + "/" + remote.id();
        }
    }

    /** A source as shown in the Server tab. */
    public record SourceInfo(String id, String name, int count, boolean hidden, boolean network) {
    }

    private final Map<String, List<Remote>> network = new LinkedHashMap<>();
    private final Map<String, RemoteWaypointSource> sources = new LinkedHashMap<>();
    private final Set<String> hiddenSources = new LinkedHashSet<>();
    private final Set<String> hiddenWaypoints = new LinkedHashSet<>();
    private final Runnable persist;

    public RemoteWaypoints() {
        this(() -> {
        });
    }

    public RemoteWaypoints(Runnable persist) {
        this.persist = persist;
    }

    public static RemoteWaypoints get() {
        if (instance == null) {
            instance = new RemoteWaypoints(() -> {
                ModConfig c = ModConfig.get();
                c.hiddenRemoteSources = new ArrayList<>(instance.hiddenSources);
                c.hiddenRemoteWaypoints = new ArrayList<>(instance.hiddenWaypoints);
                ModConfig.save();
            });
            instance.reloadPrefs();
        }
        return instance;
    }

    /** Reads the hide preferences from the mod config (after it was loaded). */
    public void reloadPrefs() {
        ModConfig c = ModConfig.get();
        this.hiddenSources.clear();
        this.hiddenWaypoints.clear();
        if (c.hiddenRemoteSources != null) this.hiddenSources.addAll(c.hiddenRemoteSources);
        if (c.hiddenRemoteWaypoints != null) this.hiddenWaypoints.addAll(c.hiddenRemoteWaypoints);
    }

    // ---- sources ---------------------------------------------------------------------------------------------------

    public static String networkSourceId(String channel) {
        return NETWORK_PREFIX + channel;
    }

    /** Applies a server sync: {@code full} replaces the channel, otherwise entries are added or replaced by id. */
    public void applySync(String channel, boolean full, List<Remote> waypoints) {
        String id = networkSourceId(channel);
        List<Remote> next = full ? new ArrayList<>() : new ArrayList<>(this.network.getOrDefault(id, List.of()));
        for (Remote r : waypoints) {
            next.removeIf(o -> o.id().equals(r.id()));
            if (next.size() < MAX_PER_SOURCE) next.add(r);
        }
        if (next.isEmpty()) this.network.remove(id);
        else this.network.put(id, List.copyOf(next));
    }

    /** Forgets everything the server sent (on disconnect). API-registered sources stay. */
    public void clearNetwork() {
        this.network.clear();
    }

    public void register(RemoteWaypointSource source) {
        this.sources.put(source.id(), source);
    }

    public void unregister(String id) {
        this.sources.remove(id);
    }

    public boolean isEmpty() {
        return this.network.isEmpty() && this.sources.isEmpty();
    }

    // ---- preferences -----------------------------------------------------------------------------------------------

    public boolean isSourceHidden(String sourceId) {
        return this.hiddenSources.contains(sourceId);
    }

    public void setSourceHidden(String sourceId, boolean hidden) {
        if (hidden ? this.hiddenSources.add(sourceId) : this.hiddenSources.remove(sourceId)) this.persist.run();
    }

    public void setWaypointHidden(String sourceId, String remoteId, boolean hidden) {
        String key = sourceId + "/" + remoteId;
        if (hidden ? this.hiddenWaypoints.add(key) : this.hiddenWaypoints.remove(key)) this.persist.run();
    }

    // ---- reading ---------------------------------------------------------------------------------------------------

    /** Every remote waypoint, hidden ones included (flagged), network sources first. */
    public List<Entry> entries() {
        List<Entry> out = new ArrayList<>();
        for (var e : this.network.entrySet()) {
            addAll(out, e.getKey(), e.getKey(), e.getValue());
        }
        for (RemoteWaypointSource s : this.sources.values()) {
            List<Remote> list;
            try {
                list = s.waypoints();
            } catch (RuntimeException ex) {
                continue; // a broken third-party source must not break the list or the renderer
            }
            if (list != null) addAll(out, s.id(), s.displayName(), list);
        }
        return out;
    }

    private void addAll(List<Entry> out, String sourceId, String sourceName, Collection<Remote> list) {
        boolean srcHidden = this.hiddenSources.contains(sourceId);
        int n = 0;
        for (Remote r : list) {
            // A third-party source can hand over anything: skip entries the renderer could not draw (they would throw
            // every frame) instead of trusting them.
            if (r == null || r.id() == null || r.name() == null || r.dimension() == null || r.icon() == null) continue;
            if (n++ >= MAX_PER_SOURCE) break;
            boolean hidden = srcHidden || this.hiddenWaypoints.contains(sourceId + "/" + r.id());
            out.add(new Entry(sourceId, sourceName, r, hidden));
        }
    }

    public List<Entry> visibleEntries() {
        return entries().stream().filter(e -> !e.hidden()).toList();
    }

    public List<SourceInfo> sourceInfos() {
        List<SourceInfo> out = new ArrayList<>();
        for (var e : this.network.entrySet()) {
            out.add(new SourceInfo(e.getKey(), e.getKey(), e.getValue().size(), this.hiddenSources.contains(e.getKey()), true));
        }
        for (RemoteWaypointSource s : this.sources.values()) {
            int count = 0;
            try {
                count = s.waypoints() == null ? 0 : s.waypoints().size();
            } catch (RuntimeException ignored) {
                // see entries()
            }
            out.add(new SourceInfo(s.id(), s.displayName(), count, this.hiddenSources.contains(s.id()), false));
        }
        return out;
    }

    // ---- as Waypoint (so the renderer, list and API logic work unchanged) -------------------------------------------

    /** A transient {@link Waypoint} view of a remote entry: {@code remote} set, {@code visible} = not hidden. */
    public static Waypoint toWaypoint(Entry e) {
        Remote r = e.remote();
        Waypoint w = new Waypoint(r.name(), r.x(), r.y(), r.z(), r.dimension());
        w.id = e.key();
        w.color = r.color();
        w.icon = r.icon() == null || r.icon().isEmpty() ? Waypoint.ICONS[0] : r.icon();
        w.visible = !e.hidden();
        w.remote = true;
        w.sourceId = e.sourceId();
        w.remoteId = r.id();
        w.sourceName = e.sourceName();
        return w;
    }

    /** All remote waypoints (hidden flagged with {@code visible=false}) as waypoints, for the list. */
    public List<Waypoint> allAsWaypoints() {
        return entries().stream().map(RemoteWaypoints::toWaypoint).toList();
    }

    /** Only the ones the player has not hidden, for the world, the API and the fly-to-looked key. */
    public List<Waypoint> visibleAsWaypoints() {
        return visibleEntries().stream().map(RemoteWaypoints::toWaypoint).toList();
    }
}
