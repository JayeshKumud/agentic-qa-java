package com.agenticqa.core;

import com.agenticqa.Config;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

/**
 * Empties the folders in cleanup.folders before a run, so reports and logs show only the new run
 * (off with -Dcleanup.beforeRun=false). Cucumber rerun files are kept.
 */
public final class RunCleaner {

    /** Utility class, not instantiable. */
    private RunCleaner() {}

    /** Empties the configured folders, if cleanup is on; returns the folders emptied. */
    public static List<Path> clean() {
        if (!Config.isCleanupBeforeRun()) {
            System.out.println("[CLEANUP] off (cleanup.beforeRun=false): reports of earlier runs are kept");
            return List.of();
        }
        List<Path> keep = rerunFiles(System.getProperty("cucumber.features"));
        List<Path> cleaned = new ArrayList<>();
        for (String folder : Config.getCleanupFolders()) {
            Path path = Paths.get(folder).normalize();
            if (isUnsafe(path)) {
                throw new IllegalStateException("cleanup.folders may only name folders inside the project, not '"
                        + folder + "'");
            }
            if (Files.exists(path)) {
                emptyFolder(path, keep);
                cleaned.add(path);
            }
        }
        System.out.println("[CLEANUP] emptied before the run: " + (cleaned.isEmpty() ? "nothing to clean" : cleaned));
        return cleaned;
    }

    /** Deletes everything in a folder except the given files (and the folders that hold them). */
    static void emptyFolder(Path folder, List<Path> keep) {
        Map<Path, byte[]> kept = new LinkedHashMap<>();
        try {
            for (Path file : keep) {
                if (file.toAbsolutePath().startsWith(folder.toAbsolutePath()) && Files.isRegularFile(file)) {
                    kept.put(file, Files.readAllBytes(file));
                }
            }
            try (Stream<Path> files = Files.walk(folder)) {
                for (Path file : files.sorted(Comparator.reverseOrder()).toList()) {
                    if (!file.equals(folder)) Files.deleteIfExists(file);
                }
            }
            for (Map.Entry<Path, byte[]> file : kept.entrySet()) {
                Files.createDirectories(file.getKey().toAbsolutePath().getParent());
                Files.write(file.getKey(), file.getValue());
            }
        } catch (IOException e) {
            throw new UncheckedIOException("Cannot empty " + folder + " (is a report still open in another "
                    + "program?)", e);
        }
    }

    /** True for absolute paths and paths leaving the project: those are never deleted. */
    static boolean isUnsafe(Path path) {
        return path.isAbsolute() || path.toString().isEmpty() || path.startsWith("..") || path.toString().equals(".");
    }

    /** Files named in cucumber.features with a leading @ (Cucumber's rerun files). */
    static List<Path> rerunFiles(String features) {
        if (features == null || features.isBlank()) return List.of();
        List<Path> files = new ArrayList<>();
        for (String part : features.split(",")) {
            String trimmed = part.trim();
            if (trimmed.startsWith("@")) files.add(Paths.get(trimmed.substring(1)).normalize());
        }
        return files;
    }
}
