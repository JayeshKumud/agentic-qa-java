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
 * Sets a unique zone id in one step and reads the same zone id in later steps of the scenario.
 * <p>
 * The id is kept in two places, so every kind of step can read it:
 * <ul>
 *   <li>the {@link ScenarioContext}, for Java step code in any step class:
 *       {@code long zoneId = context.getZoneId();}</li>
 *   <li>the scenario variable {@code zoneId}, for feature files: {@code ${zoneId}} in request fields, paths,
 *       headers and expectations.</li>
 * </ul>
 * Both live per scenario (PicoContainer gives every step class of a scenario the same context and variables),
 * so parallel scenarios each have their own zone id and never see each other's.
 */
public class ZoneSteps {

    /** Name of the scenario variable that holds the zone id. */
    static final String VARIABLE = "zoneId";

    private final ScenarioContext context;
    private final Variables vars;
    private Long readZoneId;

    /**
     * Receives this scenario's objects from PicoContainer.
     *
     * @param context the scenario's shared data
     * @param vars    the scenario's variables
     */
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

    /**
     * Sets a given zone id, for example one an earlier response returned:
     * {@code Given the zone id is "${newZone}"}.
     *
     * @param value a whole number; may be a ${variable}
     */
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
    @Then("the zone id read is the one that was set")
    public void sameZoneId() {
        assertTrue(readZoneId != null, "No zone id was read. Add the step: When I read the zone id");
        assertEquals(readZoneId, context.getZoneId(), "zone id in the context");
        assertEquals(String.valueOf(readZoneId), vars.get(VARIABLE), "zone id in ${" + VARIABLE + "}");
    }

    /**
     * Checks the zone id against an expected value: {@code Then the zone id should be "${expectedZone}"}.
     *
     * @param expected the expected number; may be a ${variable}
     */
    @Then("the zone id should be {string}")
    public void zoneIdIs(String expected) {
        assertEquals(context.getZoneId().longValue(), Long.parseLong(vars.resolve(expected).trim()), "zone id");
    }

    /**
     * Copies the current zone id into another variable, for example to compare it with a later one.
     *
     * @param variable the variable name
     */
    @Given("I save the zone id as {string}")
    public void saveZoneId(String variable) {
        vars.put(variable, String.valueOf(context.getZoneId()));
    }

    /**
     * Checks that the zone id differs from a value: {@code Then the zone id is not "${firstZone}"}.
     *
     * @param other the value it must not equal; may be a ${variable}
     */
    @Then("the zone id is not {string}")
    public void zoneIdIsNot(String other) {
        assertNotEquals(context.getZoneId().longValue(), Long.parseLong(vars.resolve(other).trim()), "zone id");
    }

    /**
     * Saves a new unique number under any variable name, for other ids than the zone id:
     * {@code Given a unique number is saved as "orderNo"}, then use {@code ${orderNo}}.
     *
     * @param variable the variable name
     */
    @Given("a unique number is saved as {string}")
    public void uniqueNumber(String variable) {
        vars.put(variable, String.valueOf(UniqueData.uniqueNumber()));
    }
}
