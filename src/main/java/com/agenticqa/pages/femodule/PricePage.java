package com.agenticqa.pages.femodule;

import com.agenticqa.pages.PageComponent;
import com.agenticqa.pages.Window;
import com.agenticqa.pages.shared.CommonActions;
import com.agenticqa.pages.shared.WindowNavigator;
import com.agenticqa.ui.BrowserWindow;
import com.agenticqa.ui.GridLibrary;
import com.agenticqa.healing.Healer;
import com.agenticqa.healing.HealingPage;
import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.options.WaitForSelectorState;
import org.testng.Assert;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * Page object of the Price window, opened with {@code windows.switchToWindow(Window.PRICE_BOOKING)}
 * ({@link WindowNavigator}). Steps talk to this class and never use selectors themselves.
 * <p>
 * Its locators are written here, one field each (a method for one that takes a value), on a self-healing page ({@link HealingPage}); elements that
 * may rightly be missing, and selectors searched inside a grid cell, never heal.
 * <p>
 * The grid's cells of a column in rows you already have, with {@link GridLibrary#cellIn}: call {@code all()} on
 * the cells, not on the rows (an AG Grid row has a pinned and a scrolling part, and only one holds the column):
 * <pre>
 * GridLibrary grid = pricePage.grid().waitUntilLoaded();
 * Locator rows = grid.rows(Map.of("Header 1", "Value A"));
 * for (Locator cell : grid.cellIn(rows, "Header 4").all()) {     // one Header 4 cell per matching row
 *     CommonActions.assertVisible(cell, "a Header 4 cell of the Value A rows");
 * }
 * List&lt;Locator&gt; values = grid.cellIn(rows, "Header 1").all(); // same rows, same order
 * </pre>
 */
public class PricePage implements PageComponent {

    /**
     * The browser page title (the tab) of the Price window: the text of the option that opens it
     * ({@link Window#PRICE_BOOKING}), because {@link WindowNavigator} checks the new window's title against it.
     */
    public static final String PAGE_TITLE = Window.PRICE_BOOKING.text();

    /** The grid column that shows ranges such as "10->20" (see {@link #verifySelectionShown}). */
    public static final String SPLIT_HEADER = "Splited";

    /** The grid column whose cell holds the TEST1 div (see {@link #test1Cells}). */
    public static final String MARKER_HEADER = "Price";

    /** The grid column that shows a row's unit (see {@link #checkboxesWithPriceDiv}). */
    public static final String UNIT_HEADER = "Unit";

    /** What separates the two sides of a {@value #SPLIT_HEADER} range, as in "10->20". */
    public static final String RANGE = "->";

    /** Selection divs, searched inside a grid cell (never healed): a div right inside the cell. */
    public static final Map<String, String> SELECTION_DIVS = Map.of(
            "TEST1", ":scope > div[class*='model1']",
            "TEST2", ":scope > div[class*='model2']");

    /** The TEST1 marker, a div anywhere in a Header 4 cell whose class contains TEST1 (never healed). */
    public static final String TEST1_MARKER = "div[class*='TEST1']";

    /** The window; its locators heal. */
    private final Page page;

    /** The same window; its locators never heal. */
    private final Page plainPage;

    private final Healer healer;

    /** The filter button. */
    public final Locator filterButton;

    /** The Search Data button. */
    public final Locator searchDataButton;

    /** The option list of the open TEST1/TEST2 dropdown; only there while open, so never healed. */
    public final Locator dropdownList;

    /** The grid rows (a header row has role=row too); never healed. */
    public final Locator rows;

    /**
     * Wraps the Price window.
     *
     * @param page   the Playwright page of the new window
     * @param healer this scenario's healer
     */
    public PricePage(Page page, Healer healer) {
        this.page = HealingPage.of(page, healer, this);
        this.plainPage = HealingPage.plain(page);
        this.healer = healer;
        this.filterButton = this.page.getByTestId("filter");
        this.searchDataButton = this.page.locator("button[type='button'][data-testid='search']:has(div:text-is('Search Data'))");
        this.dropdownList = this.plainPage.locator("ul.dropdownK5");
        this.rows = this.plainPage.locator("div[role='row']");
    }

    @Override
    public Page window() {
        return plainPage;
    }

    @Override
    public Healer healer() {
        return healer;
    }

