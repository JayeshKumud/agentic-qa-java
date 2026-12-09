package com.agenticqa.ui;

import com.agenticqa.ui.SortOrder.Direction;
import com.agenticqa.ui.SortOrder.Kind;
import com.agenticqa.ui.healing.FingerprintStore;
import com.agenticqa.ui.healing.Healer;
import com.microsoft.playwright.Browser;
import com.microsoft.playwright.BrowserType;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.Playwright;
import com.microsoft.playwright.options.AriaRole;
import org.testng.annotations.AfterClass;
import org.testng.annotations.AfterMethod;
import org.testng.annotations.BeforeClass;
import org.testng.annotations.BeforeMethod;
import org.testng.annotations.Test;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;
import static org.testng.Assert.assertEquals;
import static org.testng.Assert.assertTrue;
import static org.testng.Assert.expectThrows;

/**
 * {@link GridActions} on small grids in AG Grid's markup (the same fixtures as the TypeScript framework's
 * GridActions.test.ts): columns shown and resized, filters, sorting. No application needed.
 */
public class GridActionsTest {

    /**
     * A small grid: a Select checkbox, Name and Email columns with filter buttons, and a resize handle on the right
     * edge of Name that resizes it as the mouse drags it, within its data-min and data-max.
     */
    private static final String AG_GRID = """
  <style>.ag-header-cell, .ag-cell { display: inline-block; width: 100px; } .ag-header-cell { position: relative; } .ag-header-cell-resize { position: absolute; right: 0; top: 0; width: 6px; height: 100%; }</style>
  <div class="ag-root-wrapper">
    <div class="ag-header">
      <div class="ag-header-cell" col-id="select"><span class="ag-header-cell-text">Select</span></div>
      <div class="ag-header-cell" col-id="name" data-min="60" data-max="250"><span class="ag-header-cell-text">Name</span>
        <button class="ag-header-cell-filter-button" onclick="this.dataset.clicked='yes'">F</button><span class="ag-header-cell-resize"></span></div>
      <div class="ag-header-cell" col-id="email"><span class="ag-header-cell-text">Email</span>
        <button class="ag-header-cell-filter-button">F</button></div>
    </div>
    <div class="ag-center-cols-container">
      <div class="ag-row" row-index="0"><div class="ag-cell" col-id="select"><input type="checkbox"></div>
        <div class="ag-cell" col-id="name">Ada Lovelace</div><div class="ag-cell" col-id="email"><a href="#ada" onclick="this.dataset.clicked='yes'">ada@example.com</a></div></div>
      <div class="ag-row" row-index="1"><div class="ag-cell" col-id="select"><input type="checkbox"></div>
        <div class="ag-cell" col-id="name">Alan Turing</div><div class="ag-cell" col-id="email"><a href="#alan">alan@example.com</a></div></div>
    </div>
  </div>
  <script>
    for (const handle of document.querySelectorAll('.ag-header-cell-resize')) {
      handle.addEventListener('mousedown', (down) => {
        down.preventDefault(); // as AG Grid: a resize selects no text
        const cell = handle.closest('.ag-header-cell');
        const start = cell.getBoundingClientRect().width;
        const min = Number(cell.dataset.min || 0), max = Number(cell.dataset.max || Infinity);
        const move = (e) => { cell.style.width = Math.min(max, Math.max(min, start + e.clientX - down.clientX)) + 'px'; };
        document.addEventListener('mousemove', move);
        document.addEventListener('mouseup', () => document.removeEventListener('mousemove', move), { once: true });
      });
    }
  </script>""";

