package dev.lumenmc.waypoints.share;

import dev.lumenmc.waypoints.data.Dimensions;
import dev.lumenmc.waypoints.data.Waypoint;
import org.jspecify.annotations.Nullable;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The plain-text form of a shared waypoint, readable by anyone: {@code ⌂ Iron base · Overworld · 120, 64, -340}.
 * Pure text handling (no client classes), so the server uses it too.
 *
 * <p>The leading symbol is the waypoint's icon and also marks where the name starts, whatever prefix a chat format
 * puts before the message. The coordinates must end the message. A space right after an icon symbol inside a name is
 * sent as a non-breaking space, so the last "symbol + space" is always the start. The colour does not travel.
 * The old {@code [wp:...]} token (1.12 and earlier) is still understood.
 */
public final class ShareText {
    public static final int MAX_NAME = 32;
    private static final int MAX_XZ = 30_000_000;
    private static final int MAX_Y = 4096;
    private static final char NBSP = ' ';
    private static final String SYMBOLS = String.join("", Waypoint.ICONS);
    private static final String SEP = " · ";
    private static final String DIM_ID = "[a-z0-9_.-]+:[a-z0-9_./-]+";

    private static final Pattern LINE = Pattern.compile(
            "^.*([" + SYMBOLS + "]) (.+)" + SEP + "(Overworld|Nether|End|" + DIM_ID + ")" + SEP
                    + "(-?\\d{1,8}), (-?\\d{1,4}), (-?\\d{1,8})$");
    private static final Pattern TOKEN = Pattern.compile(
            "\\[wp:([^|\\]]{1,32})\\|(-?\\d{1,8})\\|(-?\\d{1,4})\\|(-?\\d{1,8})\\|([a-z0-9_:./-]{1,64})\\|([0-9a-fA-F]{6})\\|([^|\\]]{0,4})]");
    private static final Pattern FORMATTING = Pattern.compile("§[0-9a-fk-orA-FK-OR]");

    /** A share found in a chat line: the matched text (what the add button carries) and the waypoint it describes. */
    public record Found(String text, Waypoint waypoint) {
    }

    private ShareText() {
    }

    /** The readable line, or null if the waypoint cannot be written (bad dimension id or coordinates out of range). */
    public static @Nullable String encode(Waypoint w) {
        String dim = label(w.dimension);
        if (dim == null || !inRange(w.x, w.y, w.z)) return null;
        String icon = w.icon != null && w.icon.length() == 1 && SYMBOLS.contains(w.icon) ? w.icon : Waypoint.ICONS[0];
        StringBuilder name = new StringBuilder(cleanName(w.name));
        for (int i = 1; i < name.length(); i++) {
            if (name.charAt(i) == ' ' && SYMBOLS.indexOf(name.charAt(i - 1)) >= 0) name.setCharAt(i, NBSP);
        }
        return icon + " " + name + SEP + dim + SEP + w.x + ", " + w.y + ", " + w.z;
    }

    /** Finds a shared waypoint in a received chat line, or null. */
    public static @Nullable Found find(String message) {
        // Formatting codes are not visible, so parse what the player actually sees.
        String line = FORMATTING.matcher(message).replaceAll("").stripTrailing();
        if (line.length() > 1024) return null;
        Matcher m = LINE.matcher(line);
        if (m.matches()) {
            String name = m.group(2).replace(NBSP, ' ');
            Waypoint w = build(name, m.group(4), m.group(5), m.group(6), dimension(m.group(3)));
            if (w == null) return null;
            w.icon = m.group(1);
            return new Found(line.substring(m.start(1)), w);
        }
        m = TOKEN.matcher(line);
        if (!m.find()) return null;
        Waypoint w = build(m.group(1), m.group(2), m.group(3), m.group(4), Dimensions.fullName(m.group(5)));
        if (w == null || !w.dimension.matches(DIM_ID)) return null;
        w.color = Integer.parseInt(m.group(6), 16);
        String icon = m.group(7);
        w.icon = icon.isEmpty() || icon.chars().anyMatch(c -> forbidden(c)) ? Waypoint.ICONS[0] : icon;
        return new Found(m.group(), w);
    }

    public static @Nullable Waypoint decode(String text) {
        Found f = find(text);
        return f == null ? null : f.waypoint();
    }

    /**
     * A name safe to put in a chat message: no section signs, control or invisible direction characters (the server
     * kicks for some and the others can disguise text), at most {@link #MAX_NAME} chars without splitting a symbol.
     */
    static String cleanName(@Nullable String raw) {
        StringBuilder out = new StringBuilder();
        if (raw != null) {
            for (int i = 0; i < raw.length(); ) {
                int c = raw.codePointAt(i);
                i += Character.charCount(c);
                if (c == '\n' || c == '\t' || c == NBSP) c = ' ';
                if (forbidden(c)) continue;
                if (out.length() + Character.charCount(c) > MAX_NAME) break;
                out.appendCodePoint(c);
            }
        }
        String name = out.toString().strip();
        return name.isEmpty() ? "Waypoint" : name;
    }

    private static boolean forbidden(int c) {
        int type = Character.getType(c);
        return c == '§' || Character.isISOControl(c) || type == Character.FORMAT || type == Character.SURROGATE
                || type == Character.LINE_SEPARATOR || type == Character.PARAGRAPH_SEPARATOR;
    }

    private static @Nullable Waypoint build(String name, String x, String y, String z, String dimension) {
        if (name.isBlank() || name.length() > MAX_NAME || name.codePoints().anyMatch(ShareText::forbidden)
                || dimension.length() > 64) {
            return null;
        }
        int px = Integer.parseInt(x), py = Integer.parseInt(y), pz = Integer.parseInt(z); // digit counts bounded by the patterns
        return inRange(px, py, pz) ? new Waypoint(name.strip(), px, py, pz, dimension) : null;
    }

    private static boolean inRange(int x, int y, int z) {
        return Math.abs((long) x) <= MAX_XZ && Math.abs((long) y) <= MAX_Y && Math.abs((long) z) <= MAX_XZ;
    }

    private static @Nullable String label(@Nullable String dimension) {
        if (dimension == null || dimension.length() > 64 || !dimension.matches(DIM_ID)) return null;
        return switch (dimension) {
            case Dimensions.OVERWORLD -> "Overworld";
            case Dimensions.NETHER -> "Nether";
            case Dimensions.END -> "End";
            default -> dimension;
        };
    }

    private static String dimension(String label) {
        return switch (label) {
            case "Overworld" -> Dimensions.OVERWORLD;
            case "Nether" -> Dimensions.NETHER;
            case "End" -> Dimensions.END;
            default -> label;
        };
    }
}
