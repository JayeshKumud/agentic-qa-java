package com.agenticqa.ui.healing;

import com.agenticqa.config.Settings;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;

/**
 * The baseline of element fingerprints, one JSON file per environment (healing/fingerprints.&lt;env&gt;.json) shared
 * by all scenarios of the JVM. It is read once; when a fingerprint changes, a local run rewrites it, and a pipeline's
 * run writes the whole updated baseline to target/healing/fingerprints.&lt;env&gt;.updated.json instead, so a
 * pipeline never changes the baseline by itself ({@link AcceptFingerprints} copies it over on purpose). Heals never
 * change it. All methods are synchronized, because scenarios run in parallel.
 */
public final class FingerprintStore {

    private static final ObjectMapper MAPPER = new ObjectMapper()
            .enable(SerializationFeature.INDENT_OUTPUT)
            .enable(SerializationFeature.ORDER_MAP_ENTRIES_BY_KEYS);

    private static FingerprintStore instance;

    private final Path file;
    private final Path writeTo;
    private final Map<String, Fingerprint> fingerprints;
    private final Set<String> added = new TreeSet<>();
    private final Set<String> updated = new TreeSet<>();

    /**
     * Loads the file, or starts empty when it does not exist yet.
     *
     * @param file    the baseline
     * @param writeTo where changes are written: the baseline itself, or its updated copy
     */
    private FingerprintStore(Path file, Path writeTo) {
        this.file = file;
        this.writeTo = writeTo;
        this.fingerprints = load(file);
    }

    /**
     * The store of the JVM. The first call decides the file; a local run writes changes to it, a pipeline's to
     * {@link #updatedCopy} ({@code healing.updateBaseline}).
     *
     * @param file path of the fingerprints file
     * @return the shared store
     */
    public static synchronized FingerprintStore at(String file) {
        if (instance == null) {
            Path baseline = Paths.get(file);
            instance = new FingerprintStore(baseline, Settings.isUpdateBaseline() ? baseline
                    : updatedCopy(baseline, Paths.get(Settings.getHealingReportDir())));
        }
        return instance;
    }

    /**
     * The JVM's store, if a scenario used one; for the healing report.
     *
     * @return the shared store, or null
     */
    public static synchronized FingerprintStore shared() {
        return instance;
    }

    /**
     * A store of its own, not the JVM's shared one, for unit tests that must not change the baseline.
     *
     * @param file path of its fingerprints file, read and written
     * @return a new store
     */
    public static FingerprintStore separate(String file) {
        return new FingerprintStore(Paths.get(file), Paths.get(file));
    }

    /**
     * A store that reads one file and writes its changes to another, as a pipeline run does.
     *
     * @param file    the baseline, only read
     * @param writeTo where changes go
     * @return a new store
     */
    public static FingerprintStore separate(String file, String writeTo) {
        return new FingerprintStore(Paths.get(file), Paths.get(writeTo));
    }

    /**
     * The updated copy of a baseline: fingerprints.ci.json becomes &lt;folder&gt;/fingerprints.ci.updated.json.
     *
     * @param baseline the baseline
     * @param folder   the report folder
     * @return the copy's path
     */
    public static Path updatedCopy(Path baseline, Path folder) {
        return folder.resolve(baseline.getFileName().toString().replaceFirst("\\.json$", "") + ".updated.json");
    }

    /** @return the baseline file */
    public Path file() {
        return file;
    }

    /** @return where changes are written: the baseline (a local run) or its updated copy (a pipeline's) */
    public Path writtenTo() {
        return writeTo;
    }

    /** @return the keys whose first fingerprint this run captured, sorted */
    public synchronized Set<String> added() {
        return new TreeSet<>(added);
    }

    /** @return the keys whose fingerprint this run changed, sorted */
    public synchronized Set<String> updated() {
        return new TreeSet<>(updated);
    }

    /**
     * The last known fingerprint of an element.
     *
     * @param key the element key, for example "CustomersPage > #search-input"
     * @return the fingerprint, or null if the element never worked yet
     */
    public synchronized Fingerprint get(String key) {
        return fingerprints.get(key);
    }

    /**
     * Records the fingerprint of an element whose selector worked; writes the file only if it changed.
     *
     * @param key         the element key
     * @param fingerprint what the element looks like now
     */
    public synchronized void put(String key, Fingerprint fingerprint) {
        Fingerprint before = fingerprints.get(key);
        if (fingerprint.equals(before)) return;
        if (before == null && !updated.contains(key)) added.add(key);
        else if (!added.contains(key)) updated.add(key);
        fingerprints.put(key, fingerprint);
        save();
    }

    /** Writes all fingerprints, sorted by key so the file diffs cleanly in version control. */
    private void save() {
        try {
            if (writeTo.getParent() != null) Files.createDirectories(writeTo.getParent());
            MAPPER.writeValue(writeTo.toFile(), fingerprints);
        } catch (IOException e) {
            throw new UncheckedIOException("Cannot write " + writeTo, e);
        }
    }

    /**
     * Reads the fingerprints file.
     *
     * @param file the JSON file
     * @return its content, or an empty map if the file does not exist
     */
    private static Map<String, Fingerprint> load(Path file) {
        if (!Files.exists(file)) return new TreeMap<>();
        try {
            return new TreeMap<>(MAPPER.readValue(file.toFile(), new TypeReference<Map<String, Fingerprint>>() {}));
        } catch (IOException e) {
            throw new UncheckedIOException("Cannot read " + file, e);
        }
    }
}
