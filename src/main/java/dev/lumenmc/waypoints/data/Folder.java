package dev.lumenmc.waypoints.data;

import java.util.UUID;

public class Folder {
    public String id = UUID.randomUUID().toString();
    public String name = "Folder";
    /** Dimension this folder belongs to; null only in files written before 1.6 (migrated on load). */
    public String dimension;
    /** RGB colour of the folder header, 0 = default. */
    public int color;

    public Folder() {
    }

    public Folder(String name) {
        this.name = name;
    }

    public Folder(String name, String dimension) {
        this.name = name;
        this.dimension = dimension;
    }
}
