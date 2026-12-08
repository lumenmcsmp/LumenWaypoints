package dev.lumenmc.waypoints.remote;

import dev.lumenmc.waypoints.api.remote.Remote;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Waypoints other players shared with this one, waiting for Accept or Reject. In memory only; client thread. */
public final class PendingShares {
    public static final int MAX = 20;
    private static final PendingShares INSTANCE = new PendingShares();

    public record Pending(String id, String from, Remote waypoint) {
    }

    private final List<Pending> items = new ArrayList<>();

    public static PendingShares get() {
        return INSTANCE;
    }

    /** Adds a share; the oldest is dropped past {@link #MAX}. Returns it. */
    public Pending add(String from, Remote waypoint) {
        Pending p = new Pending(UUID.randomUUID().toString(), from, waypoint);
        this.items.add(p);
        while (this.items.size() > MAX) this.items.removeFirst();
        return p;
    }

    public List<Pending> all() {
        return List.copyOf(this.items);
    }

    public Optional<Pending> find(String id) {
        return this.items.stream().filter(p -> p.id().equals(id)).findFirst();
    }

    public void remove(String id) {
        this.items.removeIf(p -> p.id().equals(id));
    }

    public void clear() {
        this.items.clear();
    }
}
