package dev.lumenmc.waypoints;

import dev.lumenmc.waypoints.api.remote.Remote;
import dev.lumenmc.waypoints.data.Dimensions;
import dev.lumenmc.waypoints.data.Waypoint;
import dev.lumenmc.waypoints.net.SharedWaypointPayload;
import dev.lumenmc.waypoints.share.ShareText;
import net.minecraft.network.chat.Component;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.*;

class ShareTextTest {
    private static Waypoint wp(String name, String dim) {
        return new Waypoint(name, 120, 64, -340, dim);
    }

    private static void assertRoundTrip(Waypoint w, String prefix) {
        String line = ShareText.encode(w);
        assertNotNull(line, w.name);
        ShareText.Found f = ShareText.find(prefix + line);
        assertNotNull(f, prefix + line);
        assertEquals(line, f.text());
        assertEquals(w.name, f.waypoint().name, line);
        assertEquals(w.dimension, f.waypoint().dimension, line);
        assertEquals(w.x, f.waypoint().x);
        assertEquals(w.y, f.waypoint().y);
        assertEquals(w.z, f.waypoint().z);
        assertEquals(w.icon, f.waypoint().icon);
    }

    @Test
    void readableForm() {
        Waypoint w = wp("Base de hierro", Dimensions.OVERWORLD);
        w.icon = "⌂";
        assertEquals("⌂ Base de hierro · Overworld · 120, 64, -340", ShareText.encode(w));
    }

    @Test
    void roundTripsThroughAnyChatDecoration() {
        String[] names = {"Base", "v1.2, casa", "A · Nether · 1, 2, 3", "· · ·", "★ estrella", "x ★ · End", "casa ★", "●", "● ● ●",
                "Ñandú 農場 😀", "[wp:x|1|2|3|a|FFFFFF|]", "<Ana> hola: [x] | y", "a  b", "0123456789012345678901234567890★"};
        String[] dims = {Dimensions.OVERWORLD, Dimensions.NETHER, Dimensions.END, "minecraft:custom", "some_mod:deep/dark.2-x"};
        String[] prefixes = {"", "<Ana> ", "Ana whispers to you: ", "[★ VIP] ● Ana » ", "Ana: look · Overworld · 1, 2, 3 and "};
        for (String name : names) {
            for (String dim : dims) {
                for (String prefix : prefixes) {
                    for (String icon : Waypoint.ICONS) {
                        Waypoint w = wp(name, dim);
                        w.icon = icon;
                        assertRoundTrip(w, prefix);
                    }
                }
            }
        }
    }

    @Test
    void randomNamesRoundTrip() {
        String alphabet = " ·,.:★●abÑ|[]-1";
        Random random = new Random(7);
        for (int i = 0; i < 20_000; i++) {
            StringBuilder n = new StringBuilder("n");
            for (int j = random.nextInt(24); j > 0; j--) n.append(alphabet.charAt(random.nextInt(alphabet.length())));
            n.append('z');
            assertRoundTrip(wp(n.toString(), Dimensions.END), "<Ana> ");
        }
    }

    @Test
    void ordinaryChatWithCoordinatesGetsNoButton() {
        for (String text : List.of(
                "<Ana> base at 120, 64, -340",
                "<Ana> Base de hierro · Overworld · 120, 64, -340",
                "<Ana> ⌂ Base · Overworld · 120 64 -340",
                "<Ana> ⌂ Base · overworld · 120, 64, -340",
                "<Ana> ⌂ Base - Overworld - 120, 64, -340",
                "<Ana> ⌂ Base · Overworld · 120, 64, -340 come here",
                "<Ana> ⌂ Base · Overworld · 120, 64",
                "<Ana> ⌂Base · Overworld · 120, 64, -340",
                "<Ana> ⌂ · Overworld · 120, 64, -340",
                "<Ana> ⌂ Base · Overworld · 99999999, 64, 0",
                "<Ana> ⌂ Base · Overworld · 0, 9999, 0",
                "<Ana> ⌂ " + "n".repeat(33) + " · Overworld · 1, 2, 3",
                "<Ana> ⌂ ev‮il · Overworld · 1, 2, 3",
                "<Ana> ⌂ ev\u0007il · Overworld · 1, 2, 3",
                "<Ana> ⌂ ev§il · Overworld · 1, 2, 3§")) {
            assertNull(ShareText.find(text), text);
        }
    }

    @Test
    void formattingCodesParseAsWhatIsSeen() {
        ShareText.Found f = ShareText.find("§7<Ana> §r⌂ Ba§kse · Overworld · 1, 2, 3§r");
        assertNotNull(f);
        assertEquals("Base", f.waypoint().name);
        assertFalse(f.text().contains("§"));
    }

    @Test
    void sentTextIsSafeAndShort() {
        Waypoint w = new Waypoint("§cRed\nline\u0000‮ " + "😀".repeat(40), -30_000_000, -4096, 30_000_000,
                "a".repeat(30) + ":" + "b".repeat(33));
        w.icon = "§k";
        String line = ShareText.encode(w);
        assertNotNull(line);
        assertTrue(line.startsWith("● cRed line "), line);
        assertTrue(line.length() <= 200, "chat limit is 256 including /msg <name>: " + line.length());
        assertTrue(line.chars().noneMatch(c -> c == '§' || c < 0x20 || c == 0x202E));
        assertTrue(line.codePoints().noneMatch(c -> c >= 0xD800 && c <= 0xDFFF), "no half symbols");
        assertNotNull(ShareText.decode(line));
        assertNull(ShareText.encode(wp("a", "Not A Dimension")));
        assertNull(ShareText.encode(new Waypoint("a", 40_000_000, 0, 0, Dimensions.OVERWORLD)));
        assertEquals("Waypoint", ShareText.decode(ShareText.encode(wp("\u0001", Dimensions.OVERWORLD))).name);
    }

    @Test
    void oldTokenIsStillAccepted() {
        ShareText.Found f = ShareText.find("<Ana> look [wp:Base|123|-64|-4567|the_nether|55FF55|★] cool");
        assertNotNull(f);
        assertEquals("[wp:Base|123|-64|-4567|the_nether|55FF55|★]", f.text());
        assertEquals("Base", f.waypoint().name);
        assertEquals(Dimensions.NETHER, f.waypoint().dimension);
        assertEquals(0x55FF55, f.waypoint().color);
        assertEquals("★", f.waypoint().icon);
        assertNull(ShareText.find("[wp:x|a|b|c|d|e|f]"));
        assertNull(ShareText.find("hello"));
    }

    @Test
    void serverDeliversReadableTextToPlayersWithoutTheMod() {
        Remote r = new Remote("id", "Iron base", 120, 64, -340, Dimensions.OVERWORLD, 0x55FF55, "⌂");
        List<SharedWaypointPayload> payloads = new ArrayList<>();
        List<Component> chat = new ArrayList<>();
        LumenWaypointsMain.deliver("Ana", r, false, payloads::add, chat::add);
        assertTrue(payloads.isEmpty());
        assertEquals("Ana: ⌂ Iron base · Overworld · 120, 64, -340", chat.getFirst().getString());
        LumenWaypointsMain.deliver("Ana", r, true, payloads::add, chat::add);
        assertEquals(1, payloads.size());
        assertEquals(1, chat.size());
    }
}
