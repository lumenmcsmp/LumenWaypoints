package dev.lumenmc.waypoints.server;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

/** Server settings at config/lumenwaypoints-server.json. */
public final class ServerConfig {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static ServerConfig instance = new ServerConfig();

    /** Players may share waypoints with each other (with the receiver's consent). */
    public boolean waypointSharing = true;
    /** Other mods may push server places to clients as waypoints (ServerWaypointsApi). */
    public boolean placesAsWaypoints = true;
    /** Max waypoint deliveries per sender per hour (each target counts as one). */
    public int maxSharesPerHour = 20;

    public static ServerConfig get() {
        return instance;
    }

    public static Path file() {
        return FabricLoader.getInstance().getConfigDir().resolve("lumenwaypoints-server.json");
    }

    public static void load() {
        Path file = file();
        try {
            if (Files.exists(file)) {
                ServerConfig loaded = GSON.fromJson(Files.readString(file), ServerConfig.class);
                if (loaded != null) instance = loaded;
            }
            Files.writeString(file, GSON.toJson(instance));
        } catch (IOException | RuntimeException e) {
            System.err.println("[LumenWaypoints] Could not read " + file + ": " + e);
        }
    }
}
