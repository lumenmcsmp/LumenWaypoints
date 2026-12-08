package dev.lumenmc.waypoints.api;

/**
 * Implemented by a flight mod (such as OpenAutopilot) so LumenWaypoints can offer "Fly to" and "Stop" in its list.
 * Register the implementation as a Fabric entrypoint under the key {@code lumenwaypoints:flight}.
 */
public interface FlightController {
    /**
     * Fly to the given block coordinates of the player's current dimension: take off first if on the ground, and land at
     * the destination. Problems (no elytra, no fireworks...) are reported to the player by the implementation.
     */
    void flyTo(String name, int x, int z);

    /** True while a take-off, flight or landing started by this controller is in progress. */
    boolean isActive();

    /** Cancel whatever is in progress and give control back to the player. */
    void stop();
}
