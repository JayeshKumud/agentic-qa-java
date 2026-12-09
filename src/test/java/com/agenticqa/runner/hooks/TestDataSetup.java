package com.agenticqa.runner.hooks;

import com.agenticqa.Config;
import com.agenticqa.runner.ScenarioContext;
import io.cucumber.datatable.DataTable;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Map;

/**
 * PLACEHOLDER for the company TestDataSetup, created before every scenario with its context; paste the real code here.
 */
public class TestDataSetup {

    private final ScenarioContext context;

    /** @param context the scenario's shared data, from TestInitializeHooks or PicoContainer */
    public TestDataSetup(ScenarioContext context) {
        this.context = context;
    }

    /**
     * Sets baseDataPath / scenarioPath from the table's BaseData / Scenario rows (under testdata.dir), each only if
     * present; {@link #resource(String)} turns one into a file.
     */
    public void putTestDataPaths(DataTable table) {
        Map<String, String> data = table.asMap(String.class, String.class);
        String testDataDir = Config.getTestDataDir();

        if (data.containsKey("BaseData")) {
            context.setBaseDataPath(testDataDir + data.get("BaseData"));
        }
        if (data.containsKey("Scenario")) {
            context.setScenarioPath(testDataDir + data.get("Scenario"));
        }
    }

    /** The file of a test data path (relative to the project root); fails if it does not exist. */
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
