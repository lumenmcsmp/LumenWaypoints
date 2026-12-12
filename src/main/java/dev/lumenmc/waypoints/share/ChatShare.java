package dev.lumenmc.waypoints.share;

import dev.lumenmc.waypoints.Tr;
import dev.lumenmc.waypoints.data.Waypoint;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import org.jspecify.annotations.Nullable;

/**
 * Chat sharing. A waypoint travels as a readable line (see {@link ShareText}) inside a normal chat message, so it works
 * on any server and players without the mod just read it. Players with the mod also get a clickable "[+ Add]".
 */
public final class ChatShare {
    private ChatShare() {
    }

    /** Sends the waypoint to public chat, or privately with /msg when a player is given. */
    public static void send(Waypoint w, @Nullable String player) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.getConnection() == null) {
            return;
        }
        String text = ShareText.encode(w);
        if (text == null) {
            if (mc.player != null) mc.player.sendSystemMessage(Component.literal(Tr.s("ui.share_failed", w.name)));
        } else if (player == null || player.isBlank()) {
            mc.getConnection().sendChat(text);
        } else {
            mc.getConnection().sendCommand("msg " + player + " " + text);
        }
    }

    /** The clickable "[+ Add]" for a received share ({@code text} is {@link ShareText.Found#text()}). */
    public static MutableComponent addButton(String text) {
        return Component.literal(Tr.s("ui.add")).withStyle(Style.EMPTY
                .withColor(0x55FF55)
                .withClickEvent(new ClickEvent.RunCommand("lumenui waypoints addshared " + text))
                .withHoverEvent(new HoverEvent.ShowText(Component.literal(Tr.s("ui.save_this_waypoint")))));
    }

    /**
     * Shows a local line with the share and its add button, under a player chat message (those are signed and cannot
     * be changed; system messages get the button appended instead).
     */
    public static void offer(ShareText.Found found) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;
        String readable = ShareText.encode(found.waypoint());
        mc.player.sendSystemMessage(Component.literal(readable == null ? found.waypoint().name : readable)
                .withStyle(Style.EMPTY.withColor(found.waypoint().color))
                .append(Component.literal(" "))
                .append(addButton(found.text())));
    }
}
