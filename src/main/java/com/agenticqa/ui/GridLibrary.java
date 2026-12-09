package com.agenticqa.ui;

import com.agenticqa.pages.shared.CommonActions;
import com.agenticqa.Config;
import com.agenticqa.healing.Healer;
import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.PlaywrightException;
import com.microsoft.playwright.options.WaitForSelectorState;
import org.testng.Assert;

import java.math.BigDecimal;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.StringJoiner;
import java.util.regex.Pattern;

/**
 * The data grid of a window, its columns named by header text: {@code grid.rows(Map.of("Header 1", "Value A"))}.
 * Lookups stay inside one grid; with several grids pick one by column ({@code grid("...")}) or container ({@code gridIn}).
 */
public final class GridLibrary {

    private static final String LOCATORS = "grid";

    private final Page page;
    private final PageElements el;
    /** The grid this library works on: every lookup is inside it. */
    private final Locator root;
    /** "the grid", "the grid with the column 'Header 1'" or "the grid in 'firstGrid'", for messages. */
    private final String name;
    /** What {@link #waitUntilLoaded()} says when the choice finds several grids. */
    private final String severalGrids;

    /** The window's only grid; {@link #waitUntilLoaded()} fails clearly if there are several. */
    public GridLibrary(Page page, Healer healer) {
        this.page = page;
        this.el = new PageElements(page, healer, LOCATORS);
        this.root = el.get("root");
        this.name = "the grid";
        this.severalGrids = "%d grids on %s: pick one by a column only it has, with the step 'I use the grid with"
                + " column \"<header>\"' or page.grid(\"<header>\"), or by its container, with the step 'I use the"
                + " grid in \"<locator field>\"' or page.gridIn(\"<locator field>\")";
    }

    /**
     * The grid inside a container (or the grid element itself), for grids no column tells apart;
     * {@code containerName} names it in messages.
     */
    public GridLibrary(Page page, Healer healer, Locator container, String containerName) {
        this.page = page;
        this.el = new PageElements(page, healer, LOCATORS);
        // the grid inside the container, or the container itself when its locator is the grid element
        this.root = container.locator(selector("root")).or(container.and(el.get("root")));
        this.name = "the grid in '" + containerName + "'";
        this.severalGrids = "%d grids in '" + containerName.replace("%", "%%")
                + "' on %s: make its locator match the element around one grid only";
    }

    /**
     * The window's grid with a column with this header; {@link #waitUntilLoaded()} fails if none or several have it.
     */
    public GridLibrary(Page page, Healer healer, String column) {
        this.page = page;
        this.el = new PageElements(page, healer, LOCATORS);
        this.root = el.get("root").filter(new Locator.FilterOptions().setHas(el.get("headerCell", "HEADER", column)));
        this.name = "the grid with the column '" + column + "'";
        this.severalGrids = "%d grids have a '" + column.replace("%", "%%") + "' column on %s: pick the grid by a"
                + " column only it has, or by its container, with 'I use the grid in \"<locator field>\"' or"
                + " page.gridIn(\"<locator field>\")";
    }

    /** Waits until the grid, its header and a row (or the no-rows message) are shown and the overlay is gone. */
    public GridLibrary waitUntilLoaded() {
        CommonActions.assertVisible(root.first(), name());
        int grids = root.count();
        if (grids > 1) {
            Assert.fail(severalGrids.formatted(grids, page.url()));
        }
        CommonActions.assertVisible(el.within(root, "header"), "the header of " + name());
        try {
            el.within(root, "loadingOverlay").waitFor(new Locator.WaitForOptions()
                    .setState(WaitForSelectorState.HIDDEN).setTimeout(Config.getAssertionMs()));
        } catch (PlaywrightException stillLoading) {
            Assert.fail(name() + " was still loading after " + Config.getAssertionMs() + " ms, on " + page.url());
        }
        CommonActions.assertVisible(el.within(root, "rowsOrNoRows").first(),
                "a row or the 'no rows' message of " + name());
        return this;
    }

    /** The grid element itself (AG Grid's .ag-root-wrapper), for anything this class has no method for. */
    public Locator root() {
        return root;
    }

    /** @return "the grid", "the grid with the column 'Header 1'" or "the grid in 'firstGrid'", for messages */
    public String name() {
        return name;
    }

    /** @return the window the grid is in */
    public Page page() {
        return page;
    }

    /** The checks on this grid's columns ({@link GridActions}): shown, resized, sorted, filtered. */
    public GridActions actions() {
        return new GridActions(this);
    }

    /** A column's header cell inside this grid, by its exact text (not waited for). */
    public Locator headerCell(String header) {
        return root.locator(selector("headerCell").replace("HEADER", header));
    }

    /** An optional grid.json selector (headerResize, filterPopup ...), or null if absent. */
    public static String partSelector(String name) {
        LocatorRepository.Definition definition = LocatorRepository.page(LOCATORS).get(name);
        return definition == null ? null : definition.selector();
    }

