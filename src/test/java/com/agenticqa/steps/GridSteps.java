package com.agenticqa.steps;

import com.agenticqa.core.TestSession;
import com.agenticqa.ui.GridActions;
import com.agenticqa.ui.GridLibrary;
import com.agenticqa.ui.SortOrder;
import com.agenticqa.ui.SortOrder.DateOrder;
import com.agenticqa.ui.SortOrder.Kind;
import com.agenticqa.pages.shared.WindowNavigator;
import com.microsoft.playwright.Locator;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.testng.Assert.assertEquals;
import static org.testng.Assert.assertFalse;
import static org.testng.Assert.assertTrue;

/**
 * Grid steps on the current window's grid, columns by header text and rows by a header | value table; see
 * docs/grid-checks.md and docs/multiple-grids.md. On a window with several grids, pick one first ("I use the grid ...").
 */
public class GridSteps {

    private static final String CHECKBOX = "checkbox";

    private final WindowNavigator windows;
    private final TestSession session;

    /** Pico injects the window navigator and the session (which keeps the grid picked per window). */
    public GridSteps(WindowNavigator windows, TestSession session) {
        this.windows = windows;
        this.session = session;
    }

    /**
     * Picks the current window's grid with this column; later grid steps on this window use it, other windows keep
     * their own. Waits for it, so a wrong or shared column fails here.
     */
    @When("I use the grid with column {string}")
    public void useGridWithColumn(String column) {
        session.useGrid(windows.current().window(), column);
        grid().waitUntilLoaded();
    }

    /**
     * Picks the current window's grid inside a locator of its page object (for grids with the same columns), like
     * "I use the grid with column ..."; waits for it.
     */
    @When("I use the grid in {string}")
    public void useGridIn(String containerName) {
        windows.current().gridIn(containerName).waitUntilLoaded();   // fails before the choice is kept
        session.useGridIn(windows.current().window(), containerName);
    }

    /** Goes back to the current window's only grid: {@code When I use the only grid}. */
    @When("I use the only grid")
    public void useOnlyGrid() {
        session.useGrid(windows.current().window(), null);
    }

    /** The grid of the current window. */
    private GridLibrary grid() {
        return windows.current().grid();
    }

    /** Waits until the grid has loaded: {@code Then Verify grid is loaded}. */
    @Then("Verify grid is loaded")
    public void gridIsLoaded() {
        grid().waitUntilLoaded();
    }

    /** Checks a column shows a value, waiting for it. */
    @Then("Verify grid column {string} contains {string}")
    public void columnContains(String header, String value) {
        assertTrue(grid().contains(header, value), "grid column '" + header + "' shows '" + value + "'");
    }

    /** Checks a column does not show a value, once the grid has loaded. */
    @Then("Verify grid column {string} does not contain {string}")
    public void columnDoesNotContain(String header, String value) {
        GridLibrary grid = grid().waitUntilLoaded();
        assertEquals(grid.cell(header, value).count(), 0,
                "grid column '" + header + "' should not show '" + value + "', but does");
    }

    /** Checks a column shows each value of a one-column table, in any order. */
    @Then("Verify grid column {string} shows")
    public void columnShows(String header, List<String> values) {
        GridLibrary grid = grid().waitUntilLoaded();
        for (String value : values) {
            assertTrue(grid.contains(header, value), "grid column '" + header + "' shows '" + value + "'");
        }
    }

    /**
     * Checks a cell in the matching row (spaces ignored, numbers by value: 70 is 70.00); the table: column header | value.
     */
    @Then("Verify {string} is {string} in grid rows matching")
    public void cellInMatchingRowIs(String targetHeader, String expected, Map<String, String> match) {
        for (String actual : grid().values(match, targetHeader)) {
            assertTrue(GridLibrary.sameValue(actual, expected), "'" + targetHeader + "' in the grid rows matching "
                    + match + " shows '" + actual + "', expected '" + expected + "'");
        }
    }

    /** Ticks the checkbox of the matching rows, wherever it is in the row. */
    @When("I check the grid rows matching")
    public void checkMatchingRow(Map<String, String> match) {
        grid().elements(match, CHECKBOX).all().forEach(Locator::check);
    }

    /** Unticks the checkbox of the matching rows. */
    @When("I uncheck the grid rows matching")
    public void uncheckMatchingRow(Map<String, String> match) {
        List<Locator> checkboxes = grid().elements(match, CHECKBOX).all();
        assertFalse(checkboxes.isEmpty(), "a checkbox in the grid rows matching " + match);
        for (Locator checkbox : checkboxes) {
            checkbox.uncheck();
            assertFalse(checkbox.isChecked(), "checkbox in the grid rows matching " + match + " is unchecked");
        }
    }

    /** Ticks the checkbox in a given column of the matching rows. */
    @When("I check {string} in the grid rows matching")
    public void checkInMatchingRow(String checkboxHeader, Map<String, String> match) {
        grid().elements(match, CHECKBOX, checkboxHeader).all().forEach(Locator::check);
    }

