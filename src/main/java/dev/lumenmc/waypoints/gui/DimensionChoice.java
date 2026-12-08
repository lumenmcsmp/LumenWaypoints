package dev.lumenmc.waypoints.gui;

import dev.lumenmc.waypoints.Tr;
import dev.lumenmc.waypoints.data.Dimensions;
import dev.lumenmc.ui.widget.Dropdown;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;

/** Dimension filter values shared by the list and the editor: "here", "all" or a dimension id. */
final class DimensionChoice {
    private DimensionChoice() {
    }

    static String label(String value) {
        return switch (value) {
            case "here" -> Tr.s("ui.current");
            case "all" -> Tr.s("ui.all_dimensions");
            case Dimensions.OVERWORLD -> Tr.s("ui.overworld");
            case Dimensions.NETHER -> Tr.s("ui.nether");
            case Dimensions.END -> Tr.s("ui.end");
            default -> Dimensions.shortName(value);
        };
    }

    static List<Dropdown.Option<String>> options(boolean withHere) {
        List<Dropdown.Option<String>> out = new ArrayList<>();
        if (withHere) out.add(new Dropdown.Option<>(Component.literal(Tr.s("ui.current_dimension")), "here"));
        for (String d : new String[]{Dimensions.OVERWORLD, Dimensions.NETHER, Dimensions.END}) {
            out.add(new Dropdown.Option<>(Component.literal(label(d)), d));
        }
        if (withHere) out.add(new Dropdown.Option<>(Component.literal(Tr.s("ui.all_dimensions")), "all"));
        return out;
    }
}
