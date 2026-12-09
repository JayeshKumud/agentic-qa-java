# Several grids on one page

Some windows show two AG Grids at once, both visible and side by side or one above the other. The grid steps and
[`GridLibrary`](../src/main/java/com/agenticqa/ui/GridLibrary.java) work on **one grid at a time**, and on such a
window you say which one: by a column that only that grid has.

```gherkin
When I open the Price Booking window
And I use the grid with column "Header 1"       # the grid that has a Header 1 column
Then Verify Price grid is loaded
When I check the Price grid rows matching
  | Header 1 | Value A |
And I use the grid with column "Header 2"       # now the other grid
Then Verify "Header 3" is "Value C" in grid rows matching
  | Header 2 | Value B |
```

## Why a grid has to be picked

Every lookup of `GridLibrary` (the header, column ids, rows, cells, values and the waits) searches inside one
grid element, its **root** (`root` in [`locators/grid.json`](../src/main/resources/locators/grid.json), AG Grid's
`.ag-root-wrapper`). AG Grid puts the header, the rows and the loading overlay inside that element, so `grid.json`
works for every grid.

With two grids, `.ag-root-wrapper` finds two elements. Before grids had a root, this failed in
`CommonActions.assertVisible` with a strict-mode error listing both elements. Worse, rows are found by their
`row-index`, and both grids have a row 0, so a page-wide lookup could mix the rows of the two grids without any
error. Now a lookup can only reach the picked grid.

| Window has | `grid()` is |
|---|---|
| one grid | that grid; nothing to pick, and nothing changes for these windows |
| several grids, one picked | the picked grid |
| several grids, none picked | an error at `waitUntilLoaded()` that says to pick one |

## In feature files

| Step | Does |
|---|---|
| `When I use the grid with column "Header 1"` | picks the grid of the current window that has a column with that header, and waits until it has loaded |
| `When I use the grid in "firstGrid"` | picks the grid in an element of the page: `firstGrid` is a locator in the current page's locator file ([below](#grids-with-the-same-columns-pick-by-container)); waits until it has loaded |
| `When I use the only grid` | goes back to the window's single grid (clears a column or a container choice) |

After `I use the grid with column` or `I use the grid in`, **every grid step on that window** works on the picked grid:

- the general grid steps ([`GridSteps`](../src/test/java/com/agenticqa/steps/GridSteps.java)): `Verify grid is loaded`,
  `Verify grid column ... contains ...`, `I check the grid rows matching`, ...
- the Price grid steps ([`PriceSteps`](../src/test/java/com/agenticqa/steps/PriceSteps.java)): `Verify Price grid is
  loaded`, `Verify Price grid rows matching have ... in column ...`, ...
- the `PricePage` methods those steps call (`elementsInCell`, `verifySelectionShown`, `checkboxesWithPriceDiv`,
  ...), because they use `grid()` too.

No step text changes: the steps you already have keep working, on the grid you picked.

### How long a choice lasts

The choice belongs to **the window** it was made on:

- It stays until you pick another grid (by column or by container: the newer choice replaces the other), or
  `I use the only grid`, on that window.
- Other windows keep their own choice, so after `I go back to the "Price Booking" window` the Price window's
  grid is the one picked there earlier.
- When a window's page is replaced in place (opening Unique Window from Price Booking loads it into the same
  browser window), the choice is dropped: it was for the old page's grid.
- It ends with the scenario. Parallel scenarios each have their own: the choice lives in the scenario's
  `TestSession`.

### Choosing the column

Pick a column that **only that grid** has, and write its header exactly as shown (case and spaces count):

| Grids | First grid's columns | Second grid's columns | Pick with |
|---|---|---|---|
| two grids | Header 1, Header 3, Header 4 | Header 2, Header 3 | `"Header 1"` or `"Header 4"` for the first, `"Header 2"` for the second; **not** `"Header 3"` |

`I use the grid with column` waits for the grid at once, so a wrong choice fails at that step, not later:

