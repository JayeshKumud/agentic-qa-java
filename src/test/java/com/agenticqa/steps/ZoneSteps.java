package com.agenticqa.steps;

import com.agenticqa.core.UniqueData;
import com.agenticqa.runner.ScenarioContext;
import io.cucumber.java.en.Given;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;

import static org.testng.Assert.assertEquals;
import static org.testng.Assert.assertNotEquals;
import static org.testng.Assert.assertNotNull;

/** Sets a unique zone id in the {@link ScenarioContext} and reads it in later steps; per scenario, so parallel ones never mix. */
public class ZoneSteps {

    private Long readZoneId;
    private Long savedZoneId;

    /** Sets a new unique zone id for this scenario: {@code Given a unique zone id is set}. */
    @Given("a unique zone id is set")
    public void setZoneId() {
        long zoneId = UniqueData.uniqueNumber();
        ScenarioContext.zoneId.set(zoneId);
        System.out.printf("[ZONE] [%s] zone id set: %d%n", Thread.currentThread().getName(), zoneId);
    }

    /** Sets a given zone id (a whole number). */
    @Given("the zone id is {long}")
    public void setZoneId(long zoneId) {
        ScenarioContext.zoneId.set(zoneId);
    }

    /** Reads the zone id an earlier step set: {@code When I read the zone id}. */
    @When("I read the zone id")
    public void readZoneId() {
        readZoneId = ScenarioContext.zoneId.get();
        assertNotNull(readZoneId, "No zone id in this scenario: a step must set one first");
        System.out.printf("[ZONE] [%s] zone id read: %d%n", Thread.currentThread().getName(), readZoneId);
    }

    /** Checks that the zone id read is the one in the context. */
    @Then("Verify zone id read is the one that was set")
    public void sameZoneId() {
        assertNotNull(readZoneId, "No zone id was read. Add the step: When I read the zone id");
        assertEquals(readZoneId, ScenarioContext.zoneId.get(), "zone id in the context");
    }

    /** Checks the zone id equals the expected number. */
    @Then("Verify zone id is {long}")
    public void zoneIdIs(long expected) {
        assertEquals(ScenarioContext.zoneId.get().longValue(), expected, "zone id");
    }

    /** Keeps the current zone id, to compare with a later one. */
    @Given("I save the zone id")
    public void saveZoneId() {
        savedZoneId = ScenarioContext.zoneId.get();
        assertNotNull(savedZoneId, "No zone id to save: a step must set one first");
    }

    /** Checks the zone id differs from the one saved earlier. */
    @Then("Verify zone id is not the saved one")
    public void zoneIdIsNotSaved() {
        assertNotNull(savedZoneId, "No zone id was saved. Add the step: And I save the zone id");
        assertNotEquals(ScenarioContext.zoneId.get(), savedZoneId, "zone id");
    }
}
