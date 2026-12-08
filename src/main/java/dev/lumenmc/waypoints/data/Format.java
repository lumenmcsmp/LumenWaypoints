package dev.lumenmc.waypoints.data;

import java.util.Locale;

public final class Format {
    private Format() {
    }

    public static String distance(double blocks, ModConfig.DistanceFormat format) {
        if (format == ModConfig.DistanceFormat.AUTO && blocks >= 1000) {
            return String.format(Locale.ROOT, "%.1fkm", blocks / 1000.0);
        }
        return Math.round(blocks) + "m";
    }
}
