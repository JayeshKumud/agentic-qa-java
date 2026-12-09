package com.agenticqa.steps;

import lombok.extern.slf4j.Slf4j;
import com.agenticqa.api.ApiFactory;
import com.agenticqa.apis.CustomerApi;
import com.agenticqa.apis.model.Customer;
import com.agenticqa.core.UniqueData;
import com.agenticqa.context.ScenarioContext;
import io.cucumber.java.en.Given;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;
import io.restassured.response.Response;

import java.util.List;

import static org.testng.Assert.assertEquals;
import static org.testng.Assert.assertFalse;
import static org.testng.Assert.assertTrue;

/**
 * Customer REST API steps; each stores "the customer" in the {@link ScenarioContext} for later GUI steps too.
 * Names get a unique token so scenarios can run in parallel; created customers are deleted afterwards.
 */
@Slf4j
public class CustomerApiSteps {
    private final ScenarioContext context;
    private final ServiceCleanup cleanup;

    /** Pico injects the scenario's context and cleanup. */
    public CustomerApiSteps(ScenarioContext context, ServiceCleanup cleanup) {
        this.context = context;
        this.cleanup = cleanup;
    }

    /** Creates a customer (name made unique, email derived from it) and remembers it as "the customer". */
    @Given("a customer named {string} exists")
    @When("I create a customer named {string}")
    public void createCustomer(String name) {
        String unique = UniqueData.uniqueName(name);
        Response response = customerApi().postCustomer(new Customer(unique, UniqueData.emailFor(unique)));
        context.setLastResponse(response);
        Customer customer = response.as(Customer.class);
        deleteAfterScenario(cleanup, customer.getId());
        context.setCustomer(customer);
        log.info("Created {}", customer);
    }

    /** Changes the status of the customer. */
    @When("I change the customer status to {string}")
    public void changeStatus(String status) {
        Customer current = context.getCustomer();
        Customer changed = new Customer(null, current.getName(), current.getEmail(), status);
        Response response = customerApi().putCustomer(current.getId(), changed);
        context.setLastResponse(response);
        context.setCustomer(response.as(Customer.class));
        log.info("Changed customer {} status to {}", current.getId(), status);
    }

    /** Deletes the customer. */
    @When("I delete the customer")
    public void deleteCustomer() {
        Customer current = context.getCustomer();
        context.setLastResponse(customerApi().deleteCustomer(current.getId()));
        cleanup.cancel(cleanupKey(current.getId()));
    }

    /** Checks GET /customers/{id} returns the customer with this status. */
    @Then("Verify customer can be found by id with status {string}")
    public void findById(String status) {
        Customer expected = context.getCustomer();
        Customer actual = customerApi().getCustomer(expected.getId()).as(Customer.class);
        assertEquals(actual.getId(), expected.getId());
        assertEquals(actual.getName(), expected.getName());
        assertEquals(actual.getEmail(), expected.getEmail());
        assertEquals(actual.getStatus(), status);
    }

    /** Checks that the customer appears in GET /customers. */
    @Then("Verify customer appears in the customer list")
    public void appearsInList() {
        assertTrue(listedIds().contains(context.getCustomer().getId()), "Customer missing from list");
    }

    /** Checks that the customer no longer appears in GET /customers. */
    @Then("Verify customer no longer appears in the customer list")
    public void absentFromList() {
        assertFalse(listedIds().contains(context.getCustomer().getId()), "Deleted customer still listed");
    }

    /** Checks the status code of the last API call. */
    @Then("Verify API responds with status {int}")
    public void responseStatus(int status) {
        Response response = context.getLastResponse();
        assertEquals(response.getStatusCode(), status, response.getBody().asString());
    }

    /** Registers a customer for deletion after the scenario (GUI steps use it too). */
    static void deleteAfterScenario(ServiceCleanup cleanup, long id) {
        cleanup.add(cleanupKey(id), () -> ApiFactory.getApi(CustomerApi.class).deleteCustomer(id));
    }

    private static String cleanupKey(long id) {
        return "customer " + id;
    }

    /** @return the ids in GET /customers */
    private List<Long> listedIds() {
        return customerApi().getCustomers().jsonPath().getList("id", Long.class);
    }

    private CustomerApi customerApi() {
        return ApiFactory.getApi(CustomerApi.class);
    }
}
