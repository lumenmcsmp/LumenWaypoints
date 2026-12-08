package dev.lumenmc.waypoints.gui;

import dev.lumenmc.waypoints.Tr;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.AlertScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/**
 * The only door to the screens. LumenUI is a recommended (not required) dependency, so nothing outside the gui package
 * may touch a LumenUI class directly: this class has no LumenUI types, checks the mod is there, and shows a plain
 * vanilla message instead of crashing when it is missing or too old. Keep it free of LumenUI references (even in
 * signatures), since the JVM would load them while verifying this class.
 */
public final class UiGate {
    private UiGate() {
    }

    public static boolean available() {
        return FabricLoader.getInstance().isModLoaded("lumenui");
    }

    /** Opens the waypoint list, or the "needs LumenUI" message. */
    public static void openList() {
        Minecraft mc = Minecraft.getInstance();
        mc.setScreenAndShow(build(UiOpeners.LIST, mc.gui.screen()));
    }

    /** The options screen (ModMenu entry), or the "needs LumenUI" message. */
    public static Screen options(Screen parent) {
        return build(UiOpeners.OPTIONS, parent);
    }

    private static Screen build(int kind, Screen parent) {
        if (available()) {
            try {
                return UiOpeners.build(kind, parent);
            } catch (LinkageError e) {
                System.err.println("[LumenWaypoints] LumenUI is installed but does not match (need 0.3.0 or newer): " + e);
            }
        }
        return missing(parent);
    }

    public static Screen missing(Screen parent) {
        Minecraft mc = Minecraft.getInstance();
        return new AlertScreen(() -> mc.setScreenAndShow(parent), Component.literal("LumenWaypoints"),
                Component.literal(Tr.s("ui.needs_lumenui")));
    }
}
