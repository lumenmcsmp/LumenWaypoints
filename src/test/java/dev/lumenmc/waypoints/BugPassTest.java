package dev.lumenmc.waypoints;

import com.google.gson.Gson;
import dev.lumenmc.waypoints.api.remote.Remote;
import dev.lumenmc.waypoints.api.remote.RemoteWaypointSource;
import dev.lumenmc.waypoints.data.Dimensions;
import dev.lumenmc.waypoints.data.ModConfig;
import dev.lumenmc.waypoints.data.Waypoint;
import dev.lumenmc.waypoints.data.WaypointStore;
import dev.lumenmc.waypoints.net.ShareWaypointPayload;
import dev.lumenmc.waypoints.remote.RemoteWaypoints;
import dev.lumenmc.waypoints.server.ShareLogic;
import io.netty.buffer.Unpooled;
import net.minecraft.core.RegistryAccess;
import net.minecraft.network.RegistryFriendlyByteBuf;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;

import static org.junit.jupiter.api.Assertions.*;

/** Regression tests for the 1.12.2 bug pass. */
class BugPassTest {
    @TempDir
    Path tmp;

    @AfterEach
    void unload() {
        WaypointStore.get().unload();
    }

    // ---- player file corruption ------------------------------------------------------------------------------------

    @Test
    void brokenWaypointFileIsKeptAsideBeforeTheNextSaveOverwritesIt() throws Exception {
        Path file = tmp.resolve("worlds/w.json");
        Files.createDirectories(file.getParent());
        String broken = "{\"waypoints\":[{\"name\":\"Base\",\"x\":1,"; // truncated by a crash
        Files.writeString(file, broken);

        WaypointStore.get().load("w", file);
        WaypointStore.get().add(new Waypoint("New", 1, 2, 3, Dimensions.OVERWORLD)); // saves over the file

        try (var files = Files.list(file.getParent())) {
            var copies = files.filter(p -> p.getFileName().toString().contains(".corrupt-")).toList();
            assertEquals(1, copies.size(), "the unreadable file must be kept");
            assertEquals(broken, Files.readString(copies.get(0)));
        }
    }

    @Test
    void foreignFileWithNullsLoadsAndImportsWithoutNpe() throws Exception {
        Path file = tmp.resolve("w.json");
        Files.writeString(file, "{\"waypoints\":[null,{\"x\":5},{\"name\":\"A\",\"dimension\":null,\"icon\":null,\"id\":null}],"
                + "\"folders\":[null,{\"name\":null}]}");
        WaypointStore.get().load("w", file);
        var list = WaypointStore.get().waypoints();
        assertEquals(2, list.size());
        for (Waypoint w : list) {
            assertNotNull(w.name);
            assertNotNull(w.dimension);
            assertNotNull(w.icon);
            assertNotNull(w.id);
        }
        Path in = tmp.resolve("in.json");
        Files.writeString(in, "{\"waypoints\":[null,{\"x\":9,\"name\":null,\"dimension\":null}]}");
        assertEquals(1, WaypointStore.get().importFrom(in));
        assertEquals(3, WaypointStore.get().waypoints().size());
    }

    @Test
    void saveIsAtomicNoTempFileLeftBehind() throws Exception {
        Path file = tmp.resolve("worlds/w.json");
        WaypointStore.get().load("w", file);
        WaypointStore.get().add(new Waypoint("A", 1, 2, 3, Dimensions.OVERWORLD));
        assertTrue(Files.readString(file).contains("\"A\""));
        try (var files = Files.list(file.getParent())) {
            assertEquals(List.of("w.json"), files.map(p -> p.getFileName().toString()).toList());
        }
    }

    @Test
    void handEditedConfigWithNullsAndBadValuesIsNormalized() {
        ModConfig c = new Gson().fromJson("{\"distanceFormat\":\"KILOMETERS\",\"textBoldness\":null,\"collapsedFolders\":null,"
                + "\"hiddenRemoteSources\":null,\"labelScale\":0,\"iconScale\":-3,\"renderDistance\":-5}", ModConfig.class);
        c.normalize();
        assertEquals(ModConfig.DistanceFormat.METERS, c.distanceFormat);
        assertEquals(ModConfig.Boldness.NORMAL, c.textBoldness);
        assertNotNull(c.collapsedFolders);
        assertNotNull(c.hiddenRemoteSources);
        assertEquals(1.0f, c.labelScale);
        assertEquals(1.0f, c.iconScale);
        assertEquals(0, c.renderDistance);
    }

    @Test
    void interruptedMigrationIsRetriedNotLeftHalfDone() throws Exception {
        Path cfg = tmp.resolve("config");
        Files.createDirectories(cfg.resolve("openwaypoints"));
        Files.writeString(cfg.resolve("openwaypoints/config.json"), "{}");
        Files.createDirectories(cfg.resolve("lumenwaypoints.migrating"));
        Files.writeString(cfg.resolve("lumenwaypoints.migrating/stale.json"), "left over from a crash");
        assertTrue(ModConfig.migrateLegacy(cfg));
        assertTrue(Files.exists(cfg.resolve("lumenwaypoints/config.json")));
        assertFalse(Files.exists(cfg.resolve("lumenwaypoints/stale.json")));
        assertFalse(Files.exists(cfg.resolve("lumenwaypoints.migrating")));
        assertTrue(Files.exists(cfg.resolve("openwaypoints/config.json")), "the old folder stays");
    }

    // ---- remote sources --------------------------------------------------------------------------------------------

