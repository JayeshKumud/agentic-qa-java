package com.agenticqa.ui.healing;

import org.testng.annotations.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;

import static org.testng.Assert.assertEquals;

/** Accepting a run's updated baseline copies it over the environment's baseline; a broken file is refused. */
public class AcceptFingerprintsTest {

    @Test
    public void copiesEveryUpdatedCopyToItsBaseline() throws IOException {
        Path root = Files.createTempDirectory(Paths.get("target"), "accept-");
        Path report = Files.createDirectories(root.resolve("report"));
        Path healing = root.resolve("healing");
        Files.writeString(report.resolve("fingerprints.ci.updated.json"), "{\"K\": {\"tag\": \"a\"}}");
        Files.writeString(report.resolve("other.json"), "{}");

        assertEquals(AcceptFingerprints.accept(new String[0], report, healing), 0);
        assertEquals(Files.readString(healing.resolve("fingerprints.ci.json")), "{\"K\": {\"tag\": \"a\"}}");
        try (var files = Files.list(healing)) {
            assertEquals(files.count(), 1L);
        }
    }

    @Test
    public void refusesAFileThatIsNotAnUpdatedBaseline() throws IOException {
        Path root = Files.createTempDirectory(Paths.get("target"), "accept-");
        Path wrong = Files.writeString(root.resolve("fingerprints.ci.json"), "{}");
        assertEquals(AcceptFingerprints.accept(new String[]{wrong.toString()}, root, root.resolve("healing")), 1);
        Path broken = Files.writeString(root.resolve("fingerprints.ci.updated.json"), "{broken");
        org.testng.Assert.expectThrows(IOException.class,
                () -> AcceptFingerprints.accept(new String[]{broken.toString()}, root, root.resolve("healing")));
        assertEquals(Files.exists(root.resolve("healing").resolve("fingerprints.ci.json")), false);
    }

    @Test
    public void nothingToAcceptIsNotAnError() throws IOException {
        Path root = Files.createTempDirectory(Paths.get("target"), "accept-");
        assertEquals(AcceptFingerprints.accept(new String[0], root.resolve("none"), root.resolve("healing")), 0);
    }
}