    /** @return the Playwright page of the Price window (plain), for anything this page object does not offer yet */
    public Page page() {
        return plainPage;
    }

    /**
     * The input of a TEST dropdown, by its label.
     *
     * @param label the dropdown's label, for example "TEST1" (bookings) or "TEST2" (days)
     * @return the input
     */
    public Locator dropdownInput(String label) {
        return page.locator("div.dropdownk2-container:has(p:text-is('" + label + "')) input[data-testid='dropdownk2-input']");
    }

    /**
     * An option of the open TEST1/TEST2 dropdown: the li whose p shows its text.
     *
     * @param option its text, exactly as shown
     * @return the option
     */
    public Locator dropdownOption(String option) {
        return page.locator("ul.dropdownK5 li:has(p:text-is('" + option + "'))");
    }

    /**
     * Clicks the filter button of the Price window.
     *
     * @return this page
     */
    public PricePage openFilter() {
        filterButton.click();
        return this;
    }

    /**
     * Selects bookings in the TEST1 dropdown ({@link #dropdownInput}): opens it and clicks each option, the li whose p shows
     * that text: {@code pricePage.selectBookings("Value A", "Value B")}. The list is left open; close it with
     * {@link #closeDropdown()}, or use {@link #applySearchs}.
     *
     * @param bookings the option texts, exactly as shown
     * @return this page
     */
    public PricePage selectBookings(String... bookings) {
        selectFromDropdown(dropdownInput("TEST1"), bookings);
        return this;
    }

    /**
     * Selects days in the TEST2 dropdown, like {@link #selectBookings}:
     * {@code pricePage.selectDays("Monday", "Friday")}.
     *
     * @param days the option texts, exactly as shown
     * @return this page
     */
    public PricePage selectDays(String... days) {
        selectFromDropdown(dropdownInput("TEST2"), days);
        return this;
    }

    /**
     * Selects bookings and days, closing each list with Escape: {@code pricePage.applySearchs(List.of("Value A"),
     * List.of("Monday", "Friday"))}. The bookings list is closed before the days dropdown is opened, so it cannot
     * cover the days input, and the days list is closed at the end, so the next step sees the page.
     *
     * @param bookings the booking texts for the TEST1 dropdown
     * @param days     the day texts for the TEST2 dropdown
     * @return this page
     */
    public PricePage applySearchs(List<String> bookings, List<String> days) {
        selectBookings(bookings.toArray(String[]::new));
        closeDropdown();
        selectDays(days.toArray(String[]::new));
        closeDropdown();
        return this;
    }

    /**
     * Closes the open dropdown list with Escape and waits until it is gone.
     *
     * @return this page
     */
    public PricePage closeDropdown() {
        page.keyboard().press("Escape");
        dropdownList.waitFor(new Locator.WaitForOptions().setState(WaitForSelectorState.HIDDEN));
        return this;
    }

    /**
     * Opens a dropdown by clicking its input, then clicks each option. Before every option it checks that the list
     * is open, and opens it again if a click closed it (some dropdowns close after each choice).
     */
    private void selectFromDropdown(Locator input, String... options) {
        input.click();
        for (String option : options) {
            if (!dropdownList.isVisible()) input.click();
            dropdownOption(option).click();   // waits for the list and the option
        }
    }

    /**
     * Counts the grid rows ({@code div[role='row']}) after waiting until the first one is visible, because the
     * grid fills in after the window has loaded and a count does not wait by itself.
     *
     * @return the number of rows, a header row included if the grid marks it role=row
     */
    public int rowCount() {
        rows.first().waitFor(new Locator.WaitForOptions().setState(WaitForSelectorState.VISIBLE));
        return rows.count();
    }

    /**
     * Waits for the grid to load, searches a column for a value and ticks the checkbox in a given column of every
     * row that shows it: {@code pricePage.checkGridRow("Header 1", "Value A", "Select")}.
     *
     * @param searchHeader   the column to search, by its header text, for example "Header 1"
     * @param value          the value to find in it, exactly as shown
     * @param checkboxHeader the column that holds the checkbox, by its header text
     * @return this page
     * @throws AssertionError if the grid does not load or the value is not in the column
     */
    public PricePage checkGridRow(String searchHeader, String value, String checkboxHeader) {
        grid().waitUntilLoaded().elements(Map.of(searchHeader, value), "checkbox", checkboxHeader).all()
                .forEach(Locator::check);
        return this;
    }