    @Test
    void brokenEntriesFromAThirdPartySourceAreSkippedNotThrownEveryFrame() {
        RemoteWaypoints store = new RemoteWaypoints();
        List<Remote> list = new ArrayList<>(Arrays.asList(null,
                new Remote("a", "Ok", 1, 2, 3, Dimensions.OVERWORLD, 0, ""),
                new Remote("b", null, 1, 2, 3, Dimensions.OVERWORLD, 0, ""),
                new Remote("c", "NoDim", 1, 2, 3, null, 0, ""),
                new Remote(null, "NoId", 1, 2, 3, Dimensions.OVERWORLD, 0, ""),
                new Remote("d", "NoIcon", 1, 2, 3, Dimensions.OVERWORLD, 0, null)));
        store.register(new RemoteWaypointSource() {
            public String id() { return "mod:x"; }
            public String displayName() { return "X"; }
            public List<Remote> waypoints() { return list; }
        });
        var all = store.allAsWaypoints();
        assertEquals(1, all.size());
        assertEquals("Ok", all.get(0).name);
    }

    // ---- sharing ---------------------------------------------------------------------------------------------------

    @Test
    void reconnectingDoesNotResetTheHourlyLimit() {
        AtomicLong now = new AtomicLong(1_000_000);
        ShareLogic logic = new ShareLogic(() -> true, () -> 2, now::get);
        UUID me = UUID.randomUUID();
        Remote w = new Remote("share", "Base", 1, 2, 3, "minecraft:overworld", 0, "");
        java.util.function.Function<String, String> online = t -> t;
        var p = new ShareWaypointPayload(w, List.of("Ana", "Bob"));
        assertEquals(ShareLogic.Result.OK, logic.process(me, "Lei", p, online, d -> true).result());
        logic.forget(me); // what a disconnect does
        assertEquals(ShareLogic.Result.RATE_LIMITED, logic.process(me, "Lei", p, online, d -> true).result());
        now.addAndGet(3_600_001);
        logic.forget(me);
        assertEquals(0, logic.trackedSenders(), "expired history is freed");
    }

    @Test
    void sectionSignsAreRefusedInNames() {
        Remote spoof = new Remote("a", "§aFree diamonds", 1, 2, 3, "minecraft:overworld", 0, "");
        assertNull(ShareLogic.sanitize(spoof, d -> true));
    }

    @Test
    void whatTheClientSendsAlwaysEncodes() {
        String longName = "x".repeat(80);
        Remote r = ShareLogic.forSending(longName, 1, 2, 3, Dimensions.OVERWORLD, 0xFF00FF, "toolongicon");
        assertNotNull(r);
        assertEquals(32, r.name().length());
        assertEquals("", r.icon());
        RegistryFriendlyByteBuf buf = new RegistryFriendlyByteBuf(Unpooled.buffer(), RegistryAccess.EMPTY);
        assertDoesNotThrow(() -> ShareWaypointPayload.CODEC.encode(buf, new ShareWaypointPayload(r, List.of("Ana"))));
        assertNotNull(ShareLogic.sanitize(r, d -> true), "and the server accepts it");
        assertNull(ShareLogic.forSending("  \n ", 1, 2, 3, Dimensions.OVERWORLD, 0, "x"));
        assertNull(ShareLogic.forSending("A", 1, 2, 3, "a:" + "b".repeat(70), 0, "x"));
        assertEquals("AB", ShareLogic.forSending("A\nB", 1, 2, 3, Dimensions.OVERWORLD, 0, "x").name());
    }

    // ---- the client loads without LumenUI --------------------------------------------------------------------------

    /** Loads our classes in a loader that cannot see LumenUI, like a client that skipped the recommended mod. */
    private static final class NoLumenUiLoader extends ClassLoader {
        NoLumenUiLoader(ClassLoader parent) {
            super(parent);
        }

        @Override
        protected Class<?> loadClass(String name, boolean resolve) throws ClassNotFoundException {
            if (name.startsWith("dev.lumenmc.ui.")) throw new ClassNotFoundException(name);
            if (name.startsWith("dev.lumenmc.waypoints.")) {
                synchronized (getClassLoadingLock(name)) {
                    Class<?> c = findLoadedClass(name);
                    if (c == null) {
                        try (InputStream in = getParent().getResourceAsStream(name.replace('.', '/') + ".class")) {
                            if (in == null) throw new ClassNotFoundException(name);
                            byte[] bytes = in.readAllBytes();
                            c = defineClass(name, bytes, 0, bytes.length);
                        } catch (java.io.IOException e) {
                            throw new ClassNotFoundException(name, e);
                        }
                    }
                    return c;
                }
            }
            return super.loadClass(name, resolve);
        }
    }

    @Test
    void clientEntrypointsLoadAndVerifyWithoutLumenUi() throws Exception {
        ClassLoader loader = new NoLumenUiLoader(getClass().getClassLoader());
        assertThrows(ClassNotFoundException.class, () -> Class.forName("dev.lumenmc.ui.screen.ListScreen", false, loader),
                "the loader must really hide LumenUI");
        for (String cls : List.of("dev.lumenmc.waypoints.LumenWaypointsClient", "dev.lumenmc.waypoints.ModMenuIntegration",
                "dev.lumenmc.waypoints.gui.UiGate", "dev.lumenmc.waypoints.command.WaypointCommands",
                "dev.lumenmc.waypoints.client.ClientNet")) {
            assertDoesNotThrow(() -> Class.forName(cls, true, loader), cls);
        }
    }
}
