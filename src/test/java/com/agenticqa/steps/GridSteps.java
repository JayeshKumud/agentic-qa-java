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
 * Steps for the data grid ({@link GridLibrary}). They work on the grid of the window the scenario is on: the home
 * page, or the window the last switch opened. Columns are named by their header text, values exactly as shown.
 * <pre>
 * Then the grid is loaded
 * Then the grid column "Header 1" contains "Value A"
 * Then the grid column "Header 1" does not contain "Value X"
 * Then the grid column "Header 1" shows
 *   | Value A |
 *   | Value C |
 * </pre>
 * A row is found by one or more columns: end the step with "matching" and give the columns and values as a
 * two-column table (header | value). Every row that shows all of them is used: check, uncheck and the checks
 * work on each of those rows, a click clicks the first:
 * <pre>
 * Then in the grid rows matching, "Email" is "coe@example.com"
 *   | Name | COE   |
 *   | Role | Admin |
 * When I check the grid rows matching
 * When I uncheck the grid rows matching
 * When I check "Select" in the grid rows matching
 * Then the grid rows matching are checked
 * Then the grid rows matching are not checked
 * When I click "Email" in the grid rows matching
 * When I click the "button" in the grid rows matching
 * When I click the "link" in column "Header 3" of the grid rows matching
 * </pre>
 * The element type is checkbox, radio, button, link, input, dropdown or image, or a CSS selector such as
 * {@code "[data-testid='edit']"} ({@link GridLibrary#elements(java.util.Map, String)}).
 * <p>
 * On a window with several grids, pick one first by a column only it has; every later grid step on that window,
 * these and the Price grid steps, then works on it:
 * <pre>
 * When I use the grid with column "Header 1"
 * When I check the grid rows matching
 *   | Header 1 | Value A |
 * When I use the grid with column "Header 3"
 * When I use the only grid
 * </pre>
 * Grids that show the same columns are picked by the element they are in, a locator method of the page object:
 * <pre>
 * When I use the grid in "firstGrid"
 * </pre>
 * Columns ({@link GridActions}): shown, resized, their filter button:
 * <pre>
 * Then the grid columns are shown
 *   | Header 1 |
 *   | Header 4 |
 * When I resize the grid column "Header 4" by 20 pixels
 * When I resize the grid column "Header 4" by 200 pixels, up to 250 pixels wide
 * Then the grid column "Header 4" cannot be wider than 250 pixels
 * Then the grid column "Header 4" cannot be narrower than 50 pixels
 * When I click the filter button of grid column "Header 2"
 * </pre>
 * Filtering: each column filtered by the value under it, through the filter value named it, and checked:
 * <pre>
 * Then verify grid header filter feature
 *   | Header 2 | Header 1 |
 *   | Value Z  | Value A  |
 * </pre>
 * Sorting, by clicking headers: each column sorted ascending, checked, then descending, checked. Kinds are worked
 * out from the values, or given in a second row (number, date, time, text, natural for codes like Item 10, auto;
 * "date MDY" for month-first dates). A date or a time is found whatever is around it (27/05/2011 x1:06, K5:22):
 * <pre>
 * Then verify the grid headers sorting functionality
 *   | Header 4 | Header 5 | Header 2 | Header 1 |
 *   | number   | date     | text     | natural  |
 * </pre>
 */
public class GridSteps {

    private static final String CHECKBOX = "checkbox";

    private final WindowNavigator windows;
    private final TestSession session;

    /**
     * Receives the scenario's window navigator and session from PicoContainer.
     *
     * @param windows knows which window the scenario is on
     * @param session the per-scenario session, which keeps the grid chosen per window
     */
    public GridSteps(WindowNavigator windows, TestSession session) {
        this.windows = windows;
        this.session = session;
    }

    /**
     * Picks the grid of the current window that has a column with this header, for windows with several grids:
     * {@code When I use the grid with column "Header 1"}. Every later grid step on this window (GridSteps and
     * PriceSteps, and the page methods they call) works on that grid, until another grid is picked; other windows
     * keep their own choice. Waits until that grid has loaded, so a wrong or shared column fails here.
     *
     * @param column the header text of a column only that grid has
     */
    @When("I use the grid with column {string}")
    public void useGridWithColumn(String column) {
        session.useGrid(windows.current().window(), column);
        grid().waitUntilLoaded();
    }

    /**
     * Picks the grid of the current window that is in an element of its page, for windows whose grids no column
     * tells apart (they show the same columns): {@code When I use the grid in "firstGrid"}. The name is a
     * locator method of the current page object, for example {@code public final Locator firstGrid}. Every later grid
     * step on this window works on that grid, as after "I use the grid with column ...". Waits until that grid has
     * loaded, so an unknown name, an empty container or one with several grids fails here.
     *
     * @param containerName the locator name of the element the grid is in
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

    /** Waits until the grid has loaded: {@code Then the grid is loaded}. */
    @Then("the grid is loaded")
    public void gridIsLoaded() {
        grid().waitUntilLoaded();
    }

    /**
     * Checks that a column shows a value (waits for it): {@code Then the grid column "Header 1" contains "Value A"}.
     *
     * @param header the column header's text
     * @param value  the value, exactly as shown
     */
    @Then("the grid column {string} contains {string}")
    public void columnContains(String header, String value) {
        assertTrue(grid().contains(header, value), "grid column '" + header + "' shows '" + value + "'");
    }

    /**
     * Checks that a column does not show a value, once the grid has loaded:
     * {@code Then the grid column "Header 1" does not contain "Value X"}.
     *
     * @param header the column header's text
     * @param value  the value, exactly as shown
     */
    @Then("the grid column {string} does not contain {string}")
    public void columnDoesNotContain(String header, String value) {
        GridLibrary grid = grid().waitUntilLoaded();
        assertEquals(grid.cell(header, value).count(), 0,
                "grid column '" + header + "' should not show '" + value + "', but does");
    }

    /**
     * Checks that a column shows each value of a one-column table, in any order:
     * <pre>
     * Then the grid column "Header 1" shows
     *   | Value A |
     *   | Value C |
     * </pre>
     *
     * @param header the column header's text
     * @param values the values that must be shown
     */
    @Then("the grid column {string} shows")
    public void columnShows(String header, List<String> values) {
        GridLibrary grid = grid().waitUntilLoaded();
        for (String value : values) {
            assertTrue(grid.contains(header, value), "grid column '" + header + "' shows '" + value + "'");
        }
    }

    /**
     * Checks a cell in the row that shows all the table's values:
     * <pre>
     * Then in the grid rows matching, "Email" is "coe@example.com"
     *   | Name | COE   |
     *   | Role | Admin |
     * </pre>
     *
     * @param targetHeader the column to check in that row
     * @param expected     the value it must show (spaces around it ignored; numbers by value: 70 is 70.00)
     * @param match        the table: column header | value, one row per column
     */
    @Then("in the grid rows matching, {string} is {string}")
    public void cellInMatchingRowIs(String targetHeader, String expected, Map<String, String> match) {
        for (String actual : grid().values(match, targetHeader)) {
            assertTrue(GridLibrary.sameValue(actual, expected), "'" + targetHeader + "' in the grid rows matching "
                    + match + " shows '" + actual + "', expected '" + expected + "'");
        }
    }

    /**
     * Ticks the checkbox of the row that shows all the table's values, wherever it is in the row:
     * {@code When I check the grid rows matching} + table.
     *
     * @param match the table: column header | value
     */
    @When("I check the grid rows matching")
    public void checkMatchingRow(Map<String, String> match) {
        grid().elements(match, CHECKBOX).all().forEach(Locator::check);
    }

    /**
     * Unticks the checkbox of the row that shows all the table's values:
     * {@code When I uncheck the grid rows matching} + table.
     *
     * @param match the table: column header | value
     */
    @When("I uncheck the grid rows matching")
    public void uncheckMatchingRow(Map<String, String> match) {
        List<Locator> checkboxes = grid().elements(match, CHECKBOX).all();
        assertFalse(checkboxes.isEmpty(), "a checkbox in the grid rows matching " + match);
        for (Locator checkbox : checkboxes) {
            checkbox.uncheck();
            assertFalse(checkbox.isChecked(), "checkbox in the grid rows matching " + match + " is unchecked");
        }
    }

    /**
     * Ticks the checkbox in a given column of the row that shows all the table's values:
     * {@code When I check "Select" in the grid rows matching} + table.
     *
     * @param checkboxHeader the column that holds the checkbox
     * @param match          the table: column header | value
     */
    @When("I check {string} in the grid rows matching")
    public void checkInMatchingRow(String checkboxHeader, Map<String, String> match) {
        grid().elements(match, CHECKBOX, checkboxHeader).all().forEach(Locator::check);
    }

    /**
     * Checks that the checkbox of the row that shows all the table's values is ticked:
     * {@code Then the grid rows matching are checked} + table.
     *
     * @param match the table: column header | value
     */
    @Then("the grid rows matching are checked")
    public void matchingRowIsChecked(Map<String, String> match) {
        for (Locator checkbox : grid().elements(match, CHECKBOX).all()) {
            assertTrue(checkbox.isChecked(), "every checkbox in the grid rows matching " + match + " is checked");
        }
    }

    /**
     * Checks that the checkbox of the row that shows all the table's values is not ticked:
     * {@code Then the grid rows matching are not checked} + table.
     *
     * @param match the table: column header | value
     */
    @Then("the grid rows matching are not checked")
    public void matchingRowIsNotChecked(Map<String, String> match) {
        for (Locator checkbox : grid().elements(match, CHECKBOX).all()) {
            assertFalse(checkbox.isChecked(), "no checkbox in the grid rows matching " + match + " is checked");
        }
    }

    /**
     * Clicks a cell in the row that shows all the table's values:
     * {@code When I click "Email" in the grid rows matching} + table.
     *
     * @param targetHeader the column whose cell is clicked
     * @param match        the table: column header | value
     */
    @When("I click {string} in the grid rows matching")
    public void clickCellInMatchingRow(String targetHeader, Map<String, String> match) {
        grid().cells(match, targetHeader).first().click();
    }

    /**
     * Clicks an element of a type anywhere in the row that shows all the table's values:
     * {@code When I click the "button" in the grid rows matching} + table.
     *
     * @param elementType checkbox, radio, button, link, input, dropdown, image, or a CSS selector
     * @param match       the table: column header | value
     */
    @When("I click the {string} in the grid rows matching")
    public void clickElementInMatchingRow(String elementType, Map<String, String> match) {
        grid().elements(match, elementType).first().click();
    }

    /**
     * Clicks an element of a type in a given column of the row that shows all the table's values:
     * {@code When I click the "link" in column "Header 3" of the grid rows matching} + table.
     *
     * @param elementType  checkbox, radio, button, link, input, dropdown, image, or a CSS selector
     * @param targetHeader the column that holds the element, by its header text
     * @param match        the table: column header | value
     */
    @When("I click the {string} in column {string} of the grid rows matching")
    public void clickElementInColumnOfMatchingRow(String elementType, String targetHeader, Map<String, String> match) {
        grid().elements(match, elementType, targetHeader).first().click();
    }

    // ------------------------------------------------------------------------------------- columns (GridActions)

    /**
     * Checks that every column of the table is shown; fails once, naming all missing ones:
     * {@code Then the grid columns are shown} with one header per row.
     *
     * @param headers the header texts
     */
    @Then("the grid columns are shown")
    public void columnsShown(List<String> headers) {
        actions().verifyColumnsVisible(headers);
    }

    /**
     * Resizes a column by that many pixels (negative narrows) and checks the new width:
     * {@code When I resize the grid column "Header 4" by 20 pixels}.
     *
     * @param header the column
     * @param by     px to add
     */
    @When("I resize the grid column {string} by {int} pixels")
    public void resizeColumn(String header, int by) {
        actions().resizeColumn(header, by, null, null);
    }

    /**
     * The same for a column with a maxWidth: the width must be before + by, but never more than the maximum.
     *
     * @param header   the column
     * @param by       px to add
     * @param maxWidth the column's maxWidth
     */
    @When("I resize the grid column {string} by {int} pixels, up to {int} pixels wide")
    public void resizeColumnUpTo(String header, int by, int maxWidth) {
        actions().resizeColumn(header, by, null, (double) maxWidth);
    }

    /**
     * Drags the column past its maximum and checks it stops there.
     *
     * @param header   the column
     * @param maxWidth its maxWidth
     */
    @Then("the grid column {string} cannot be wider than {int} pixels")
    public void cannotBeWider(String header, int maxWidth) {
        actions().verifyMaxWidth(header, maxWidth);
    }

    /**
     * Drags the column past its minimum and checks it stops there.
     *
     * @param header   the column
     * @param minWidth its minWidth
     */
    @Then("the grid column {string} cannot be narrower than {int} pixels")
    public void cannotBeNarrower(String header, int minWidth) {
        actions().verifyMinWidth(header, minWidth);
    }

    /**
     * Clicks a column's filter button: {@code When I click the filter button of grid column "Header 2"}.
     *
     * @param header the column
     */
    @When("I click the filter button of grid column {string}")
    public void clickFilterButton(String header) {
        actions().filterButton(header).click();
    }

    /**
     * Checks each column's header filter in turn: the headers are the first row, the value to filter each by is
     * under it. Opens the filter, ticks the value, checks the column then shows only that value, and clears the
     * filter. Checks all, then fails once, naming every failure.
     *
     * @param table the headers, then the values
     */
    @Then("verify grid header filter feature")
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
     * Checks the sorting of each column of the table both ways: sorts it ascending and checks its values, then
     * descending and checks them again; checks all, then fails once, naming every failure. A second row gives each
     * column's kind (number, date, time, text, natural, auto; "date MDY" for month-first dates); without it each
     * kind is worked out from the values.
     *
     * @param table the headers, then optionally their kinds
     */
    @Then("verify the grid headers sorting functionality")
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