    /** The col-id of a column, read from its header; fails if no header shows that text. */
    public String columnId(String header) {
        Locator headerCell = headerCell(header);
        CommonActions.assertVisible(headerCell, "the column '" + header + "' of " + name());
        return headerCell.getAttribute("col-id");
    }

    /**
     * The cells of a column whose text, or input/textarea/dropdown value, is {@code value}; looks once, without
     * waiting (use {@link #contains} to wait).
     */
    public Locator cell(String header, String value) {
        return cellsAt(matchingCells(columnCells(header), value));
    }

    /** Every cell in the grid whose text or input value is {@code value}; looks once. */
    public Locator cellWithValue(String value) {
        return cellsAt(matchingCells(selector("row") + " " + selector("cell"), value));
    }

    /** True if a column shows the value (text or input), waiting up to ui.waits.assertionMs. */
    public boolean contains(String header, String value) {
        return waitForMatch(columnCells(header), value);
    }

    /** Every row (all its parts, pinned or not) whose columns show all the given values; fails if none. */
    public Locator rows(Map<String, String> match) {
        if (match.isEmpty()) {
            throw new IllegalArgumentException("Give at least one column and value to find grid rows");
        }
        Set<String> rowIndexes = null;
        for (Map.Entry<String, String> column : match.entrySet()) {
            String cells = columnCells(column.getKey());
            if (!waitForMatch(cells, column.getValue())) {
                Assert.fail("'" + column.getValue() + "' was not shown in the grid column '" + column.getKey()
                        + "' within " + Config.getAssertionMs() + " ms, on " + page.url());
            }
            List<String> found = matchingCells(cells, column.getValue()).stream().map(place -> place.get(0)).toList();
            if (rowIndexes == null) {
                rowIndexes = new LinkedHashSet<>(found);
            } else {
                rowIndexes.retainAll(found);
            }
        }
        if (rowIndexes.isEmpty()) {
            Assert.fail("No grid row where " + describe(match) + ", on " + page.url());
        }
        StringJoiner anyOfThem = new StringJoiner(", ");
        rowIndexes.forEach(index -> anyOfThem.add(selector("row") + "[row-index='" + index + "']"));
        return root.locator(anyOfThem.toString());
    }

    /** The {@code targetHeader} cells of every matching row: {@code grid.cells(Map.of("Name", "COE"), "Email")}. */
    public Locator cells(Map<String, String> match, String targetHeader) {
        return cellIn(rows(match), targetHeader);
    }

    /** The cell of a column in a row you have (searching its pinned and scrolling parts). */
    public Locator cellIn(Locator row, String targetHeader) {
        return row.locator(selector("cell") + "[col-id='" + columnId(targetHeader) + "']");
    }

    /** What the {@code targetHeader} cells of the matching rows show, top to bottom: text or field value, trimmed. */
    public List<String> values(Map<String, String> match, String targetHeader) {
        return shownValues(cells(match, targetHeader));
    }

    /**
     * Elements of a type (checkbox, radio, button, link, input, dropdown, image, or any CSS selector) anywhere in
     * the matching rows: {@code grid.elements(match, "checkbox")}.
     */
    public Locator elements(Map<String, String> match, String elementType) {
        return rows(match).locator(elementSelector(elementType));
    }

    /** Like {@link #elements(Map, String)}, inside one column: {@code grid.elements(match, "link", "Header 3")}. */
    public Locator elements(Map<String, String> match, String elementType, String targetHeader) {
        return cells(match, targetHeader).locator(elementSelector(elementType));
    }

    /** What a column shows, top to bottom in row-index order (AG Grid sorts on screen, not in the page). */
    @SuppressWarnings("unchecked")
    public List<String> columnValues(String header) {
        return ((List<String>) root.locator(columnCells(header)).evaluateAll(CELL_VALUES_IN_ROW_ORDER))
                .stream().map(String::trim).toList();
    }

    /** A number as grids show it: optional sign, digits (thousands may be grouped with commas), optional decimals. */
    private static final Pattern NUMBER = Pattern.compile("[+-]?(\\d{1,3}(,\\d{3})+|\\d+)?(\\.\\d+)?");

    /** True if a cell value equals the expected one, whitespace collapsed and numbers by value ("70" = "70.00"). */
    public static boolean sameValue(String actual, String expected) {
        String a = actual == null ? "" : actual.replaceAll("\\s+", " ").trim();
        String e = expected == null ? "" : expected.replaceAll("\\s+", " ").trim();
        if (a.equals(e)) return true;
        BigDecimal aNumber = number(a);
        BigDecimal eNumber = number(e);
        return aNumber != null && eNumber != null && aNumber.compareTo(eNumber) == 0;
    }

    /** The number a text shows, or null if it is not a number. */
    private static BigDecimal number(String text) {
        if (!NUMBER.matcher(text).matches() || !text.matches(".*\\d.*")) return null;
        return new BigDecimal(text.replace(",", ""));
    }

