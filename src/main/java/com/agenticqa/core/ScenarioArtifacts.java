package com.agenticqa.core;

import com.agenticqa.Config;
import com.microsoft.playwright.BrowserContext;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.Tracing;
import com.microsoft.playwright.Video;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

/**
 * Trace and video files of one scenario under target/artifacts: the trace if it failed, the video if it failed
 * (or ui.video=always). Names carry time, scenario and thread, so parallel runs never collide.
 */
final class ScenarioArtifacts {

    /** Where Playwright writes videos while recording; kept videos are copied to target/artifacts/videos. */
    static final Path VIDEO_RECORDING_DIR = Paths.get("target", "artifacts", "videos", "recording");

    private static final DateTimeFormatter FILE_STAMP = DateTimeFormatter.ofPattern("yyyy-MM-dd_HH-mm-ss");

    private final String scenarioName;

    /** @param scenarioName the Cucumber scenario name, used in the file names */
    ScenarioArtifacts(String scenarioName) {
        this.scenarioName = scenarioName;
    }

    /** Stops tracing; the zip is kept only when the scenario failed (null otherwise). */
    Path stopTrace(BrowserContext context, boolean failed) {
        try {
            if (!failed) {
                context.tracing().stop();
                return null;
            }
            Path file = file("traces", ".zip");
            context.tracing().stop(new Tracing.StopOptions().setPath(file));
            System.out.println("Trace saved: " + file);
            return file;
        } catch (RuntimeException e) {
            return null;
        }
    }

    /** The page's video, read before the context closes; null without a page or recording. */
    static Video videoOf(Page page) {
        try {
            return page == null ? null : page.video();
        } catch (RuntimeException e) {
            return null;
        }
    }

    /**
     * Keeps the finished video if needed, then deletes the raw recording. Call it after the context is closed,
     * which finishes writing the video.
     */
    Path keepVideo(Video video, boolean failed) {
        if (video == null) return null;
        Path kept = null;
        if (failed || Config.keepsAllVideos()) {
            try {
                Path file = file("videos", ".webm");
                video.saveAs(file);
                System.out.println("Video saved: " + file);
                kept = file;
            } catch (RuntimeException e) {
                // best effort
            }
        }
        deleteRecording(video);
        return kept;
    }

    /** Deletes this scenario's raw recording only: parallel scenarios record into the same folder. */
    private static void deleteRecording(Video video) {
        Path recording = null;
        try {
            recording = video.path();
            video.delete();
        } catch (RuntimeException e) {
            // tried again below
        }
        if (recording == null) return;
        try {
            Files.deleteIfExists(recording);
        } catch (Exception e) {
            System.out.println("Could not delete video recording " + recording + ": " + e.getMessage());
        }
    }

    /**
     * Path of a file of this scenario, for example target/artifacts/traces/&lt;time&gt;_&lt;scenario&gt;_&lt;thread&gt;.zip.
     */
    private Path file(String folder, String extension) {
        String slug = scenarioName.toLowerCase().replaceAll("[^a-z0-9]+", "-").replaceAll("(^-|-$)", "");
        // thread name keeps the files of parallel (or retried) scenarios with the same name apart
        String thread = Thread.currentThread().getName().replaceAll("[^A-Za-z0-9]+", "-");
        return Paths.get("target", "artifacts", folder,
                LocalDateTime.now().format(FILE_STAMP) + "_" + slug + "_" + thread + extension);
    }
}