| Message | Means | Fix |
|---|---|---|
| `2 grids have a 'Header 3' column on <url>: pick the grid by a column only it has, or by its container ...` | both grids have that column | pick a column only one of them has, or [pick by container](#grids-with-the-same-columns-pick-by-container) |
| `Expected the grid with the column 'Header 5' to be shown within 15000 ms, on <url>` | no grid has that column (yet) | check the header text; open the tab or panel that shows the grid first |
| `2 grids on <url>: pick one by a column only it has, with the step 'I use the grid with column "<header>"' or page.grid("<header>"), or by its container ...` | a grid step ran on a window with two grids, and none was picked | add `I use the grid with column "..."` or `I use the grid in "..."` before it |

## In Java

```java
GridLibrary grid = pages.price().grid();               // the Price window's grid: the only one, or the one picked
GridLibrary grid1 = pages.price().grid("Header 1");  // the grid with a Header 1 column, whatever was picked
GridLibrary inPanel = pages.price().gridIn("firstGrid"); // the grid in PricePage's firstGrid element
GridLibrary chosen = windows.current().grid();         // the current window's grid, as GridSteps uses it
new GridLibrary(page, healer, "Header 1");              // the same, without a page object
new GridLibrary(page, healer, page.locator("#first-grid"), "#first-grid"); // a container, without a page object
```

Every method of a `GridLibrary` stays inside its grid:

```java
GridLibrary grid1 = pages.price().grid("Header 1").waitUntilLoaded();
grid1.contains("Header 1", "Value A");                          // waits for the value
Locator rows = grid1.rows(Map.of("Header 1", "Value A"));       // rows of this grid only
grid1.values(Map.of("Header 1", "Value A"), "Header 3");
grid1.elements(Map.of("Header 1", "Value A"), "checkbox").all().forEach(Locator::check);
grid1.cellIn(rows, "Header 4").locator("span.something");
```

`grid("Header 1")` always gives the grid with that column, `gridIn("firstGrid")` the grid in that element;
`grid()` follows the choice of the window. A step class of
your own that uses `windows.current().grid()` or `pages.price().grid()` therefore follows `I use the grid with
column` without any extra code:

```java
@When("I tick the {string} rows")
public void tickRows(String value) {
    GridLibrary grid = windows.current().grid().waitUntilLoaded();   // the picked grid
    grid.elements(Map.of("Header 1", value), "checkbox").all().forEach(Locator::check);
}
```

### The grid element: `root()`

For anything `GridLibrary` has no method for, `root()` is the grid element itself, as a `Locator`. Searches from it
stay inside that grid:

```java
Locator firstGrid = pages.price().grid("Header 1").waitUntilLoaded().root();
firstGrid.locator("button:has-text('Export')").click();          // that grid's Export button only
```

Call `waitUntilLoaded()` first when the grid may still be loading: `root()` does not wait. On a window with two
grids and nothing picked, `grid().root()` finds both, so pick one first.

### Picking a grid from code

The step stores the choice in the scenario's session; code can do the same:

```java
session.useGrid(windows.current().window(), "Header 1");   // like I use the grid with column "Header 1"
session.useGridIn(windows.current().window(), "firstGrid"); // like I use the grid in "firstGrid"
session.useGrid(windows.current().window(), null);        // like I use the only grid (clears both kinds)
session.gridColumn(window);                                // the column picked for a window, or null
session.gridContainer(window);                             // the container picked for a window, or null
```

Prefer `grid("Header 1")` or `gridIn("firstGrid")` in code: it says which grid it uses where it is used.

## Grids with the same columns: pick by container

When both grids show exactly the same columns, no column tells them apart. Pick the grid by the element it is in
instead. Add that element to the page object as a locator field (for the Price window, `PricePage`):

```java
/** The panel around the first grid. */
public final Locator firstGrid;

// in the constructor
this.firstGrid = this.plainPage.locator("#first-grid");
```

Then pick it:

```gherkin
When I use the grid in "firstGrid"
Then Verify Price grid is loaded
```

```java
GridLibrary grid1 = pages.price().gridIn("firstGrid").waitUntilLoaded();
```

The locator can point at the element **around** the grid (a panel, a tab, a `div` with an id: `#first-grid`) or at the
**grid element itself** (`#first-grid .ag-root-wrapper`); either way the grid is the one in it, and the container is
never healed. The name is looked up in the page object the step works on (`windows.current()`, with
`locatorNamed`), so the locator belongs in that page object, not in `grid.json`.

| Message | Means | Fix |
|---|---|---|
| `PricePage has no locator 'firstGrd': add a field public final Locator firstGrd (set in the constructor), or use one of: ...` (IllegalArgumentException) | the current page object has no locator with that name | check the spelling, or add the locator field |
| `Expected the grid in 'firstGrid' to be shown within 15000 ms, on <url>` | the element has no grid in it (yet), or the locator finds nothing | check the selector; open the tab or panel that shows the grid first |
| `2 grids in 'firstGrid' on <url>: make its locator match the element around one grid only` | the element holds both grids, or the locator finds several elements | make the selector narrower |

`I use the grid in` checks the grid before keeping the choice, so a wrong name or container fails at that step and
leaves the earlier choice as it was.

## Limits

- **Grids with the same columns and no element of their own.** Picking by container needs an element that holds
  one grid only. If the app renders both grids in the same parent without ids or classes that tell them apart, a
  positional selector (`#panel > div:nth-child(2)`) works but breaks when the layout changes.
- **Nested grids.** AG Grid's master/detail rows put a grid inside a row of another. The outer grid's lookups
  would also find the inner grid's rows. The windows this was built for have side-by-side grids, not nested ones.
- **Hidden grids.** A grid in a closed tab or panel still counts: it has its columns and its root. If one of the
  two is hidden, pick the visible one by its column as usual.

## Tests

[`GridLibraryTwoGridsTest`](../src/test/java/com/agenticqa/ui/GridLibraryTwoGridsTest.java) builds a page with two
visible AG-Grid-like grids that both have a row 0 (`page.setContent`, no application needed) and checks that:

- `grid()` fails clearly when the page has two grids;
- each grid is found by its own column and returns only its own values;
- rows, cells and checkboxes never come from the other grid;
- `root()` is that grid only;
- a column both grids have fails clearly;
- a page object's `grid()` follows the grid picked for its window, and "only grid" again fails clearly.

[`GridLibraryContainerTest`](../src/test/java/com/agenticqa/ui/GridLibraryContainerTest.java) builds two grids with
the **same** columns in `#left` and `#right` (containers as locator methods of its test page object)
and checks that:

- each grid is found by its container, whether the locator is the panel around it or the grid element itself;
- a column cannot pick them, and the message points to picking by container;
- a container with both grids, a container without a grid and an unknown locator name fail clearly;
- `grid()` follows a container picked for the window; a column choice replaces it and the other way round; "only
  grid" clears it.

```powershell
mvn test -Dtest="GridLibraryTwoGridsTest,GridLibraryContainerTest"
```