    /**
     * A filterable grid: a filter button opens a popup (.ag-filter) with a checkbox for each of the column's values;
     * rows filtered out leave the page. With window.selectAll set first it is AG Grid's set filter, with
     * "(Select All)" and a search box; with window.tree its values are tree items; with window.broken the Count
     * filter does nothing.
     */
    private static final String FILTER_GRID = ("""
  <div class="ag-root-wrapper">
    <div class="ag-header">%FILTER_HEADERS%</div>
    <div class="ag-center-cols-container"></div>
  </div>
  <div class="ag-filter" hidden></div>
  <script>
    const rows = [
      { name: 'Ada', time: '21:01', count: '251' },
      { name: 'Alan', time: '09:15', count: '251' },
      { name: 'Grace', time: '21:01', count: '300' },
    ];
    const keys = ['name', 'time', 'count'];
    const valuesOf = (k) => [...new Set(rows.map((r) => r[k]))];
    const chosen = {};
    for (const k of keys) chosen[k] = new Set(window.selectAll ? valuesOf(k) : []);
    const render = () => {
      const shown = rows.filter((r) => keys.every((k) => (window.selectAll ? chosen[k].has(r[k]) : chosen[k].size === 0 || chosen[k].has(r[k]))));
      document.querySelector('.ag-center-cols-container').innerHTML = shown
        .map((r, i) => '<div class="ag-row" row-index="' + i + '">' +
          keys.map((k) => '<div class="ag-cell" col-id="' + k + '">' + r[k] + '</div>').join('') +
          '</div>')
        .join('');
    };
    render();
    const popup = document.querySelector('.ag-filter');
    let searched = '';
    const draw = (k) => {
      const all = valuesOf(k);
      const listed = window.selectAll ? all.filter((v) => v.includes(searched)).slice(0, searched ? undefined : 1) : all;
      const part = chosen[k].size > 0 && chosen[k].size < all.length;
      if (window.tree) {
        const state = (on) => '" aria-checked="' + on + '">';
        popup.querySelector('.list').innerHTML =
          '<div role="tree">' +
          '<div role="treeitem" data-all="yes' + state(part ? 'mixed' : chosen[k].size === all.length) + '(Select All)</div>' +
          listed.map((v) => '<div role="treeitem" data-v="' + v + state(chosen[k].has(v)) + v + '</div>').join('') +
          '</div>';
        return;
      }
      popup.querySelector('.list').innerHTML =
        (window.selectAll ? '<label><input type="checkbox" data-all="yes">(Select All)</label>' : '') +
        listed.map((v) => '<label><input type="checkbox" data-v="' + v + '">' + v + '</label>').join('');
      for (const box of popup.querySelectorAll('input')) {
        if (box.dataset.all) {
          box.checked = chosen[k].size === all.length;
          box.indeterminate = chosen[k].size > 0 && chosen[k].size < all.length;
        } else box.checked = chosen[k].has(box.dataset.v);
      }
    };
    for (const button of document.querySelectorAll('.ag-header-cell-filter-button')) {
      button.addEventListener('click', () => {
        const k = button.closest('.ag-header-cell').getAttribute('col-id');
        searched = '';
        popup.innerHTML = (window.selectAll ? '<div class="ag-mini-filter"><input placeholder="Search..."></div>' : '') +
          '<div class="list"></div>';
        const search = popup.querySelector('.ag-mini-filter input');
        if (search) search.oninput = () => { searched = search.value; draw(k); };
        draw(k);
        const set = (target, on) => {
          if (k === 'count' && window.broken) return;
          if (target.dataset.all) chosen[k] = new Set(on ? valuesOf(k) : []);
          else if (on) chosen[k].add(target.dataset.v);
          else chosen[k].delete(target.dataset.v);
          draw(k);
          render();
        };
        popup.onchange = (e) => {
          if (e.target.matches('input[type=checkbox]')) set(e.target, e.target.checked);
        };
        popup.onclick = (e) => {
          const item = e.target.closest('[role=treeitem]');
          if (item) set(item, item.getAttribute('aria-checked') !== 'true');
        };
        popup.hidden = false;
      });
    }
    document.addEventListener('keydown', (e) => { if (e.key === 'Escape') popup.hidden = true; });
  </script>""").replace("%FILTER_HEADERS%",
            Stream.of("Name", "Time", "Count").map(h -> "<div class=\"ag-header-cell\" col-id=\"" + h.toLowerCase()
                    + "\"><span class=\"ag-header-cell-text\">" + h + "</span>"
                    + "<button class=\"ag-header-cell-filter-button\">F</button></div>").collect(Collectors.joining()));

    private static final String SELECT_ALL_GRID = "<script>window.selectAll = true;</script>" + FILTER_GRID;
    private static final String TREE_GRID = "<script>window.selectAll = true; window.tree = true;</script>" + FILTER_GRID;

