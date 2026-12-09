package com.agenticqa.hooks;

import com.agenticqa.config.Settings;
import com.agenticqa.context.ScenarioContext;
import io.cucumber.datatable.DataTable;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Map;

/**
 * PLACEHOLDER for the company TestDataSetup, created before every scenario by
 * {@code TestInitializeHooks.setUpBaseData()} with the scenario's context. Paste the real implementation here.
 * <p>
 * Values set in the context here are read by the steps of the same scenario:
 * <pre>
 * context.setZoneId(zoneId);            // here
 * long zoneId = context.getZoneId();    // in a step
 * </pre>
 */
public class TestDataSetup {

    private final ScenarioContext context;

    /**
     * @param context the scenario's shared data, from TestInitializeHooks or PicoContainer
     */
    public TestDataSetup(ScenarioContext context) {
        this.context = context;
    }

    /**
     * Sets the test data paths of a table in the context, each only if its key is in the table. The folder is
     * testdata.dir in common.properties (src/test/resources/testdata/):
     * <pre>
     * | BaseData | xyz        |   -> baseDataPath = src/test/resources/testdata/xyz
     * | Scenario | scenaro001 |   -> scenarioPath = src/test/resources/testdata/scenaro001
     * </pre>
     * {@link #resource(String)} turns one into a file path.
     *
     * @param table the Cucumber data table, first column = key, second column = value
     */
    public void putTestDataPaths(DataTable table) {
        Map<String, String> data = table.asMap(String.class, String.class);
        String testDataDir = Settings.getTestDataDir();

        if (data.containsKey("BaseData")) {
            context.setBaseDataPath(testDataDir + data.get("BaseData"));
        }
        if (data.containsKey("Scenario")) {
            context.setScenarioPath(testDataDir + data.get("Scenario"));
        }
    }

    /**
     * File path of test data, for example {@code resource(context.getBaseDataPath())}. The path is
     * relative to the project root, so the run must start there (as mvn test does).
     *
     * @param path for example src/test/resources/testdata/xyz
     * @return the file
     * @throws IllegalArgumentException if the file does not exist
     */
    public static Path resource(String path) {
        Path file = Paths.get(path);
        if (!Files.exists(file)) {
            throw new IllegalArgumentException("Test data not found: " + file.toAbsolutePath());
        }
        return file;
    }

    /** Placeholder for the tie-break setup, commented out in the hook as in the original. */
    public void tieBreak() {
        // nothing to prepare
    }
}
