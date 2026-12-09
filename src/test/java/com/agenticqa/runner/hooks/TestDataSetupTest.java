package com.agenticqa.runner.hooks;

import com.agenticqa.runner.ScenarioContext;
import com.agenticqa.core.TestSession;
import io.cucumber.datatable.DataTable;
import io.cucumber.datatable.DataTableTypeRegistry;
import io.cucumber.datatable.DataTableTypeRegistryTableConverter;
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

    /** A data table as Cucumber builds it, with the converter that asMap needs. */
    private static DataTable table(List<List<String>> rows) {
        return DataTable.create(rows, new DataTableTypeRegistryTableConverter(new DataTableTypeRegistry(Locale.ENGLISH)));
    }

    @Test
    public void putsBothPathsUnderSrcTestResourcesTestdata() {
        ScenarioContext context = new ScenarioContext(new TestSession());
        new TestDataSetup(context).putTestDataPaths(table(List.of(
                List.of("BaseData", "xyz"),
                List.of("Scenario", "scenaro001"))));
        assertEquals(context.getBaseDataPath(), "src/test/resources/testdata/xyz");
        assertEquals(context.getScenarioPath(), "src/test/resources/testdata/scenaro001");
    }

    @Test
    public void putsOnlyTheKeysThatAreInTheTable() {
        ScenarioContext context = new ScenarioContext(new TestSession());
        new TestDataSetup(context).putTestDataPaths(table(List.of(
                List.of("Scenario", "scenaro001"))));
        assertNull(context.getBaseDataPath(), "no BaseData row");
        assertEquals(context.getScenarioPath(), "src/test/resources/testdata/scenaro001");
    }

    @Test
    public void folderComesFromTestdataDirAndCanBeOverridden() {
        System.setProperty("testdata.dir", "other/data");
        try {
            ScenarioContext context = new ScenarioContext(new TestSession());
            new TestDataSetup(context).putTestDataPaths(table(List.of(List.of("BaseData", "xyz"))));
            assertEquals(context.getBaseDataPath(), "other/data/xyz", "a / is added when missing");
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