    /**
     * A sortable grid: a click on a header label goes none, ascending, descending, none, sets aria-sort, and moves
     * the rows by their row-index only, leaving the row elements where they are, as AG Grid does.
     */
    private static final String SORTABLE_GRID = ("""
  <div class="ag-root-wrapper">
    <div class="ag-header">%SORT_HEADERS%</div>
    <div class="ag-center-cols-container"></div>
  </div>
  <script>
    const data = [
      { id: '10', created: '05/01/2026', name: 'grace', code: 'C3:55' },
      { id: '2', created: '31/12/2025', name: 'Ada', code: 'A1:21' },
      { id: '1,250', created: '20/01/2026', name: 'Émile', code: 'A1:3' },
      { id: '7', created: '02/03/2026', name: 'alan', code: 'C10:1' },
    ];
    const container = document.querySelector('.ag-center-cols-container');
    const rows = data.map((d, i) => {
      const row = document.createElement('div');
      row.className = 'ag-row';
      row.setAttribute('row-index', String(i));
      row.innerHTML = Object.entries(d).map(([k, v]) => '<div class="ag-cell" col-id="' + k + '">' + v + '</div>').join('');
      container.appendChild(row);
      return { row, d };
    });
    const numeric = (v) => Number(v.replace(/,/g, ''));
    const date = (v) => { const [dd, mm, yy] = v.split('/'); return yy + mm + dd; };
    const natural = new Intl.Collator('en', { numeric: true, sensitivity: 'base' });
    const compare = {
      id: (a, b) => numeric(a) - numeric(b),
      created: (a, b) => date(a).localeCompare(date(b)),
      name: (a, b) => a.localeCompare(b, 'en', { sensitivity: 'base' }),
      code: (a, b) => natural.compare(a, b),
    };
    const next = { none: 'ascending', ascending: 'descending', descending: 'none' };
    for (const cell of document.querySelectorAll('.ag-header-cell')) {
      cell.querySelector('.ag-header-cell-label').addEventListener('click', () => {
        const key = cell.getAttribute('col-id');
        const state = next[cell.getAttribute('aria-sort')];
        for (const other of document.querySelectorAll('.ag-header-cell')) other.setAttribute('aria-sort', 'none');
        cell.setAttribute('aria-sort', state);
        const order = [...rows];
        if (state !== 'none') order.sort((a, b) => (state === 'ascending' ? 1 : -1) * compare[key](a.d[key], b.d[key]));
        order.forEach((r, position) => r.row.setAttribute('row-index', String(position))); // elements stay in place
      });
    }
  </script>""").replace("%SORT_HEADERS%",
            Stream.of("Id", "Created", "Name", "Code").map(h -> "<div class=\"ag-header-cell\" col-id=\"" + h.toLowerCase()
                    + "\" aria-sort=\"none\"><span class=\"ag-header-cell-label\"><span class=\"ag-header-cell-text\">"
                    + h + "</span></span></div>").collect(Collectors.joining()));

    private Playwright playwright;
    private Browser browser;
    private Page page;
    private Healer healer;

    @BeforeClass
    public void startBrowser() {
        playwright = Playwright.create();
        browser = playwright.chromium().launch(new BrowserType.LaunchOptions().setHeadless(true));
    }

    @BeforeMethod
    public void openPage() {
        page = browser.newPage();
        healer = new Healer(FingerprintStore.separate("target/healing/grid-test-fingerprints.json"));
    }

    @AfterMethod(alwaysRun = true)
    public void closePage() {
        page.close();
    }

    @AfterClass(alwaysRun = true)
    public void stopBrowser() {
        browser.close();
        playwright.close();
    }

    private GridLibrary grid(String html) {
        page.setContent(html);
        return new GridLibrary(page, healer).waitUntilLoaded();
    }

    private static Map<String, String> map(String... keysAndValues) {
        Map<String, String> map = new LinkedHashMap<>();
        for (int i = 0; i < keysAndValues.length; i += 2) map.put(keysAndValues[i], keysAndValues[i + 1]);
        return map;
    }

    private static Map<String, Kind> kinds(Object... keysAndKinds) {
        Map<String, Kind> map = new LinkedHashMap<>();
        for (int i = 0; i < keysAndKinds.length; i += 2) map.put((String) keysAndKinds[i], (Kind) keysAndKinds[i + 1]);
        return map;
    }

    @Test
    public void columnsShownOrEveryMissingOneNamedOnce() {
        GridActions actions = grid(AG_GRID).actions();
        actions.verifyColumnsVisible(List.of("Name", "Email"));
        AssertionError e = expectThrows(AssertionError.class, () -> actions.verifyColumnsVisible(List.of("Name", "Phone")));
        assertTrue(e.getMessage().contains("1 of the 2 columns are not shown in the grid: [Phone]"), e.getMessage());
    }

    @Test
    public void resizesAColumnByDraggingItsHandle() {
        GridActions actions = grid(AG_GRID).actions();
        assertEquals(actions.columnWidth("Name"), 100.0);
        double[] widths = actions.resizeColumn("Name", 40, null, null);
        assertEquals(widths[0], 100.0);
        assertEquals(widths[1], 140.0, 1.0);
        AssertionError e = expectThrows(AssertionError.class, () -> actions.resizeColumn("Email", 40, null, null));
        assertTrue(e.getMessage().contains("The column 'Email' of the grid has no resize handle: is it resizable?"),
                e.getMessage());
    }

