package dev.lumenmc.waypoints.api.remote;

/**
 * A waypoint that does not live in the player's own file: it comes from a server or from another mod. Read-only for the
 * player; they can only hide it.
 *
 * @param id        stable id inside its source (max 64 chars of {@code A-Za-z0-9_.:-})
 * @param name      shown name (max 32 chars)
 * @param dimension dimension id, e.g. {@code minecraft:overworld}
 * @param color     RGB
 * @param icon      short glyph (max 4 chars), may be empty
 */
public record Remote(String id, String name, int x, int y, int z, String dimension, int color, String icon) {
}
