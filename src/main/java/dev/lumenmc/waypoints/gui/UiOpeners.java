package dev.lumenmc.waypoints.gui;

import net.minecraft.client.gui.screens.Screen;

/** Builds the LumenUI screens. Only {@link UiGate} may call this, and only after checking LumenUI is installed. */
final class UiOpeners {
    static final int LIST = 0;
    static final int OPTIONS = 1;

    private UiOpeners() {
    }

    static Screen build(int kind, Screen parent) {
        return kind == OPTIONS ? OptionsScreen.create(parent) : WaypointListScreen.create();
    }
}
