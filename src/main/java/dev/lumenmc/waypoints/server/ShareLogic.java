package dev.lumenmc.waypoints.server;

import dev.lumenmc.waypoints.api.remote.Remote;
import dev.lumenmc.waypoints.net.ShareWaypointPayload;
import org.jspecify.annotations.Nullable;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.BooleanSupplier;
import java.util.function.Function;
import java.util.function.IntSupplier;
import java.util.function.LongSupplier;
import java.util.function.Predicate;
import java.util.regex.Pattern;

/** Server-side validation and rate limiting of waypoint shares. Pure logic: no Minecraft state, fully unit tested. */
public final class ShareLogic {
    public static final int MAX_NAME = 32;
    public static final int MAX_XZ = 30_000_000;
    public static final int MAX_Y = 4096;
    public static final int MAX_TARGETS = 8;
    private static final long HOUR_MS = 3_600_000L;
    private static final Pattern ID = Pattern.compile("[A-Za-z0-9_.:-]{1,64}");

    public enum Result { OK, DISABLED, INVALID, NO_TARGETS, RATE_LIMITED }

    /**
     * @param waypoint  the sanitized waypoint with a fresh id (null unless OK)
     * @param delivered canonical names of the online players to send it to
     * @param missing   requested names that are not online (or are the sender)
     */
    public record Outcome(Result result, @Nullable Remote waypoint, List<String> delivered, List<String> missing) {
    }

    private final BooleanSupplier sharingEnabled;
    private final IntSupplier maxPerHour;
    private final LongSupplier clock;
    private final Map<UUID, ArrayDeque<Long>> history = new HashMap<>();

    public ShareLogic(BooleanSupplier sharingEnabled, IntSupplier maxPerHour, LongSupplier clock) {
        this.sharingEnabled = sharingEnabled;
        this.maxPerHour = maxPerHour;
        this.clock = clock;
    }

    /**
     * Validates a share request.
     *
     * @param resolveOnline maps a typed player name to the canonical name of a connected player, or null
     * @param dimensionOk   true if the dimension id exists on this server
     */
    public Outcome process(UUID sender, String senderName, ShareWaypointPayload p,
                           Function<String, @Nullable String> resolveOnline, Predicate<String> dimensionOk) {
        if (!this.sharingEnabled.getAsBoolean()) return fail(Result.DISABLED);
        Remote clean = sanitize(p.waypoint(), dimensionOk);
        if (clean == null || p.targets() == null || p.targets().isEmpty() || p.targets().size() > MAX_TARGETS) {
            return fail(Result.INVALID);
        }
        Remote fresh = new Remote(UUID.randomUUID().toString(), clean.name(), clean.x(), clean.y(), clean.z(),
                clean.dimension(), clean.color(), clean.icon());
        Map<String, String> delivered = new LinkedHashMap<>();
        List<String> missing = new ArrayList<>();
        for (String typed : p.targets()) {
            String name = typed == null ? null : resolveOnline.apply(typed.trim());
            if (name == null || name.equalsIgnoreCase(senderName)) {
                missing.add(typed == null ? "" : typed);
            } else {
                delivered.putIfAbsent(name.toLowerCase(java.util.Locale.ROOT), name);
            }
        }
        if (delivered.isEmpty()) return new Outcome(Result.NO_TARGETS, null, List.of(), missing);
        if (!acquire(sender, delivered.size())) return new Outcome(Result.RATE_LIMITED, null, List.of(), missing);
        return new Outcome(Result.OK, fresh, List.copyOf(delivered.values()), missing);
    }

    private static Outcome fail(Result r) {
        return new Outcome(r, null, List.of(), List.of());
    }

    private boolean acquire(UUID sender, int count) {
        long now = this.clock.getAsLong();
        ArrayDeque<Long> times = this.history.computeIfAbsent(sender, k -> new ArrayDeque<>());
        while (!times.isEmpty() && now - times.peekFirst() >= HOUR_MS) times.removeFirst();
        if (times.size() + count > Math.max(0, this.maxPerHour.getAsInt())) return false;
        for (int i = 0; i < count; i++) times.addLast(now);
        return true;
    }

    /**
     * Drops the sender's history once it has all expired. Called when a player disconnects: the recent entries must
     * stay, or relogging would reset the per-hour limit.
     */
    public void forget(UUID player) {
        ArrayDeque<Long> times = this.history.get(player);
        if (times == null) return;
        long now = this.clock.getAsLong();
        while (!times.isEmpty() && now - times.peekFirst() >= HOUR_MS) times.removeFirst();
        if (times.isEmpty()) this.history.remove(player);
    }

    /** Frees the history of every sender whose entries have all expired (cheap; called now and then). */
    public void pruneExpired() {
        long now = this.clock.getAsLong();
        this.history.values().removeIf(t -> {
            while (!t.isEmpty() && now - t.peekFirst() >= HOUR_MS) t.removeFirst();
            return t.isEmpty();
        });
    }

    public int trackedSenders() {
        return this.history.size();
    }

    /**
     * Builds the waypoint a client sends to share a local one: the name is cut to 32 characters and stripped of control
     * characters, the icon to 4, and the colour masked; null if it still cannot be sent (empty name, dimension id too
     * long). Without this the packet would not even encode (strings have hard caps) and the client would be kicked.
     */
    public static @Nullable Remote forSending(String name, int x, int y, int z, String dimension, int color, @Nullable String icon) {
        if (name == null || dimension == null || dimension.length() > 64) return null;
        StringBuilder n = new StringBuilder();
        for (int i = 0; i < name.length() && n.length() < MAX_NAME; i++) {
            char c = name.charAt(i);
            if (!hasControl(String.valueOf(c))) n.append(c);
        }
        String clean = n.toString().strip();
        if (clean.isEmpty()) return null;
        String ic = icon == null ? "" : icon;
        if (ic.length() > 4 || hasControl(ic)) ic = "";
        return new Remote("share", clean, x, y, z, dimension, color & 0xFFFFFF, ic);
    }

    /**
     * Returns a cleaned copy of {@code r}, or null if it is not acceptable: name 1..32 chars without control
     * characters or section signs (chat colour codes), coordinates within +-30M (Y within +-4096), a dimension that exists, RGB color, short icon.
     */
    public static @Nullable Remote sanitize(@Nullable Remote r, Predicate<String> dimensionOk) {
        if (r == null || r.id() == null || r.name() == null || r.dimension() == null) return null;
        String name = r.name().strip();
        if (name.isEmpty() || name.length() > MAX_NAME || hasControl(name)) return null;
        if (!ID.matcher(r.id()).matches()) return null;
        if (Math.abs((long) r.x()) > MAX_XZ || Math.abs((long) r.z()) > MAX_XZ || Math.abs((long) r.y()) > MAX_Y) return null;
        if (r.dimension().length() > 64 || !r.dimension().matches("[a-z0-9_.-]+:[a-z0-9_./-]+") || !dimensionOk.test(r.dimension())) {
            return null;
        }
        String icon = r.icon() == null ? "" : r.icon();
        if (icon.length() > 4 || hasControl(icon)) return null;
        return new Remote(r.id(), name, r.x(), r.y(), r.z(), r.dimension(), r.color() & 0xFFFFFF, icon);
    }

    private static boolean hasControl(String s) {
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == '\u00a7' || c < 0x20 || c == 0x7f || (c >= 0x80 && c < 0xa0) || Character.isISOControl(c)) return true;
        }
        return false;
    }
}
