package dev.lumenmc.waypoints;

import net.minecraft.client.resources.language.I18n;

/** Looks up the mod's texts in the language files (en_us / es_ar). */
public final class Tr {
    private Tr() {}

    public static String s(String key, Object... args) {
        return I18n.get("lumenwaypoints." + key, args);
    }
}
