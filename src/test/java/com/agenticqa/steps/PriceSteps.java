package com.agenticqa.steps;

import com.agenticqa.pages.shared.CommonActions;
import com.agenticqa.ui.GridLibrary;
import com.agenticqa.pages.Pages;
import com.microsoft.playwright.Locator;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;

import java.util.List;
import java.util.Map;

import static org.testng.Assert.assertFalse;
import static org.testng.Assert.assertTrue;

/**
 * Steps for the Price window's grid ({@code pages.price().grid()}), whatever window the scenario is on; rows are
 * found by a header | value table. For the current window's grid, use {@link GridSteps}.
 */
public class PriceSteps {

    private static final String CHECKBOX = "checkbox";

    private final Pages pages;

    /** Pico injects the scenario's page objects. */
    public PriceSteps(Pages pages) {
        this.pages = pages;
    }

    /** The grid of the Price window. */
    private GridLibrary grid() {
        return pages.price().grid();
    }

    /** Waits until the Price grid has loaded: {@code Then Verify Price grid is loaded}. */
    @Then("Verify Price grid is loaded")
    public void gridIsLoaded() {
        grid().waitUntilLoaded();
    }

    /** Ticks the checkboxes of the matching Price grid rows. */
    @When("I check the Price grid rows matching")
    public void checkMatchingRows(Map<String, String> match) {
        List<Locator> checkboxes = grid().waitUntilLoaded().elements(match, CHECKBOX).all();
        assertFalse(checkboxes.isEmpty(), "a checkbox in the Price grid rows matching " + match);
        for (Locator checkbox : checkboxes) {
            checkbox.check();
            assertTrue(checkbox.isChecked(), "checkbox in the Price grid rows matching " + match + " is checked");
        }
    }

    /** Unticks the checkboxes of the matching Price grid rows. */
    @When("I uncheck the Price grid rows matching")
    public void uncheckMatchingRows(Map<String, String> match) {
        List<Locator> checkboxes = grid().waitUntilLoaded().elements(match, CHECKBOX).all();
        assertFalse(checkboxes.isEmpty(), "a checkbox in the Price grid rows matching " + match);
        for (Locator checkbox : checkboxes) {
            checkbox.uncheck();
            assertFalse(checkbox.isChecked(), "checkbox in the Price grid rows matching " + match + " is unchecked");
        }
    }

    /** Checks every checkbox of the matching Price grid rows is ticked. */
    @Then("Verify Price grid rows matching are checked")
    public void matchingRowsAreChecked(Map<String, String> match) {
        List<Locator> checkboxes = grid().waitUntilLoaded().elements(match, CHECKBOX).all();
        assertFalse(checkboxes.isEmpty(), "a checkbox in the Price grid rows matching " + match);
        for (Locator checkbox : checkboxes) {
            assertTrue(checkbox.isChecked(), "checkbox in the Price grid rows matching " + match + " is checked");
        }
    }

    /** Checks no checkbox of the matching Price grid rows is ticked. */
    @Then("Verify Price grid rows matching are not checked")
    public void matchingRowsAreNotChecked(Map<String, String> match) {
        List<Locator> checkboxes = grid().waitUntilLoaded().elements(match, CHECKBOX).all();
        assertFalse(checkboxes.isEmpty(), "a checkbox in the Price grid rows matching " + match);
        for (Locator checkbox : checkboxes) {
            assertFalse(checkbox.isChecked(), "checkbox in the Price grid rows matching " + match + " is not checked");
        }
    }

    /** Checks a column in every matching Price grid row (spaces ignored, numbers by value). */
    @Then("Verify {string} is {string} in Price grid rows matching")
    public void valueInMatchingRowsIs(String targetHeader, String expected, Map<String, String> match) {
        List<String> values = grid().waitUntilLoaded().values(match, targetHeader);
        assertFalse(values.isEmpty(), "a '" + targetHeader + "' cell in the Price grid rows matching " + match);
        for (String actual : values) {
            assertTrue(GridLibrary.sameValue(actual, expected), "'" + targetHeader + "' in the Price grid rows matching "
                    + match + " shows '" + actual + "', expected '" + expected + "'");
        }
    }

    /**
     * Ticks {@code checkboxHeader} in each unit's rows whose Header 4 cell has a div with {@code classPart} in its class.
     */
    @When("I check {string} in the Price grid rows with a {string} Price div for the units")
    public void checkRowsWithPriceDiv(String checkboxHeader, String classPart, List<String> units) {
        for (Locator checkbox : pages.price().checkboxesWithPriceDiv(units, classPart, checkboxHeader)) {
            checkbox.check();
            assertTrue(checkbox.isChecked(), "'" + checkboxHeader + "' checkbox of a Price grid row of the units "
                    + units + " with a '" + classPart + "' Price div is checked");
        }
    }

    /** Checks a column of at least one matching row contains the text (anywhere in the cell, case-sensitive). */
    @Then("Verify {string} contains {string} in Price grid rows matching")
    public void columnContainsInMatchingRows(String header, String text, Map<String, String> match) {
        pages.price().cellContaining(match, header, text);
    }

    /**
     * Checks a column of every matching row holds the TEST1 or TEST2 selection div (Splited "10" matches "10->20").
     */
    @Then("Verify {string} cells of Price grid rows matching show the {string} selection")
    public void selectionShown(String targetHeader, String selection, Map<String, String> match) {
        pages.price().verifySelectionShown(match, selection, targetHeader);
    }

    /**
     * Checks a column of the matching rows holds a visible element the CSS selector finds, for example
     * {@code span.something:text-is('TEST')} (text exactly) or {@code :has-text('TEST')} (contains).
     */
    @Then("Verify Price grid rows matching have {string} in column {string}")
    public void elementInColumn(String selector, String header, Map<String, String> match) {
        Locator found = pages.price().elementsInCell(match, header, selector);
        CommonActions.assertVisible(found.first(), "'" + selector + "' in column '" + header
                + "' of the Price grid rows matching " + match);
    }

    /** Clicks an element of a type in a given column of the first matching Price grid row. */
    @When("I click the {string} in column {string} of the Price grid rows matching")
    public void clickElementInColumn(String elementType, String targetHeader, Map<String, String> match) {
        Locator found = grid().waitUntilLoaded().elements(match, elementType, targetHeader);
        assertTrue(found.count() > 0,
                "a '" + elementType + "' in column '" + targetHeader + "' of the Price grid rows matching " + match);
        found.first().click();
    }
}
