package com.agenticqa.steps;

import com.agenticqa.api.ApiFactory;
import com.agenticqa.apis.CustomerApi;
import com.agenticqa.apis.model.Customer;
import com.agenticqa.core.UniqueData;
import com.agenticqa.context.ScenarioContext;
import com.agenticqa.core.TestSession;
import com.agenticqa.pages.sample.CustomersPage.CustomerRow;
import com.agenticqa.pages.Pages;
import com.agenticqa.healing.HealEvent;
import com.microsoft.playwright.APIResponse;
import com.microsoft.playwright.Route;
import io.cucumber.java.en.Given;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;

import java.util.List;

import static com.agenticqa.healing.HealingAssertions.assertThat;
import static org.testng.Assert.assertEquals;
import static org.testng.Assert.assertTrue;

/**
 * Customers page steps. Data is usually prepared through the API and checked in the browser; "the customer" is
 * shared with the API steps through {@link ScenarioContext#getCustomer()}.
 */
public class CustomerUiSteps {

    private final TestSession session;
    private final ScenarioContext context;
    private final ServiceCleanup cleanup;
    private final Pages pages;

    /** Pico injects these; page objects are created on first use, so API-only scenarios never start a browser. */
    public CustomerUiSteps(TestSession session, ScenarioContext context, ServiceCleanup cleanup, Pages pages) {
        this.session = session;
        this.context = context;
        this.cleanup = cleanup;
        this.pages = pages;
    }

    /** Creates {@code count} customers through the API whose names share one unique tag. */
    @Given("{int} customers share a unique name tag")
    public void customersWithTag(int count) {
        String tag = "Batch " + UniqueData.token();
        for (int i = 1; i <= count; i++) {
            String name = tag + " #" + i;
            Customer created = ApiFactory.getApi(CustomerApi.class)
                    .postCustomer(new Customer(name, UniqueData.emailFor(name))).as(Customer.class);
            CustomerApiSteps.deleteAfterScenario(cleanup, created.getId());
        }
        context.setNameTag(tag);
    }

    /** Adds a customer through the form, finds its id via search and remembers it as "the customer". */
    @When("I add a customer named {string} through the form")
    public void addThroughForm(String name) {
        String unique = UniqueData.uniqueName(name);
        String email = UniqueData.emailFor(unique);
        pages.customers().open().addCustomer(unique, email);

        List<CustomerRow> found = pages.customers().search(unique).visibleRows();
        assertEquals(found.size(), 1, "Expected exactly one row for " + unique);
        CustomerRow row = found.get(0);
        CustomerApiSteps.deleteAfterScenario(cleanup, row.id());
        context.setCustomer(new Customer(row.id(), row.name(), row.email(), row.status()));
    }

    /** Searches the page for the customer's name. */
    @When("I search the customers page for that customer")
    public void searchForCustomer() {
        pages.customers().open().search(context.getCustomer().getName());
    }

    /** Searches the page for the shared name tag. */
    @When("I search the customers page for that tag")
    public void searchForTag() {
        pages.customers().open().search(context.getNameTag());
    }

    /** Searches for a name no customer has. */
    @When("I search the customers page for a name that matches nobody")
    public void searchForNobody() {
        pages.customers().open().search("nobody-" + UniqueData.token());
    }

    /** Goes to the next page of results. */
    @When("I go to the next page")
    public void nextPage() {
        pages.customers().nextPage();
    }

    /** Goes to the previous page of results. */
    @When("I go to the previous page")
    public void previousPage() {
        pages.customers().previousPage();
    }

    /** Checks the results hold exactly the customer, every column correct. */
    @Then("Verify results show only that customer with status {string}")
    public void onlyThatCustomer(String status) {
        Customer expected = context.getCustomer();
        assertThat(pages.customers().rows).hasCount(1);
        CustomerRow row = pages.customers().visibleRows().get(0);
        assertEquals(row.id(), expected.getId().longValue());
        assertEquals(row.name(), expected.getName());
        assertEquals(row.email(), expected.getEmail());
        assertEquals(row.status(), status);
    }

    /** Checks the empty-result message and that no rows are shown. */
    @Then("Verify page says no customers were found")
    public void noCustomersFound() {
        assertThat(pages.customers().noResultsMessage).hasText("No customers found.");
        assertThat(pages.customers().rows).hasCount(0);
    }

    /** Checks the number of rows and the page indicator (for example "Page 1 of 2"). */
    @Then("Verify page shows {int} customer(s) and {string}")
    public void pageShows(int count, String indicator) {
        assertThat(pages.customers().rows).hasCount(count);
        assertThat(pages.customers().pageIndicator).hasText(indicator);
    }

    /**
     * Simulates a release that renamed an id: every page loaded in this scenario gets {@code from} replaced by {@code to}.
     */
    @Given("the app's HTML renames the id {string} to {string}")
    public void renameId(String from, String to) {
        session.page().route("**/*", route -> {
            if (route.request().resourceType().equals("document") && route.request().method().equals("GET")) {
                APIResponse original = route.fetch();
                String html = original.text().replace("id=\"" + from + "\"", "id=\"" + to + "\"");
                route.fulfill(new Route.FulfillOptions().setResponse(original).setBody(html));
            } else {
                route.resume();
            }
        });
    }

    /** Checks an element (by readable name) was healed in this scenario, to this selector. */
    @Then("Verify {string} locator was healed to {string}")
    public void locatorHealed(String description, String selector) {
        List<HealEvent> heals = session.healEvents();
        assertTrue(heals.stream().anyMatch(h -> h.description().equals(description) && h.newSelector().equals(selector)),
                "Expected " + description + " to be healed to " + selector + ", heals were: " + heals);
    }

    /** Checks that nothing was healed in this scenario. */
    @Then("Verify no locator was healed")
    public void nothingHealed() {
        assertTrue(session.healEvents().isEmpty(), "Unexpected heals: " + session.healEvents());
    }
}