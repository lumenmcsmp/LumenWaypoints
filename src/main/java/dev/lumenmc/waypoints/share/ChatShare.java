package dev.lumenmc.waypoints.share;

import dev.lumenmc.waypoints.Tr;
import dev.lumenmc.waypoints.data.Dimensions;
import dev.lumenmc.waypoints.data.Waypoint;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.Style;
import org.jspecify.annotations.Nullable;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Chat sharing. A waypoint travels as a plain-text token inside a normal chat message, so it works on any server and
 * players without the mod just see readable text. Players with the mod get a clickable "[+ Add]" line.
 */
public final class ChatShare {
    private static final Pattern TOKEN = Pattern.compile(
            "\\[wp:([^|\\]]{1,32})\\|(-?\\d{1,8})\\|(-?\\d{1,4})\\|(-?\\d{1,8})\\|([a-z0-9_:./-]{1,64})\\|([0-9a-fA-F]{6})\\|([^|\\]]{0,4})]");

    private ChatShare() {
    }

    public static String encode(Waypoint w) {
        String name = w.name.replace('|', '_').replace(']', '_').replace('[', '_');
        if (name.length() > 32) name = name.substring(0, 32);
        return "[wp:" + name + "|" + w.x + "|" + w.y + "|" + w.z + "|" + Dimensions.shortName(w.dimension) + "|"
                + String.format("%06X", w.color & 0xFFFFFF) + "|" + w.icon + "]";
    }

    /** Parses the first token found in {@code text}. */
    public static @Nullable Waypoint decode(String text) {
        Matcher m = TOKEN.matcher(text);
        if (!m.find()) {
            return null;
        }
        try {
            Waypoint w = new Waypoint(m.group(1), Integer.parseInt(m.group(2)), Integer.parseInt(m.group(3)),
                    Integer.parseInt(m.group(4)), Dimensions.fullName(m.group(5)));
            w.color = Integer.parseInt(m.group(6), 16);
            w.icon = m.group(7).isEmpty() ? Waypoint.ICONS[0] : m.group(7);
            return w;
        } catch (NumberFormatException e) {
            return null;
        }
    }

    /** Sends the waypoint to public chat, or privately with /msg when a player is given. */
    public static void send(Waypoint w, @Nullable String player) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.getConnection() == null) {
            return;
        }
        String token = encode(w);
        if (player == null || player.isBlank()) {
            mc.getConnection().sendChat(token);
        } else {
            mc.getConnection().sendCommand("msg " + player + " " + token);
        }
    }

    /** Shows a local, clickable "add this waypoint" line for a received token. */
    public static void offer(Waypoint w, String token) {
        Component add = Component.literal(Tr.s("ui.add")).withStyle(Style.EMPTY
                .withColor(0x55FF55)
                .withClickEvent(new ClickEvent.RunCommand("lumenwaypoints addshared " + token))
                .withHoverEvent(new HoverEvent.ShowText(Component.literal(Tr.s("ui.save_this_waypoint")))));
        Component line = Component.literal("[LumenWaypoints] ")
                .withStyle(Style.EMPTY.withColor(0xAAAAAA))
                .append(Component.literal(w.icon + " " + w.name + " (" + w.x + ", " + w.y + ", " + w.z + ") ")
                        .withStyle(Style.EMPTY.withColor(w.color)))
                .append(add);
        Minecraft.getInstance().player.sendSystemMessage(line);
    }

    public static @Nullable String findToken(String text) {
        Matcher m = TOKEN.matcher(text);
        return m.find() ? m.group() : null;
    }
}
