package dev.lumenmc.waypoints.gui;

import dev.lumenmc.waypoints.Tr;
import dev.lumenmc.waypoints.data.ModConfig;
import dev.lumenmc.ui.config.ConfigBuilder;
import dev.lumenmc.ui.logic.SliderMapping;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.List;

/** Options screen, opened from Mod Menu or from the waypoint list. Built with LumenUI. */
public final class OptionsScreen {
    private OptionsScreen() {
    }

    private static Component blocks(double v) {
        return Component.literal(v == 0 ? Tr.s("ui.off") : Tr.s("ui.blocks", (int) v));
    }

    private static Component times(double v) {
        return Component.literal(String.format("%.2fx", v));
    }

    public static Screen create(Screen parent) {
        ModConfig c = ModConfig.get();
        return ConfigBuilder.create(Tr.s("ui.lumenwaypoints_options"))
                .onSave(ModConfig::save)
                .section(Tr.s("ui.in_the_world"))
                .toggle(Tr.s("ui.beam"), () -> c.showBeam, v -> c.showBeam = v, true)
                .toggle(Tr.s("ui.block_outline"), () -> c.showBlockOutline, v -> c.showBlockOutline = v, true)
                .toggle(Tr.s("ui.name_label"), () -> c.showLabel, v -> c.showLabel = v, true)
                .toggle(Tr.s("ui.icon_or_item"), () -> c.showIcon, v -> c.showIcon = v, true)
                .toggle(Tr.s("ui.show_distance_in_label"), () -> c.showDistance, v -> c.showDistance = v, true)
                .toggle(Tr.s("ui.show_coordinates_in_label"), () -> c.showCoordsInLabel, v -> c.showCoordsInLabel = v, false)
                .toggle(Tr.s("ui.see_outline_through_blocks"), () -> c.outlineThroughBlocks, v -> c.outlineThroughBlocks = v, true)
                .toggle(Tr.s("ui.see_label_through_blocks"), () -> c.labelThroughBlocks, v -> c.labelThroughBlocks = v, true)
                .toggle(Tr.s("ui.see_icon_through_blocks"), () -> c.iconThroughBlocks, v -> c.iconThroughBlocks = v, false)
                .section(Tr.s("ui.size_and_style"))
                .slider(Tr.s("ui.text_size"), SliderMapping.centered(0.1, 1.0, 4.0, 0.05), () -> c.labelScale,
                        v -> c.labelScale = (float) v, 1.0, OptionsScreen::times)
                .slider(Tr.s("ui.icon_size"), SliderMapping.centered(0.1, 1.0, 4.0, 0.05), () -> c.iconScale,
                        v -> c.iconScale = (float) v, 1.0, OptionsScreen::times)
                .choice(Tr.s("ui.text_style"), List.of(ModConfig.Boldness.values()), () -> c.textBoldness, v -> c.textBoldness = v,
                        ModConfig.Boldness.NORMAL, b -> Component.literal(switch (b) {
                            case NORMAL -> Tr.s("ui.normal");
                            case BOLD -> Tr.s("ui.bold");
                            case EXTRA -> Tr.s("ui.extra_bold");
                        }))
                .choice(Tr.s("ui.distance_units"), List.of(ModConfig.DistanceFormat.values()), () -> c.distanceFormat,
                        v -> c.distanceFormat = v, ModConfig.DistanceFormat.METERS, f -> Component.literal(f == ModConfig.DistanceFormat.METERS ? Tr.s("ui.meters") : Tr.s("ui.auto_m_or_km")))
                .section(Tr.s("ui.hide_by_distance"))
                .slider(Tr.s("ui.hide_waypoints_farther_than"), SliderMapping.linear(0, 10000, 100), () -> c.renderDistance,
                        v -> c.renderDistance = (int) v, 0, OptionsScreen::blocks)
                // Inverted: the right end is Off; further left hides waypoints closer than a longer distance.
                .slider(Tr.s("ui.hide_waypoints_closer_than"), SliderMapping.inverted(0, 500, 5), () -> c.hideNearbyDistance,
                        v -> c.hideNearbyDistance = (int) v, 0, OptionsScreen::blocks)
                .section(Tr.s("ui.dimensions"))
                .toggle(Tr.s("ui.show_overworld_and_nether_waypoints_in_each_othe"), () -> c.convertDimensions, v -> c.convertDimensions = v, false)
                .build(parent);
    }
}