    @Test
    public void aColumnWithAMaxWidthOrMinWidthStopsThere() {
        GridActions actions = grid(AG_GRID).actions();
        assertEquals(actions.resizeColumn("Name", 200, null, 250.0)[1], 250.0, 1.0);
        assertEquals(actions.verifyMaxWidth("Name", 250)[1], 250.0, 1.0);
        assertEquals(actions.verifyMinWidth("Name", 60)[1], 60.0, 1.0);
        // a wrong limit: the column stops at 60, not 80
        page.setContent(AG_GRID);
        AssertionError wrongLimit = expectThrows(AssertionError.class, () -> actions.verifyMinWidth("Name", 80));
        assertTrue(wrongLimit.getMessage().contains("should be 80 px wide (100 px resized by -70, kept within minWidth"
                + " 80 px), but is 60 px: is the limit right?"), wrongLimit.getMessage());
        // without the limit, a drag past it fails: the grid stopped it
        page.setContent(AG_GRID);
        AssertionError noLimit = expectThrows(AssertionError.class, () -> actions.resizeColumn("Name", 200, null, null));
        assertTrue(noLimit.getMessage().contains("should be 300 px wide (100 px resized by 200), but is 250 px: a"
                + " minWidth, maxWidth or flex"), noLimit.getMessage());
    }

    @Test
    public void sortsEachKindOfColumnBothWaysReadInRowIndexOrder() {
        GridLibrary grid = grid(SORTABLE_GRID);
        grid.actions().verifySorting(List.of("Id", "Created", "Name", "Code"));
        grid.actions().sortColumn("Code", Direction.ASC, null, null);
        // the row elements never moved: the order comes from row-index
        assertEquals(grid.columnValues("Code"), List.of("A1:3", "A1:21", "C3:55", "C10:1"));
        grid.actions().verifySorting(kinds("Id", Kind.NUMBER, "Created", Kind.DATE, "Name", Kind.TEXT,
                "Code", Kind.NATURAL), null);
        grid.actions().sortColumn("Code", Direction.DESC, null, null);
        grid.actions().verifySorted("Code", Direction.DESC, null, null);
        assertEquals(grid.columnValues("Code"), List.of("C10:1", "C3:55", "A1:21", "A1:3"));
    }

    @Test
    public void aWrongKindOrAnUnsortedColumnFailsNamingTheValues() {
        GridActions actions = grid(SORTABLE_GRID).actions();
        actions.sortColumn("Code", Direction.ASC, null, null);
        // as plain text, A1:21 comes before A1:3 ("2" before "3")
        AssertionError asText = expectThrows(AssertionError.class,
                () -> actions.verifySorted("Code", Direction.ASC, Kind.TEXT, null));
        assertEquals(asText.getMessage(), "the column 'Code' of the grid is not sorted ascending (as texts): value 1"
                + " \"A1:3\" comes before \"A1:21\"\n"
                + "Every value shown, top to bottom:\n"
                + "  1. \"A1:3\"   <- out of order\n"
                + "  2. \"A1:21\"   <- out of order\n"
                + "  3. \"C3:55\"\n"
                + "  4. \"C10:1\"");
        AssertionError unsorted = expectThrows(AssertionError.class,
                () -> actions.verifySorted("Name", Direction.ASC, null, null));
        assertTrue(unsorted.getMessage().contains("is not sorted ascending"), unsorted.getMessage());
        actions.sortColumn("Code", Direction.DESC, null, null);
        AssertionError listed = expectThrows(AssertionError.class,
                () -> actions.verifySorting(kinds("Code", Kind.TEXT), null));
        assertTrue(listed.getMessage().matches("(?s).*- Code ascending: [^\n]+\n  Every value shown, top to bottom:\n"
                + "    1\\. \"A1:3\"   <- out of order\n.*"), listed.getMessage());
        AssertionError notADate = expectThrows(AssertionError.class,
                () -> actions.verifySorting(kinds("Id", Kind.DATE), null));
        assertTrue(notADate.getMessage().matches("(?s)Sorting failed in 2 of 2 checks of the grid:\n- Id ascending: .*"
                + "is not a date.*\n- Id descending: .*"), notADate.getMessage());
    }

    @Test
    public void clicksAColumnsFilterButton() {
        GridActions actions = grid(AG_GRID).actions();
        actions.filterButton("Name").click();
        assertThat(page.locator("[col-id='name'] .ag-header-cell-filter-button")).hasAttribute("data-clicked", "yes");
        assertThat(actions.filterButton("Email")).isVisible();
    }