    /**
     * Checks that the cell of column {@code targetHeader} in every Price grid row matching {@code match} holds the
     * div of a selection: for TEST1 the cell's div whose class contains model1, for TEST2 the one whose class
     * contains model2 ({@link #SELECTION_DIVS}):
     * {@code pricePage.verifySelectionShown(Map.of("Header 1", "Value A", "Splited", "10"), "TEST1", "Header 4")}.
     * <p>
     * The {@value #SPLIT_HEADER} column shows ranges such as "10->20": a single value ("10" or "20") matches a row
     * if either side is that value, and a range ("10->20") matches only that range. Other columns match as usual.
     *
     * @param match        column header text to the value that column must show
     * @param selection    TEST1 or TEST2 (case ignored)
     * @param targetHeader the column whose cells must hold the div, for example "Header 4"
     * @return this page
     * @throws AssertionError           if no row matches, or a matching cell does not hold the div
     * @throws IllegalArgumentException if the selection is not TEST1 or TEST2
     */
    public PricePage verifySelectionShown(Map<String, String> match, String selection, String targetHeader) {
        String divLocator = SELECTION_DIVS.get(selection.trim().toUpperCase(Locale.ROOT));
        if (divLocator == null) {
            throw new IllegalArgumentException("Selection must be TEST1 or TEST2, not '" + selection + "'");
        }
        GridLibrary grid = grid().waitUntilLoaded();
        String split = match.get(SPLIT_HEADER);
        List<Locator> cells = new ArrayList<>();
        if (split == null || split.contains(RANGE)) {
            // no Splited value, or a whole range ("10->20"): the usual match
            cells.addAll(grid.cells(match, targetHeader).all());
        } else {
            // one side ("10"): every Splited range shown, in the rows the other columns match, with that side
            Map<String, String> others = new LinkedHashMap<>(match);
            others.remove(SPLIT_HEADER);
            List<String> shown = others.isEmpty() ? grid.columnValues(SPLIT_HEADER) : grid.values(others, SPLIT_HEADER);
            List<String> ranges = shown.stream().distinct().filter(range -> hasSide(range, split)).toList();
            if (ranges.isEmpty()) {
                Assert.fail("No Price grid row whose '" + SPLIT_HEADER + "' range has the side '" + split
                        + "', among the rows matching " + match + " (shown: " + shown + ")");
            }
            for (String range : ranges) {
                Map<String, String> exact = new LinkedHashMap<>(others);
                exact.put(SPLIT_HEADER, range);
                cells.addAll(grid.cells(exact, targetHeader).all());
            }
        }
        Assert.assertFalse(cells.isEmpty(),
                "a '" + targetHeader + "' cell in the Price grid rows matching " + match);
        for (Locator cell : cells) {
            CommonActions.assertVisible(cell.locator(divLocator),
                    "the " + selection + " div in the '" + targetHeader + "' cell of the Price grid rows matching "
                            + match);
        }
        return this;
    }

    /**
     * The cells of column {@code targetHeader} in the Price grid rows that match {@code match} and are TEST1 rows.
     * It matches first, then filters: of the rows showing every value of {@code match}, it keeps those whose
     * {@value #MARKER_HEADER} cell holds a div whose class contains TEST1 ({@link #TEST1_MARKER}):
     * {@code pricePage.test1Cells(Map.of("Header 1", "Value A"), "Header 2")}.
     *
     * @param match        column header text to the value that column must show
     * @param targetHeader the column whose cells are wanted
     * @return the cells, one per TEST1 row (use them like any Locator: textContent(), click() ...)
     * @throws AssertionError if no row matches, or none of the matching rows has the TEST1 div
     */
    public List<Locator> test1Cells(Map<String, String> match, String targetHeader) {
        GridLibrary grid = grid().waitUntilLoaded();
        Locator rows = grid.rows(match);
        List<Locator> markerCells = grid.cellIn(rows, MARKER_HEADER).all();   // one per row, same order
        List<Locator> targetCells = grid.cellIn(rows, targetHeader).all();
        Assert.assertEquals(markerCells.size(), targetCells.size(), "'" + MARKER_HEADER + "' and '" + targetHeader
                + "' cells in the Price grid rows matching " + match + " (one of each per row)");
        List<Locator> test1 = new ArrayList<>();
        for (int i = 0; i < targetCells.size(); i++) {
            if (markerCells.get(i).locator(TEST1_MARKER).count() > 0) {
                test1.add(targetCells.get(i));
            }
        }
        if (test1.isEmpty()) {
            Assert.fail("None of the " + targetCells.size() + " Price grid rows matching " + match
                    + " has a TEST1 div in its '" + MARKER_HEADER + "' cell");
        }
        return test1;
    }

