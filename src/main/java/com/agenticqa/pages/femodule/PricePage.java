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
 * Page object of the Price window ({@code windows.switchToWindow(Window.PRICE_BOOKING)}). For cells of rows you
 * have, use {@code grid.cellIn(rows, header).all()}, not all() on the rows (AG Grid rows have two parts).
 */
public class PricePage implements PageComponent {

    /** The Price window's title: its dropdown option's text, which WindowNavigator checks. */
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

    /** Wraps the Price window. */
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

    /** The input of a TEST dropdown, by its label: "TEST1" (bookings) or "TEST2" (days). */
    public Locator dropdownInput(String label) {
        return page.locator("div.dropdownk2-container:has(p:text-is('" + label + "')) input[data-testid='dropdownk2-input']");
    }

    /** An option of the open TEST1/TEST2 dropdown, by its exact text. */
    public Locator dropdownOption(String option) {
        return page.locator("ul.dropdownK5 li:has(p:text-is('" + option + "'))");
    }

    /** Clicks the filter button of the Price window. */
    public PricePage openFilter() {
        filterButton.click();
        return this;
    }

    /** Selects options of the TEST1 dropdown and leaves the list open (see {@link #applySearchs}). */
    public PricePage selectBookings(String... bookings) {
        selectFromDropdown(dropdownInput("TEST1"), bookings);
        return this;
    }

    /** Selects options of the TEST2 dropdown, like {@link #selectBookings}. */
    public PricePage selectDays(String... days) {
        selectFromDropdown(dropdownInput("TEST2"), days);
        return this;
    }

    /** Selects bookings and days, closing each list with Escape so it never covers the next input. */
    public PricePage applySearchs(List<String> bookings, List<String> days) {
        selectBookings(bookings.toArray(String[]::new));
        closeDropdown();
        selectDays(days.toArray(String[]::new));
        closeDropdown();
        return this;
    }

    /** Closes the open dropdown list with Escape and waits until it is gone. */
    public PricePage closeDropdown() {
        page.keyboard().press("Escape");
        dropdownList.waitFor(new Locator.WaitForOptions().setState(WaitForSelectorState.HIDDEN));
        return this;
    }

    /** Opens a dropdown and clicks each option, reopening the list if a click closed it. */
    private void selectFromDropdown(Locator input, String... options) {
        input.click();
        for (String option : options) {
            if (!dropdownList.isVisible()) input.click();
            dropdownOption(option).click();   // waits for the list and the option
        }
    }

    /** Counts the grid rows after the first is visible (the grid fills in after load). */
    public int rowCount() {
        rows.first().waitFor(new Locator.WaitForOptions().setState(WaitForSelectorState.VISIBLE));
        return rows.count();
    }

    /** Ticks the checkbox in {@code checkboxHeader} of every row whose {@code searchHeader} shows {@code value}. */
    public PricePage checkGridRow(String searchHeader, String value, String checkboxHeader) {
        grid().waitUntilLoaded().elements(Map.of(searchHeader, value), "checkbox", checkboxHeader).all()
                .forEach(Locator::check);
        return this;
    }

    /**
     * Checks the {@code targetHeader} cell of every matching row holds the TEST1 (model1) or TEST2 (model2) div.
     * In {@value #SPLIT_HEADER}, "10" matches either side of "10->20"; a range matches only itself.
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
     * The {@code targetHeader} cells of the matching rows that are TEST1 rows (their marker cell has the TEST1 div).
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

    /** The {@code header} cells of the matching rows that contain {@code text} (case-sensitive), as a list. */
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
     * Like {@link #cellsContaining}, as one Locator filtered in the browser on every use; it may find several
     * cells, so use first(), nth(i) or all() for actions.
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
     * Elements a CSS selector finds inside the {@code header} cells of the matching rows, for example
     * {@code elementsInCell(match, "Header 4", "span.something").first().click()}.
     */
    public Locator elementsInCell(Map<String, String> match, String header, String selector) {
        Locator elements = grid().waitUntilLoaded().cells(match, header).locator(selector);
        if (elements.all().isEmpty()) {
            Assert.fail("No Price grid row matching " + match + " has '" + selector + "' in its '" + header + "' cell");
        }
        return elements;
    }

    /**
     * The {@code checkboxHeader} checkboxes of each unit's rows whose marker cell has a div with {@code classPart};
     * units without such a row are skipped. Both columns must be in the same (pinned or not) part of the row.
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
     * A case-sensitive "contains" regex for the browser, special characters escaped one by one (JS has no \Q...\E).
     */
    private static Pattern literally(String text) {
        return Pattern.compile(text.replaceAll("[\\\\^$.|?*+()\\[\\]{}]", "\\\\$0"));
    }

    /** True if a split value is {@code value} or a range with it on either side ("10->20"; numbers by value). */
    private static boolean hasSide(String shown, String side) {
        return Arrays.stream(shown.split(Pattern.quote(RANGE)))
                .anyMatch(part -> GridLibrary.sameValue(part, side));
    }

    /** Checks the Price window is shown: its title and Search Data button, then the window is ready. */
    @Override
    public PricePage verifyDisplayed() {
        CommonActions.assertTitle(page, PAGE_TITLE);
        CommonActions.assertVisible(searchDataButton, "the Price window's Search Data button");
        shared().waitUntilReady();
        return this;
    }

    /** Maximizes the window, like its maximize button. */
    public PricePage maximize() {
        BrowserWindow.maximize(plainPage);
        return this;
    }

    /** Makes the page fill its window. */
    public PricePage resize() {
        BrowserWindow.resize(plainPage);
        return this;
    }
}