    @Test
    public void filtersEachColumnByAValueChecksItAndClearsTheFilter() {
        GridLibrary grid = grid(FILTER_GRID);
        grid.actions().verifyFilters(map("Time", "21:01", "Count", "251"));
        assertEquals(grid.columnValues("Name"), List.of("Ada", "Alan", "Grace"));
        assertThat(page.locator(".ag-filter")).isHidden();

        // a value with no checkbox, and a filter that does not filter: both named, once
        page.evaluate("() => { window.broken = true; }");
        AssertionError e = expectThrows(AssertionError.class,
                () -> grid.actions().verifyFilters(map("Time", "23:59", "Count", "251")));
        assertEquals(e.getMessage(), "Filtering failed in 2 of 2 columns of the grid:\n"
                + "- Time = \"23:59\": the filter of the column 'Time' of the grid has no value '23:59'; it shows:"
                + " \"21:01\", \"09:15\"\n"
                + "- Count = \"251\": the column 'Count' of the grid shows other values after filtering by \"251\":"
                + " \"300\" (1 of 3 rows)");
        assertEquals(grid.columnValues("Name"), List.of("Ada", "Alan", "Grace"));
    }

    @Test
    public void aFilterWithSelectAllIsUntickedFirstThenAllTickedAgain() {
        GridLibrary grid = grid(SELECT_ALL_GRID);
        grid.actions().verifyFilters(map("Time", "21:01", "Count", "251"));
        assertEquals(grid.columnValues("Name"), List.of("Ada", "Alan", "Grace"));

        // part ticked when the check starts, and a value the list shows only when searched for
        grid.actions().filterButton("Time").click();
        assertThat(page.getByRole(AriaRole.CHECKBOX, new Page.GetByRoleOptions().setName("09:15").setExact(true))).isHidden();
        page.getByRole(AriaRole.CHECKBOX, new Page.GetByRoleOptions().setName("21:01").setExact(true)).click();
        page.keyboard().press("Escape");
        assertEquals(grid.columnValues("Name"), List.of("Alan"));
        grid.actions().verifyFilter("Time", "09:15");
        // the search box emptied, every value ticked again
        grid.actions().filterButton("Time").click();
        assertThat(page.locator(".ag-mini-filter input")).hasValue("");
        page.keyboard().press("Escape");
        assertEquals(grid.columnValues("Name"), List.of("Ada", "Alan", "Grace"));

        page.evaluate("() => { window.broken = true; }");
        AssertionError missing = expectThrows(AssertionError.class, () -> grid.actions().verifyFilter("Time", "23:59"));
        assertTrue(missing.getMessage().contains("the filter of the column 'Time' of the grid has no value '23:59'"
                + " after searching for it; it shows: \"(Select All)\""), missing.getMessage());
        AssertionError notFiltered = expectThrows(AssertionError.class, () -> grid.actions().verifyFilter("Count", "300"));
        assertTrue(notFiltered.getMessage().contains("the column 'Count' of the grid shows other values after filtering"
                + " by \"300\": \"251\" (2 of 3 rows)"), notFiltered.getMessage());
    }

    @Test
    public void aStalePopupOrValuesOutsideFilterPopupStillFindTheOpenFilter() {
        GridLibrary grid = grid(SELECT_ALL_GRID);
        page.evaluate("() => document.body.insertAdjacentHTML('afterbegin',"
                + " '<div class=\"ag-filter\"><label><input type=\"checkbox\">Stale</label></div>')");
        grid.actions().verifyFilters(map("Time", "21:01", "Count", "251"));
        assertEquals(grid.columnValues("Name"), List.of("Ada", "Alan", "Grace"));

        // the popup without the .ag-filter class: looked for on the whole window
        page.evaluate("() => document.querySelectorAll('.ag-filter').forEach(e => e.classList.replace('ag-filter', 'ag-menu'))");
        grid.actions().verifyFilter("Time", "09:15");
        assertEquals(grid.columnValues("Name"), List.of("Ada", "Alan", "Grace"));
    }

    @Test
    public void aTreeListFilterHasTreeItemsTickedByAClick() {
        GridLibrary grid = grid(TREE_GRID);
        assertThat(page.getByRole(AriaRole.CHECKBOX)).hasCount(0);
        grid.actions().verifyFilters(map("Time", "09:15", "Count", "251"));
        assertEquals(grid.columnValues("Name"), List.of("Ada", "Alan", "Grace"));
        grid.actions().filterButton("Time").click();
        assertThat(page.getByRole(AriaRole.TREEITEM, new Page.GetByRoleOptions().setName("(Select All)")))
                .hasAttribute("aria-checked", "true");
        page.keyboard().press("Escape");
    }
}