    /**
     * The cells of column {@code header} in the Price grid rows matching {@code match} whose text contains
     * {@code text} (case-sensitive): {@code pricePage.cellsContaining(Map.of("Header 1", "Value A"), "Range",
     * "TESTRANGE")}.
     *
     * @param match  column header text to the value that column must show
     * @param header the column to look in
     * @param text   the text the cell must contain
     * @return the cells, one per row that has it
     * @throws AssertionError if no row matches, or none of the matching rows has the text in that column
     */
    public List<Locator> cellsContaining(Map<String, String> match, String header, String text) {
        GridLibrary grid = grid().waitUntilLoaded();
        List<Locator> cells = grid.cellIn(grid.rows(match), header).all().stream()
                .filter(cell -> cell.innerText().contains(text))
                .toList();
        if (cells.isEmpty()) {
            Assert.fail("No Price grid row matching " + match + " has '" + text + "' in its '" + header + "' cell");
        }
        return cells;
    }

    /**
     * The same cells as {@link #cellsContaining}, as one filtered Locator instead of a list:
     * {@code pricePage.cellContaining(Map.of("Header 1", "Value A"), "Range", "TESTRANGE")}. The filter runs in
     * the browser on every use, so the Locator follows the grid after a refresh. The text is matched the same way:
     * contained anywhere in the cell, case-sensitive, taken literally.
     * <p>
     * It may find several cells: use {@code first()}, {@code nth(i)} or {@code all()} for actions such as click()
     * or innerText(), which fail on a Locator that finds more than one element.
     *
     * @param match  column header text to the value that column must show
     * @param header the column to look in
     * @param text   the text the cell must contain
     * @return the cells (one Locator, one or more cells)
     * @throws AssertionError if no row matches, or none of the matching rows has the text in that column
     */
    public Locator cellContaining(Map<String, String> match, String header, String text) {
        GridLibrary grid = grid().waitUntilLoaded();
        Locator cell = grid.cellIn(grid.rows(match), header)
                .filter(new Locator.FilterOptions().setHasText(literally(text)));
        if (cell.all().isEmpty()) {
            Assert.fail("No Price grid row matching " + match + " has '" + text + "' in its '" + header + "' cell");
        }
        return cell;
    }

    /**
     * The elements a CSS selector finds inside the {@code header} cells of the Price grid rows matching
     * {@code match}, at any depth in the cell:
     * <pre>
     * pricePage.elementsInCell(Map.of("Header 1", "Value A"), "Header 4", "span.something").first().click();
     * pricePage.elementsInCell(match, "Header 4", "span[class*='price']");   // class contains "price"
     * pricePage.elementsInCell(match, "Header 2", "div.badge.active");       // both classes
     * pricePage.elementsInCell(match, "Header 2", "span[title='Locked']");   // any attribute
     * </pre>
     * The Locator is searched again on every use; it may find several elements (one or more per row), so use
     * {@code first()}, {@code nth(i)} or {@code all()} to act on one.
     *
     * @param match    column header text to the value that column must show
     * @param header   the column whose cells hold the element, for example "Header 4"
     * @param selector a CSS selector, for example "span.something"
     * @return the elements (one Locator, one or more elements)
     * @throws AssertionError if no row matches, or no matching row has such an element in that cell
     */
    public Locator elementsInCell(Map<String, String> match, String header, String selector) {
        Locator elements = grid().waitUntilLoaded().cells(match, header).locator(selector);
        if (elements.all().isEmpty()) {
            Assert.fail("No Price grid row matching " + match + " has '" + selector + "' in its '" + header + "' cell");
        }
        return elements;
    }