    /**
     * JavaScript helpers: {@code text(cell)} (what innerText shows), {@code fields(cell)} (its text inputs, textareas
     * and dropdowns) and {@code shown(field)} (a dropdown's selected text).
     */
    private static final String FIELDS = """
            const text = c => c.innerText ?? c.textContent ?? '';
            const shown = el => el.tagName === 'SELECT'
                ? [...el.selectedOptions].map(o => o.textContent).join(' ')
                : el.value;
            const fields = c => [...c.querySelectorAll(
                "input:not([type=checkbox]):not([type=radio]):not([type=hidden]), textarea, select")];
            """;

    /** JavaScript (cells): what each cell shows, its field values joined by a space, else its text. */
    private static final String CELL_VALUES = "cells => {" + FIELDS + """
              return cells.map(c => {
                const fs = fields(c);
                return fs.length ? fs.map(shown).join(' ') : text(c);
              });
            }""";

    /** As {@link #CELL_VALUES}, ordered by row-index when every row has one. */
    private static final String CELL_VALUES_IN_ROW_ORDER = "cells => {" + FIELDS + """
              const value = c => { const fs = fields(c); return fs.length ? fs.map(shown).join(' ') : text(c); };
              const scanned = cells.map(c => ({ index: Number(c.closest('[row-index]')?.getAttribute('row-index')),
                                                 value: value(c) }));
              if (scanned.every(s => !Number.isNaN(s.index))) scanned.sort((a, b) => a.index - b.index);
              return scanned.map(s => s.value);
            }""";

    /** What each cell of a locator shows, trimmed, in page order: its fields' values, or its text. */
    @SuppressWarnings("unchecked")
    private static List<String> shownValues(Locator cells) {
        return ((List<String>) cells.evaluateAll(CELL_VALUES)).stream().map(String::trim).toList();
    }

    /**
     * JavaScript (cells, want): [row-index, col-id] of each cell whose text or field value is {@code want}, as sameValue.
     */
    private static final String MATCHING_CELLS = "(cells, want) => {" + FIELDS + """
              const norm = s => (s ?? '').replace(/\\s+/g, ' ').trim();
              const NUMBER = /^[+-]?(\\d{1,3}(,\\d{3})+|\\d+)?(\\.\\d+)?$/;
              const number = s => NUMBER.test(s) && /\\d/.test(s) ? Number(s.replace(/,/g, '')) : null;
              const target = norm(want);
              const targetNumber = number(target);
              const same = s => {
                const text = norm(s);
                return text === target || (targetNumber !== null && number(text) === targetNumber);
              };
              return cells
                  .filter(c => same(text(c)) || fields(c).some(f => same(shown(f))))
                  .map(c => [c.closest('[row-index]').getAttribute('row-index'), c.getAttribute('col-id')]);
            }""";

    /** The CSS selector of a column's cells in every row. */
    private String columnCells(String header) {
        return selector("row") + " " + selector("cell") + "[col-id='" + columnId(header) + "']";
    }

    /** The [row-index, col-id] of each cell matching {@code cellSelector} that shows the value, right now. */
    @SuppressWarnings("unchecked")
    private List<List<String>> matchingCells(String cellSelector, String value) {
        return (List<List<String>>) root.locator(cellSelector).evaluateAll(MATCHING_CELLS, value);
    }

    /** Waits up to ui.waits.assertionMs for a cell matching {@code cellSelector} to show the value (every 100 ms). */
    private boolean waitForMatch(String cellSelector, String value) {
        long end = System.currentTimeMillis() + Config.getAssertionMs();
        while (true) {
            if (!matchingCells(cellSelector, value).isEmpty()) return true;
            if (System.currentTimeMillis() >= end) return false;
            page.waitForTimeout(100);
        }
    }

    /** A locator for the cells at the given [row-index, col-id] places; it matches nothing if there are none. */
    private Locator cellsAt(List<List<String>> places) {
        if (places.isEmpty()) {
            return root.locator(selector("cell") + ":not(*)");
        }
        StringJoiner anyOfThem = new StringJoiner(", ");
        places.forEach(place -> anyOfThem.add(selector("row") + "[row-index='" + place.get(0) + "'] "
                + selector("cell") + "[col-id='" + place.get(1) + "']"));
        return root.locator(anyOfThem.toString());
    }

    /** The selector for an element type: its grid.json entry (case ignored), else the text as a CSS selector. */
    private static String elementSelector(String elementType) {
        String name = elementType.trim().toLowerCase(Locale.ROOT);
        return ELEMENT_TYPES.contains(name) ? selector(name) : elementType.trim();
    }

    /** The grid.json entries that are element types; the others (row, cell, ...) are the grid's structure. */
    private static final Set<String> ELEMENT_TYPES =
            Set.of("checkbox", "radio", "button", "link", "input", "dropdown", "image");

    /** "'Header 1' is 'Value A' and 'Header 2' is 'Value Z'", for messages. */
    private static String describe(Map<String, String> match) {
        StringJoiner text = new StringJoiner(" and ");
        match.forEach((header, value) -> text.add("'" + header + "' is '" + value + "'"));
        return text.toString();
    }

    /** The selector of a grid locator, for building row and cell lookups. */
    private static String selector(String name) {
        return LocatorRepository.get(LOCATORS, name).selector();
    }
}
