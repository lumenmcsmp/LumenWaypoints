package dev.lumenmc.waypoints.data;

import java.util.UUID;

/** A single waypoint. Plain fields so Gson can (de)serialize it directly. */
public class Waypoint {
    public static final String[] ICONS = {"●", "★", "♥", "⌂", "⚑", "☠", "⚔", "✦"};
    public static final int[] COLORS = {
            0xFF5555, 0xFFAA00, 0xFFFF55, 0x55FF55, 0x55FFFF, 0x5555FF, 0xFF55FF, 0xFFFFFF
    };

    public String id = UUID.randomUUID().toString();
    public String name = "Waypoint";
    public int x;
    public int y;
    public int z;
    /** Dimension id, e.g. {@code minecraft:overworld}. */
    public String dimension = "minecraft:overworld";
    /** RGB color. */
    public int color = COLORS[0];
    public String icon = ICONS[0];
    /** Optional item/block registry id (e.g. minecraft:diamond) used as icon instead of {@link #icon}. */
    public String item;
    /** Folder id or null for "no folder". */
    public String folderId;
    public boolean visible = true;
    public long createdAt = System.currentTimeMillis();
    /** True for a read-only waypoint from a server or another mod (never saved to the player's file). */
    public transient boolean remote;
    public transient String sourceId;
    public transient String remoteId;
    public transient String sourceName;

    public Waypoint() {
    }

    public Waypoint(String name, int x, int y, int z, String dimension) {
        this.name = name;
        this.x = x;
        this.y = y;
        this.z = z;
        this.dimension = dimension;
    }

    public Waypoint copy() {
        Waypoint w = new Waypoint(this.name, this.x, this.y, this.z, this.dimension);
        w.id = this.id;
        w.color = this.color;
        w.icon = this.icon;
        w.item = this.item;
        w.folderId = this.folderId;
        w.visible = this.visible;
        w.createdAt = this.createdAt;
        return w;
    }
}