    /** Checks the checkbox of the matching rows is ticked. */
    @Then("Verify grid rows matching are checked")
    public void matchingRowIsChecked(Map<String, String> match) {
        for (Locator checkbox : grid().elements(match, CHECKBOX).all()) {
            assertTrue(checkbox.isChecked(), "every checkbox in the grid rows matching " + match + " is checked");
        }
    }

    /** Checks the checkbox of the matching rows is not ticked. */
    @Then("Verify grid rows matching are not checked")
    public void matchingRowIsNotChecked(Map<String, String> match) {
        for (Locator checkbox : grid().elements(match, CHECKBOX).all()) {
            assertFalse(checkbox.isChecked(), "no checkbox in the grid rows matching " + match + " is checked");
        }
    }

    /** Clicks a cell in the first matching row. */
    @When("I click {string} in the grid rows matching")
    public void clickCellInMatchingRow(String targetHeader, Map<String, String> match) {
        grid().cells(match, targetHeader).first().click();
    }

    /** Clicks an element of a type (checkbox, button, link ... or CSS) in the first matching row. */
    @When("I click the {string} in the grid rows matching")
    public void clickElementInMatchingRow(String elementType, Map<String, String> match) {
        grid().elements(match, elementType).first().click();
    }

    /** Clicks an element of a type in a given column of the first matching row. */
    @When("I click the {string} in column {string} of the grid rows matching")
    public void clickElementInColumnOfMatchingRow(String elementType, String targetHeader, Map<String, String> match) {
        grid().elements(match, elementType, targetHeader).first().click();
    }

    // ------------------------------------------------------------------------------------- columns (GridActions)

    /** Checks every column of the table is shown; fails once, naming all missing ones. */
    @Then("Verify grid columns are shown")
    public void columnsShown(List<String> headers) {
        actions().verifyColumnsVisible(headers);
    }

    /** Resizes a column by that many pixels (negative narrows) and checks the new width. */
    @When("I resize the grid column {string} by {int} pixels")
    public void resizeColumn(String header, int by) {
        actions().resizeColumn(header, by, null, null);
    }

    /** Resizes a column with a maxWidth: the width must be before + by, never more than the maximum. */
    @When("I resize the grid column {string} by {int} pixels, up to {int} pixels wide")
    public void resizeColumnUpTo(String header, int by, int maxWidth) {
        actions().resizeColumn(header, by, null, (double) maxWidth);
    }

    /** Drags the column past its maximum and checks it stops there. */
    @Then("Verify grid column {string} cannot be wider than {int} pixels")
    public void cannotBeWider(String header, int maxWidth) {
        actions().verifyMaxWidth(header, maxWidth);
    }

    /** Drags the column past its minimum and checks it stops there. */
    @Then("Verify grid column {string} cannot be narrower than {int} pixels")
    public void cannotBeNarrower(String header, int minWidth) {
        actions().verifyMinWidth(header, minWidth);
    }

    /** Clicks a column's filter button. */
    @When("I click the filter button of grid column {string}")
    public void clickFilterButton(String header) {
        actions().filterButton(header).click();
    }

    /**
     * Filters each column (headers in row 1) by the value under it and checks it; fails once, naming every failure.
     */
    @Then("Verify grid header filter feature")
    public void verifyFilters(List<List<String>> table) {
        List<String> headers = table.get(0);
        List<String> values = table.size() > 1 ? table.get(1) : List.of();
        Map<String, String> columns = new LinkedHashMap<>();
        List<String> missing = new java.util.ArrayList<>();
        for (int i = 0; i < headers.size(); i++) {
            String value = i < values.size() && values.get(i) != null ? values.get(i).trim() : "";
            if (value.isEmpty()) missing.add(headers.get(i));
            columns.put(headers.get(i), value);
        }
        if (!missing.isEmpty()) {
            throw new IllegalArgumentException("Give a value to filter by under each header, in a second row; none under: "
                    + String.join(", ", missing));
        }
        actions().verifyFilters(columns);
    }

    /**
     * Sorts each column both ways and checks it; fails once at the end. An optional second row gives the kinds
     * (number, date, time, text, natural, auto; "date MDY" for month first).
     */
    @Then("Verify grid headers sorting functionality")
    public void verifySorting(List<List<String>> table) {
        List<String> headers = table.get(0);
        List<String> kinds = table.size() > 1 ? table.get(1) : List.of();
        Map<String, Kind> columns = new LinkedHashMap<>();
        DateOrder order = null;
        for (int i = 0; i < headers.size(); i++) {
            String[] parts = (i < kinds.size() && kinds.get(i) != null ? kinds.get(i).trim() : "").split("\\s+");
            columns.put(headers.get(i), SortOrder.kind(parts[0]));
            if (parts.length > 1) order = parts[1].equalsIgnoreCase("MDY") ? DateOrder.MDY : DateOrder.DMY;
        }
        actions().verifySorting(columns, order);
    }

    /** The current window's grid, loaded, and what a test does to it. */
    private GridActions actions() {
        return grid().waitUntilLoaded().actions();
    }
}
