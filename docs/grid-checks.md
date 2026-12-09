# Grid checks: columns, filters, sorting

[`GridActions`](../src/main/java/com/agenticqa/ui/GridActions.java) checks what a user does with a grid's header:
the columns shown and their widths, the header filters, and sorting. Get it from any grid:

```java
GridActions actions = pages.price().grid().waitUntilLoaded().actions();
GridActions other   = windows.current().gridIn("rightPanel").waitUntilLoaded().actions();
```

The steps use the grid of the current window (or the one picked with "I use the grid ...", see
[multiple-grids.md](multiple-grids.md)). The header parts it needs are in
[`locators/grid.json`](../src/main/resources/locators/grid.json): `headerResize`, `headerFilterButton`,
`headerLabel`, `filterPopup` and `filterSearch` (AG Grid's classes). Failures are `AssertionError`s that name the
grid, the column and the values shown.

## Columns

```gherkin
Then Verify grid columns are shown
  | Name | Email |
When I resize the grid column "Name" by 40 pixels
When I resize the grid column "Name" by 200 pixels, up to 250 pixels wide
Then Verify grid column "Name" cannot be wider than 250 pixels
Then Verify grid column "Name" cannot be narrower than 60 pixels
```

| Java | What it does |
|---|---|
| `verifyColumnsVisible(List.of("Name", "Email"))` | every column is shown; the message names each missing one |
| `columnWidth("Name")` | the column's width in pixels |
| `resizeColumn("Name", 40, minWidth, maxWidth)` | drags the column's resize handle and checks the new width, kept within the limits given (null for none); returns `{before, after}` |
| `verifyMaxWidth("Name", 250)` / `verifyMinWidth("Name", 60)` | drags past the limit and checks the column stops there |

## Header filters

```gherkin
When I click the filter button of grid column "Name"
Then Verify grid header filter feature
  | Time  | Count |
  | 21:01 | 251   |
```

For each column: opens its filter, ticks only that value, checks the column shows only it, then clears the filter
again. It works with a plain checkbox list, AG Grid's set filter with **(Select All)** and a search box (the value
is searched for when the list does not show it), and tree lists (`treeitem`s). Java: `verifyFilter("Time", "21:01")`,
`verifyFilters(Map.of(...))`, `filterButton("Name")`.

## Sorting

```gherkin
Then Verify grid headers sorting functionality
  | Id     | Created  | Name | Code    |
  | number | date MDY | text | natural |
```

Each column is sorted ascending, then descending, by clicking its header, and the values read top to bottom must be
in that order. The second row (optional; empty or `auto` works the kind out) says how values compare:

| Kind | Compares | Examples |
|---|---|---|
| `number` | by value; commas, signs, currency and percent allowed | `1,250.50`, `-3`, `$20`, `15%` |
| `date` | by day and time; day first unless `date MDY` | `2026-01-31`, `31/01/2026`, `31 Jan 2026`, `27/05/2011 x1:06` |
| `time` | by time of day, also with a letter, seconds, am/pm, over 24 h | `K5:22`, `14:05:30`, `2:30 pm` |
| `text` | alphabetically, ignoring case and accents | `abc`, `Abd`, `Ébe` |
| `natural` | text with its numbers compared as numbers | `A1:3` before `A1:21`, `C3` before `C10` |

AG Grid sorts by changing each row's `row-index` without moving the rows in the page, so the values are read in
`row-index` order. A failure lists every value with the out-of-order pair marked:

```
the column 'Code' of the grid is not sorted ascending (as texts): value 1 "A1:3" comes before "A1:21"
Every value shown, top to bottom:
  1. "A1:3"   <- out of order
  2. "A1:21"   <- out of order
```

Java: `sortColumn("Code", Direction.ASC, kind, order)`, `verifySorted(...)`, `verifySorting(Map.of("Id", Kind.NUMBER))`,
`verifySorting(List.of("Id", "Name"))`. The comparison rules are in [`SortOrder`](../src/main/java/com/agenticqa/ui/SortOrder.java).

## Tests

[`GridActionsTest`](../src/test/java/com/agenticqa/ui/GridActionsTest.java) runs every check on small grids in AG
Grid's markup, and [`SortOrderTest`](../src/test/java/com/agenticqa/ui/SortOrderTest.java) the comparison rules; no
application needed.
