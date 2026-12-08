package dev.lumenmc.waypoints.api;

import net.fabricmc.loader.api.FabricLoader;

import java.util.List;
import java.util.Optional;

/** Looks up the installed {@link FlightController} (entrypoint {@code lumenwaypoints:flight}), if any. */
public final class FlightControllers {
    public static final String ENTRYPOINT = "lumenwaypoints:flight";
    /** Pre-rename entrypoint key, still honoured. */
    public static final String LEGACY_ENTRYPOINT = "openwaypoints:flight";
    private static Optional<FlightController> cached;

    private FlightControllers() {
    }

    public static synchronized Optional<FlightController> get() {
        if (cached == null) {
            List<FlightController> all = new java.util.ArrayList<>(
                    FabricLoader.getInstance().getEntrypoints(ENTRYPOINT, FlightController.class));
            // Compat: OpenAutopilot (not yet renamed) still registers under the old key and old interface.
            all.addAll(FabricLoader.getInstance().getEntrypoints(LEGACY_ENTRYPOINT, FlightController.class));
            cached = all.stream().findFirst();
        }
        return cached;
    }
}