    /**
     * The checkboxes in column {@code checkboxHeader} of the Price grid rows of the given units whose
     * {@value #MARKER_HEADER} cell holds a div whose class contains {@code classPart}:
     * {@code pricePage.checkboxesWithPriceDiv(List.of("TEST1", "TEST2"), "PRICE1", "Select")}.
     * <p>
     * For each unit it filters the rows whose {@value #UNIT_HEADER} is that unit to those whose Header 4 cell has the
     * div, then takes the checkbox in their {@code checkboxHeader} cell. A unit without such a row is skipped.
     * <p>
     * The checkbox column must be in the same part of the row as the Price column: on an AG Grid where one of
     * them is pinned and the other is not, the filtered rows do not contain the checkbox and none is found.
     *
     * @param units          the {@value #UNIT_HEADER} values, each one row lookup
     * @param classPart      the text the div's class must contain, for example "PRICE1" (case-sensitive)
     * @param checkboxHeader the column that holds the checkbox, by its header text, for example "Select"
     * @return the checkboxes, of all units together
     * @throws AssertionError if a unit has no row at all, or no row of any unit has the div (and a checkbox)
     */
    public List<Locator> checkboxesWithPriceDiv(List<String> units, String classPart, String checkboxHeader) {
        GridLibrary grid = grid().waitUntilLoaded();
        List<Locator> checkboxes = new ArrayList<>();
        for (String unit : units) {
            Locator rows = priceDivRows(grid, Map.of(UNIT_HEADER, unit), classPart);   // none: unit skipped
            checkboxes.addAll(grid.cellIn(rows, checkboxHeader).locator("input[type='checkbox']").all());
        }
        if (checkboxes.isEmpty()) {
            Assert.fail("No Price grid row of the units " + units + " has a '" + classPart + "' div in its '"
                    + MARKER_HEADER + "' cell and a checkbox in its '" + checkboxHeader + "' cell (the two columns"
                    + " must be in the same part of the row: not one pinned and the other not)");
        }
        return checkboxes;
    }

    private Locator priceDivRows(GridLibrary grid, Map<String, String> match, String classPart) {
        Locator priceCell = grid.cellIn(page.locator(":scope"), MARKER_HEADER);   // searched inside each row
        return grid.rows(match).filter(new Locator.FilterOptions()
                .setHas(priceCell.locator("div[class*='" + classPart + "']")));
    }

    /**
     * A case-sensitive pattern for text contained anywhere, special characters taken literally. Playwright runs it
     * as a JavaScript regex in the browser, so they are escaped one by one (Java's Pattern.quote uses \Q...\E,
     * which JavaScript does not know).
     */
    private static Pattern literally(String text) {
        return Pattern.compile(text.replaceAll("[\\\\^$.|?*+()\\[\\]{}]", "\\\\$0"));
    }

    /**
     * Tells whether a {@value #SPLIT_HEADER} value is the given value or a range with it on either side: "10->20"
     * has the sides 10 and 20 (numbers by value, so "10.00" counts as 10).
     */
    private static boolean hasSide(String shown, String side) {
        return Arrays.stream(shown.split(Pattern.quote(RANGE)))
                .anyMatch(part -> GridLibrary.sameValue(part, side));
    }

    /**
     * Checks that the Price window is shown and ready: its browser page title is {@link #PAGE_TITLE} and its Search
     * Data button is visible, then the window has finished loading. {@link WindowNavigator} calls it when it opens
     * the Price window, so the next step only runs once the window's controls are there.
     *
     * @return this page
     * @throws AssertionError if the title or the Search Data button is not shown within ui.waits.assertionMs
     */
    @Override
    public PricePage verifyDisplayed() {
        CommonActions.assertTitle(page, PAGE_TITLE);
        CommonActions.assertVisible(searchDataButton, "the Price window's Search Data button");
        shared().waitUntilReady();
        return this;
    }

    /**
     * Maximizes the window on the screen, like its maximize button ({@link BrowserWindow#maximize}).
     *
     * @return this page
     */
    public PricePage maximize() {
        BrowserWindow.maximize(plainPage);
        return this;
    }

    /**
     * Makes the page fill its window ({@link BrowserWindow#resize}).
     *
     * @return this page
     */
    public PricePage resize() {
        BrowserWindow.resize(plainPage);
        return this;
    }
}
