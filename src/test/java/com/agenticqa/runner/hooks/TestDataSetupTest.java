package com.agenticqa.runner.hooks;

import com.agenticqa.runner.ScenarioContext;
import io.cucumber.datatable.DataTable;
import io.cucumber.datatable.DataTableTypeRegistry;
import io.cucumber.datatable.DataTableTypeRegistryTableConverter;
import org.testng.annotations.AfterMethod;
import org.testng.annotations.Test;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;

import static org.testng.Assert.assertEquals;
import static org.testng.Assert.assertNull;
import static org.testng.Assert.assertTrue;
import static org.testng.Assert.expectThrows;

public class TestDataSetupTest {

    @AfterMethod(alwaysRun = true)
    public void clearContext() {
        ScenarioContext.clearAll();
    }

    /** A data table as Cucumber builds it, with the converter that asMap needs. */
    private static DataTable table(List<List<String>> rows) {
        return DataTable.create(rows, new DataTableTypeRegistryTableConverter(new DataTableTypeRegistry(Locale.ENGLISH)));
    }

    @Test
    public void putsBothPathsUnderSrcTestResourcesTestdata() {
        new TestDataSetup().putTestDataPaths(table(List.of(
                List.of("BaseData", "xyz"),
                List.of("Scenario", "scenaro001"))));
        assertEquals(ScenarioContext.baseDataPath.get(), "src/test/resources/testdata/xyz");
        assertEquals(ScenarioContext.scenarioPath.get(), "src/test/resources/testdata/scenaro001");
    }

    @Test
    public void putsOnlyTheKeysThatAreInTheTable() {
        new TestDataSetup().putTestDataPaths(table(List.of(
                List.of("Scenario", "scenaro001"))));
        assertNull(ScenarioContext.baseDataPath.get(), "no BaseData row");
        assertEquals(ScenarioContext.scenarioPath.get(), "src/test/resources/testdata/scenaro001");
    }

    @Test
    public void folderComesFromTestdataDirAndCanBeOverridden() {
        System.setProperty("testdata.dir", "other/data");
        try {
                new TestDataSetup().putTestDataPaths(table(List.of(List.of("BaseData", "xyz"))));
            assertEquals(ScenarioContext.baseDataPath.get(), "other/data/xyz", "a / is added when missing");
        } finally {
            System.clearProperty("testdata.dir");
        }
    }

    @Test
    public void resourceFindsAFileFromTheProjectRoot() {
        Path file = TestDataSetup.resource("src/test/resources/simplelogger.properties");
        assertTrue(Files.isRegularFile(file), file.toString());
        IllegalArgumentException e = expectThrows(IllegalArgumentException.class,
                () -> TestDataSetup.resource("src/test/resources/testdata/no-such-file"));
        assertTrue(e.getMessage().contains("no-such-file"), e.getMessage());
    }
}
