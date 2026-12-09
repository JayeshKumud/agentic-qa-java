package com.agenticqa.healing;

import com.agenticqa.ui.healing.Fingerprint;
import com.agenticqa.ui.healing.FingerprintStore;
import org.testng.annotations.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.List;
import java.util.Set;

import static org.testng.Assert.assertEquals;
import static org.testng.Assert.assertFalse;
import static org.testng.Assert.assertTrue;

/** The baseline: a local run writes it, a pipeline's run writes an updated copy, and what changed is known. */
public class FingerprintBaselineTest {

    private static final Fingerprint INPUT = new Fingerprint("input", "search-input", "q", "text", "Search", null, null,
            List.of(), "textbox", "Search", null, null, null, "Search", "form#search");

    private Path folder() throws IOException {
        return Files.createTempDirectory(Paths.get("target"), "baseline-");
    }

    @Test
    public void aPipelineRunWritesAnUpdatedCopyAndLeavesTheBaseline() throws IOException {
        Path dir = folder();
        Path baseline = dir.resolve("fingerprints.ci.json");
        Files.writeString(baseline, "{\"Old > #a\": {\"tag\": \"a\"}}");
        Path copy = FingerprintStore.updatedCopy(baseline, dir.resolve("report"));
        assertEquals(copy.getFileName().toString(), "fingerprints.ci.updated.json");

        FingerprintStore store = FingerprintStore.separate(baseline.toString(), copy.toString());
        store.put("Page > #search-input", INPUT);
        store.put("Old > #a", new Fingerprint("a", "b", null, null, null, null, null, null));

        assertEquals(Files.readString(baseline), "{\"Old > #a\": {\"tag\": \"a\"}}");
        String written = Files.readString(copy);
        assertTrue(written.contains("\"accessibleName\" : \"Search\""), written);
        assertTrue(written.contains("\"container\" : \"form#search\""), written);
        assertTrue(written.contains("\"Old > #a\""), written);
        assertEquals(store.added(), Set.of("Page > #search-input"));
        assertEquals(store.updated(), Set.of("Old > #a"));
    }

    @Test
    public void aLocalRunWritesTheBaselineOnlyWhenAFingerprintChanges() throws IOException {
        Path baseline = folder().resolve("fingerprints.dev.json");
        FingerprintStore store = FingerprintStore.separate(baseline.toString());
        store.put("Page > #search-input", INPUT);
        assertTrue(Files.exists(baseline));
        Files.delete(baseline);
        store.put("Page > #search-input", INPUT);
        assertFalse(Files.exists(baseline), "unchanged: not written again");
        assertEquals(FingerprintStore.separate(baseline.toString()).added(), Set.of());
    }

    @Test
    public void readsAnOldBaselineWithoutTheNewFields() throws IOException {
        Path baseline = folder().resolve("fingerprints.dev.json");
        Files.writeString(baseline, "{\"K\": {\"tag\": \"input\", \"id\": \"x\", \"unknownField\": 1}}");
        Fingerprint read = FingerprintStore.separate(baseline.toString()).get("K");
        assertEquals(read, new Fingerprint("input", "x", null, null, null, null, null, null));
    }
}
