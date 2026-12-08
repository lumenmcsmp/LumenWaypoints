package dev.lumenmc.waypoints;

import dev.lumenmc.waypoints.data.ModConfig;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

class MigrationTest {
    @TempDir
    Path cfg;

    @Test
    void copiesOldFolderOnceAndKeepsIt() throws Exception {
        Path old = cfg.resolve("openwaypoints");
        Files.createDirectories(old.resolve("worlds"));
        Files.writeString(old.resolve("config.json"), "{\"showBeam\":false}");
        Files.writeString(old.resolve("worlds/w.json"), "{}");

        assertTrue(ModConfig.migrateLegacy(cfg));
        assertEquals("{\"showBeam\":false}", Files.readString(cfg.resolve("lumenwaypoints/config.json")));
        assertTrue(Files.exists(cfg.resolve("lumenwaypoints/worlds/w.json")));
        assertTrue(Files.exists(old.resolve("config.json")), "old folder must stay");

        Files.writeString(cfg.resolve("lumenwaypoints/config.json"), "new");
        assertFalse(ModConfig.migrateLegacy(cfg), "second run must not copy again");
        assertEquals("new", Files.readString(cfg.resolve("lumenwaypoints/config.json")));
    }

    @Test
    void noOldFolderIsNoop() throws Exception {
        assertFalse(ModConfig.migrateLegacy(cfg));
        assertFalse(Files.exists(cfg.resolve("lumenwaypoints")));
    }
}
