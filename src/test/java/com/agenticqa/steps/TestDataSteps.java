package com.agenticqa.steps;

import com.agenticqa.runner.hooks.TestDataSetup;
import io.cucumber.datatable.DataTable;
import io.cucumber.java.en.Given;

/** Takes the scenario's test data table (BaseData, Scenario) and stores the paths in the ScenarioContext. */
public class TestDataSteps {

    private final TestDataSetup testData;

    /** @param testData created by PicoContainer with this scenario's context */
    public TestDataSteps(TestDataSetup testData) {
        this.testData = testData;
    }

    @Given("the test data is")
    public void theTestDataIs(DataTable table) {
        testData.putTestDataPaths(table);
    }
}
