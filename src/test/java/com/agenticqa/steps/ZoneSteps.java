package com.agenticqa.steps;

import com.agenticqa.core.UniqueData;
import com.agenticqa.context.ScenarioContext;
import com.agenticqa.core.Variables;
import io.cucumber.java.en.Given;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;

import static org.testng.Assert.assertEquals;
import static org.testng.Assert.assertNotEquals;
import static org.testng.Assert.assertNotNull;
import static org.testng.Assert.assertTrue;

/**
 * Sets a unique zone id and reads it in later steps: from the {@link ScenarioContext} in Java, as
 * {@code ${zoneId}} in feature files. Both are per scenario, so parallel scenarios never mix them.
 */
public class ZoneSteps {

    /** Name of the scenario variable that holds the zone id. */
    static final String VARIABLE = "zoneId";

    private final ScenarioContext context;
    private final Variables vars;
    private Long readZoneId;

    /** Pico injects the scenario's context and variables. */
    public ZoneSteps(ScenarioContext context, Variables vars) {
        this.context = context;
        this.vars = vars;
    }

    /** Sets a new unique zone id for this scenario: {@code Given a unique zone id is set}. */
    @Given("a unique zone id is set")
    public void setZoneId() {
        long zoneId = UniqueData.uniqueNumber();
        context.setZoneId(zoneId);
        vars.put(VARIABLE, String.valueOf(zoneId));
        System.out.printf("[ZONE] [%s] zone id set: %d%n", Thread.currentThread().getName(), zoneId);
    }

    /** Sets a given zone id (a whole number; may be a ${variable}). */
    @Given("the zone id is {string}")
    public void setZoneId(String value) {
        long zoneId = Long.parseLong(vars.resolve(value).trim());
        context.setZoneId(zoneId);
        vars.put(VARIABLE, String.valueOf(zoneId));
    }

    /** Reads the zone id an earlier step set: {@code When I read the zone id}. */
    @When("I read the zone id")
    public void readZoneId() {
        readZoneId = context.getZoneId();
        assertNotNull(readZoneId, "No zone id in this scenario: a step must set one first");
        System.out.printf("[ZONE] [%s] zone id read: %d%n", Thread.currentThread().getName(), readZoneId);
    }

    /** Checks that the zone id read is the one that was set, in the context and in ${zoneId}. */
    @Then("Verify zone id read is the one that was set")
    public void sameZoneId() {
        assertTrue(readZoneId != null, "No zone id was read. Add the step: When I read the zone id");
        assertEquals(readZoneId, context.getZoneId(), "zone id in the context");
        assertEquals(String.valueOf(readZoneId), vars.get(VARIABLE), "zone id in ${" + VARIABLE + "}");
    }

    /** Checks the zone id equals the expected number (may be a ${variable}). */
    @Then("Verify zone id is {string}")
    public void zoneIdIs(String expected) {
        assertEquals(context.getZoneId().longValue(), Long.parseLong(vars.resolve(expected).trim()), "zone id");
    }

    /** Copies the current zone id into another variable. */
    @Given("I save the zone id as {string}")
    public void saveZoneId(String variable) {
        vars.put(variable, String.valueOf(context.getZoneId()));
    }

    /** Checks the zone id differs from a value (may be a ${variable}). */
    @Then("Verify zone id is not {string}")
    public void zoneIdIsNot(String other) {
        assertNotEquals(context.getZoneId().longValue(), Long.parseLong(vars.resolve(other).trim()), "zone id");
    }

    /** Saves a new unique number under any variable name, for ids other than the zone id. */
    @Given("a unique number is saved as {string}")
    public void uniqueNumber(String variable) {
        vars.put(variable, String.valueOf(UniqueData.uniqueNumber()));
    }
}
