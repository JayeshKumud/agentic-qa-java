package com.agenticqa.steps;

import lombok.extern.slf4j.Slf4j;
import com.agenticqa.apis.model.Unique;
import com.agenticqa.context.ScenarioContext;
import com.agenticqa.helpers.BackUniqueTransit;
import io.cucumber.java.en.Given;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;

import java.util.Arrays;

import static org.testng.Assert.assertEquals;

/** Unique steps: store a unique by base name, then build a {@link BackUniqueTransit}, which swaps names for ids. */
@Slf4j
public class UniqueSteps {
    private final ScenarioContext context;
    private BackUniqueTransit transit;

    /** Pico injects the scenario's context. */
    public UniqueSteps(ScenarioContext context) {
        this.context = context;
    }

    /** Stores a unique under its base name. */
    @Given("the unique {string} has registration id {string}")
    public void storeUnique(String baseUnique, String uniqRegId) {
        context.putBaseUnique(baseUnique, new Unique(uniqRegId));
        log.info("Stored unique {} with registration id {}", baseUnique, uniqRegId);
    }

    /** Builds a back unique transit from base names or registration ids. */
    @When("I build a back unique transit at {string} for {string}")
    public void buildTransit(String time, String uniqueIds) {
        transit = new BackUniqueTransit(time, uniqueIds);
    }

    /** Checks the transit's registration ids, in order. */
    @Then("Verify transit registration ids are {string}")
    public void transitRegIds(String expected) {
        assertEquals(transit.getUniqueRegIds(), Arrays.stream(expected.split(",")).map(String::trim).toList());
    }
}
