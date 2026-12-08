package dev.lumenmc.waypoints.data;

import java.io.IOException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

/** File helpers that never lose what the player has: writes go through a temp file, unreadable files are kept aside. */
public final class SafeFiles {
    private SafeFiles() {
    }

    /** Writes {@code text} to a temp file next to {@code target} and moves it over, so a crash cannot leave half a file. */
    public static void write(Path target, String text) throws IOException {
        Path dir = target.toAbsolutePath().getParent();
        Files.createDirectories(dir);
        Path tmp = dir.resolve(target.getFileName() + ".tmp");
        Files.writeString(tmp, text);
        try {
            Files.move(tmp, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } catch (AtomicMoveNotSupportedException e) {
            Files.move(tmp, target, StandardCopyOption.REPLACE_EXISTING);
        }
    }

    /**
     * Copies a file the mod could not parse to {@code <name>.corrupt-<timestamp>} (the original stays), so the next
     * save does not destroy the only copy of what the player wrote. Returns the copy, or null if it failed.
     */
    public static Path keepBroken(Path file) {
        Path copy = file.resolveSibling(file.getFileName() + ".corrupt-"
                + LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss-SSS")));
        try {
            Files.copy(file, copy, StandardCopyOption.REPLACE_EXISTING);
            System.err.println("[LumenWaypoints] " + file + " is not valid JSON; a copy was kept at " + copy);
            return copy;
        } catch (IOException e) {
            System.err.println("[LumenWaypoints] Could not keep a copy of the broken " + file + ": " + e);
            return null;
        }
    }
}
