# Shared locators and one grid library: legacy framework vs agentic-qa-java

In the legacy framework, an element that was identical on every page (help button, dropdown menu and its `ul > li`
options, other app-shell buttons) had to be written once per page object: one shared locator did not work across
pages. In agentic-qa-java the same element is defined once, in
[`SharedElements`](../src/main/java/com/agenticqa/pages/shared/SharedElements.java), and works on every page and in
every window. The same applies to grids: one AG Grid library,
[`GridLibrary`](../src/main/java/com/agenticqa/ui/GridLibrary.java) plus
[`GridActions`](../src/main/java/com/agenticqa/ui/GridActions.java), replaces a grid object per page.

Scope: "Before" is the legacy framework: Playwright with a PageFactory, no Pages holder, no self-healing. "After" is
agentic-qa-java (Playwright, page objects under `com.agenticqa.pages`). Self-healing is not what makes shared locators
work here: they work the same with healing switched off. Selectors are shortened to the parts that matter; the legacy
code samples are illustrative.

## Before: legacy framework, one copy per page

Each page object declared its own locator for an element even when the element had the same properties on every
page. A single shared locator was tried and failed on the other pages, so the selector was copied under a new name per
page.

```java
// HomePage (legacy, illustrative)
addMasterButton = "button:has(span:text-is('Add Master'))";
addMasterOption = "ul li:has(span:text-is('Item A'))";
helpButton      = "button[aria-label='Help']";

// PricePage (legacy) - same DOM, new names
priceButton = "button:has(span:text-is('Price'))";
priceOption = "ul li:has(span:text-is('Item A'))";
helpButton  = "button[aria-label='Help']";

// CustomersPage (legacy) - and again
customerButton = ...; customerOption = ...; helpButton = ...;
```

The click logic was copied too: each page had its own "open the menu, click the option" code, with or without a
retry.

| Problem | Effect |
|---|---|
| Same selector in N page objects | A UI change to the menu or help button means N edits; missing one breaks only that page's tests |
| Different names for the same element | `addMasterButton`, `priceButton`, `customerButton`: readers cannot tell they are one component |
| Copied action logic | A fix for a flaky menu landed on one page only |
| New page = copy-paste | Every new page object started by copying the help, menu and option locators |

## After: agentic-qa-java, shared locators

The rule is now: if an element has the same properties (same tag, attributes and structure) on every page, it is
defined once and shared. Where it appears does not matter; what it is does.

```java
// SharedElements - the only definition
public final Locator helpButton;
public final Locator keyboardShortcutsButton;
public final Locator dropdownButton;   // button[data-testid^='dropdown-menu'], whatever its text
public final Locator logoutButton;     // textButton("Log Out")

public Locator dropdownOption(String option) {
    return page.locator("ul[aria-label='Dropdown Menu'] li:has(span:text-is('" + quoted(option) + "'))");
}
public Locator textButton(String text) { ... }
public Locator filterDropdownInput(String label) { ... }
```

The text that differs per page (Add Master, Price, Customer) is a parameter, not a new locator. The action is shared
too: `PageComponent.selectDropdownOption(option)` opens the menu and clicks the option on any page, with one retry.

```java
// any page object, any window
pages.home().selectDropdownOption("Item A");
pricePage.selectDropdownOption("Item B");
CommonActions.openHelp(pricePage.window(), healer);
```

| Element | Before | After |
|---|---|---|
| Help button | a field in each page | `SharedElements.helpButton` |
| Keyboard shortcuts button | a field in each page | `SharedElements.keyboardShortcutsButton` |
| Dropdown menu button | `addMasterButton`, `priceButton`, ... | `SharedElements.dropdownButton` |
| Menu options (`ul > li`) | `addMasterOption(o)`, `priceOption(o)`, ... | `SharedElements.dropdownOption(o)` |
| Text buttons (Log Out, role) | per page | `SharedElements.textButton(text)` |
| Open menu and pick option | copied per page | `PageComponent.selectDropdownOption(o)` |

## Why a single locator failed in the legacy framework, and what we did

In Playwright, a locator belongs to the `Page` (browser window) it was created from, for its whole life. The legacy
framework created a shared locator once, with the window that existed then, and had no holder to give each window its
own page object. Price and Customer open in new windows, so the shared locator kept searching the home window and
found nothing. A copy inside `PricePage` worked only because `PricePage` was created with the Price window's `Page`.

The selector was never the problem. Playwright locators are already lazy in both frameworks (resolved at each
action), so stale elements were not the cause either. The cause was which window the locator was bound to.

| In the legacy framework | What we did in agentic-qa-java |
|---|---|
| **Shared locator bound once, to the first window.** It was created in one object (a common or base page) with the `Page` of the window open at that time, and stayed bound to it | Shared locators are not stored in a long-lived object. `shared()` builds `new SharedElements(window(), healer())` on every call, from the calling page object's own window, so `pricePage.shared().helpButton` searches the Price window |
| **PageFactory, no Pages holder.** The factory created page objects on request, but nothing tracked which window each belonged to or reused them, so there was no right window to bind a shared locator to | [`Pages`](../src/main/java/com/agenticqa/pages/Pages.java) is the holder: `pages.home()`, `pages.price()` return the scenario's page objects, created once through `PageComponentFactory` and kept in the scenario's session |
| **New windows not mapped to page objects.** After a click opened the Price window, code had to find the new `Page` and build the page object by hand | [`WindowNavigator.switchToWindow(Window.PRICE_BOOKING)`](../src/main/java/com/agenticqa/pages/shared/WindowNavigator.java) opens the window, finds its `Page`, creates `PricePage` with that `Page` and registers it, so `pages.price()` and its `shared()` both run in the Price window |
| **Page text inside the selector.** The menu button selector held `'Add Master'`; the same button says Price or Customer elsewhere | The text is a parameter: `dropdownOption(option)`, `textButton(text)`. `dropdownButton` matches `button[data-testid^='dropdown-menu']` whatever its text |
| **Broad `ul > li`.** On a page with two lists, Playwright's strict mode fails, or the wrong item is clicked | Scoped and exact: `ul[aria-label='Dropdown Menu'] li:has(span:text-is('Item A'))` matches only the dropdown menu's option with exactly that text |

The first three rows are the main reason; the last two made a shared locator fail even in the right window.
Self-healing plays no part: with it switched off, `HealingPage` hands back the plain Playwright locator and sharing
still works.

```java
// legacy: shared locator created once, with the home window's Page
CommonPage common = PageFactory.create(CommonPage.class, homeWindow);
// ... a click opens the Price window (a new Page) ...
common.helpButton.click();        // still searches the home window: not found

// agentic-qa-java: bound to the caller's window on every call
PricePage price = windows.switchToWindow(Window.PRICE_BOOKING); // PricePage built on the Price window
price.shared().helpButton.click();                              // searches the Price window
price.selectDropdownOption("Item A");                           // same shared menu, Price window
```

## Architecture: before vs after

Both frameworks use Playwright and have the same layers: steps, page objects, locator definitions, window binding,
browser windows. Three things change: a Pages holder and WindowNavigator give each window its own page object, locator
definitions go from one copy per page to one shared definition plus page-only fields, and a shared locator is bound to
the caller's window on every call instead of once.

![Architecture before vs after: legacy framework vs agentic-qa-java](images/shared-locators-architecture.png)

<details>
<summary>Same diagram as Mermaid (text source)</summary>

**Before: legacy framework**

```mermaid
flowchart TB
    S["Steps, PageFactory (no Pages holder)"]
    S --> HP["HomePage<br/>own copies"]
    S --> PP["PricePage<br/>own copies"]
    S --> CP["CustomersPage<br/>own copies"]
    HP --> HL["home locators<br/>help, menu, li<br/>'Add Master'"]
    PP --> PL["price locators<br/>help, menu, li<br/>'Price'"]
    CP --> CL["customer locators<br/>help, menu, li<br/>'Customer'"]
    HL & PL & CL --> B["Binding: shared locator made once<br/>with the home window's Page, kept for life<br/>no page object per window to rebind it"]
    B --> HW["Home window<br/>locators bound here"]
    B -. "home locators miss it" .-> PW["Price window"]
```

**After: agentic-qa-java**

```mermaid
flowchart TB
    S["Steps, Pages holder, WindowNavigator"]
    S --> HP["HomePage<br/>+ shared()"]
    S --> PP["PricePage<br/>+ shared()"]
    S --> CP["CustomersPage<br/>+ shared()"]
    HP & PP & CP --> F["Page fields<br/>grid, form fields (page-only)"]
    HP & PP & CP -- "shared()" --> SE["SharedElements<br/>help, shortcuts, dropdown<br/>dropdownOption(o): ul > li"]
    F & SE --> B["Binding: per call, caller's window<br/>shared() uses the page object's window()<br/>WindowNavigator: one page object per window"]
    B --> HW["Home window<br/>shared() bound here"]
    B --> PW["Price window<br/>shared() bound here"]
```

</details>

In the legacy framework, a shared locator was created once with the home window's Page, so it never reached the Price
window, and each page got its own copy instead. In agentic-qa-java, every page calls `shared()`, so one
`SharedElements` serves all pages, bound on each call to whichever window the page is in.

## Design

Every page object reaches the shared elements through one method, `shared()`, bound to its own window and healer.

![Design: one SharedElements definition instead of a copy per page](images/shared-locators-design.png)

| Part | Role |
|---|---|
| `PageComponent.shared()` | Default method on every page object: `new SharedElements(window(), healer())`, so the shared locators run in that page's window |
| `SharedElements` | The single definition: `public final Locator` fields set in the constructor, plus methods for elements found by text (`dropdownOption`, `textButton`, `filterDropdownInput`) and `waitUntilReady()` |
| `HealingPage.of(page, healer, this)` | Called in the `SharedElements` constructor; the owner is `SharedElements`, so each element's key (for example `SharedElements.helpButton`) is the same from every page |
| `PageComponent` default methods | Shared actions: `selectDropdownOption`, `clickFilterDropdown`, `filterDropdownValue` |
| [`CommonActions`](../src/main/java/com/agenticqa/pages/shared/CommonActions.java) | Static helpers for any window: `openHelp`, `openKeyboardShortcuts`, `logout`, `assertVisible` |
| `locators/common.json` | Same idea for JSON locators: `LocatorRepository.get` looks in the page's file, then falls back to `common.json` |

A page object's own fields stay in the page object. Only elements whose properties match across pages move to
`SharedElements`.

## Benefits

One definition per element means one place to fix, one name to learn and one behaviour on every page.

| Benefit | How |
|---|---|
| One fix for a UI change | If the help button or the menu `ul > li` markup changes, `SharedElements` is the only file to edit; every page picks it up |
| Less code | Page objects keep only locators that are really theirs; new pages get help, menu, options and text buttons for free through `shared()` |
| Same name everywhere | `dropdownOption("Item A")` reads the same on the home page and the Price window, in code and in step definitions |
| Same behaviour everywhere | The reopen-once retry in `selectDropdownOption` and the `waitUntilReady()` check run on every page, not only the page that got the fix |
| Works in any window | `SharedElements` is bound to a `Page`, so the same locators work in the home window and in windows the app opens (`CommonActions.openHelp(pricePage.window(), healer)`) |
| Easier review and scanning | Duplicate selectors no longer exist to be found; a reviewer sees a new shared element in one file |
| Extra in agentic-qa-java: healing | The key is `SharedElements.helpButton` on every page, so the self-healing feature (which the legacy framework does not have) keeps one fingerprint per shared element. Not needed for sharing to work, but a heal learned on one page then helps all pages |

## Guidelines: share or keep on the page

Share a locator when its properties match on every page; keep it in the page object when they do not, even if the
element looks similar.

| Share it in `SharedElements` when | Keep it in the page object when |
|---|---|
| The selector is identical on every page (same tag, attributes, structure) | The markup differs, even if it looks alike |
| Only a visible text differs: make the text a parameter | The element exists on one page only |
| The element is part of the app shell (header, help, menus, log out) | The meaning is page-specific (a grid column, a form field) |
| The same action is needed on every page | The page needs its own wait or behaviour |

Example of keeping one on the page: `PricePage.dropdownOption` finds `ul.dropdownK5 li:has(p ...)`, a different list
component from the shared `ul[aria-label='Dropdown Menu'] li:has(span ...)`. Same idea, different properties, so it
stays on `PricePage`.

To add a shared element:

1. Check that the selector matches on at least two pages, in each window it appears in.
2. Add it to `SharedElements` as a `public final Locator` set in the constructor, or as a method when it takes a text.
3. Put any action that every page needs in `PageComponent` (default method) or `CommonActions`.
4. Remove the page-level copies and point their callers at `shared()`.

## Grids: one AG Grid library for every page

Every page's grid is now handled by one AG Grid library, `GridLibrary` plus `GridActions`, instead of a separate grid
object per page. The legacy framework had a grid object per page; agentic-qa-java has one, and every page object
reaches it through `grid()`.

### Before: legacy framework, a grid object per page

Each page with a grid or table had its own grid class or methods: its own row and cell selectors, its own "find row",
"get cell", sort and filter code, and its own wait for the grid to load. The grids were all AG Grids with the same
markup, but the code was written again for each page.

```java
// legacy (illustrative)
class PriceGrid    { Locator row(String v) {...} Locator cell(int row, int col) {...} void sortBy(...) {...} }
class CustomerGrid { Locator row(String v) {...} Locator cell(int row, int col) {...} void sortBy(...) {...} }
class HomeGrid     { ... }   // and again
```

| Problem | Effect |
|---|---|
| One grid object per page | A change to the grid markup or a fix to a wait means editing every grid class |
| Cells by column position | Moving or hiding a column broke the tests |
| Grid steps per page | `Verify Price grid ...`, `Verify Customer grid ...`: the same check written once per page |
| Different behaviour per page | One grid class waited for the loading overlay, another did not; sorting and filtering checks differed |

### After: agentic-qa-java, one grid solution

| Part | What it does |
|---|---|
| `GridLibrary` | Finds things in one grid: `waitUntilLoaded()`, `rows(match)`, `cells(match, header)`, `cellIn(row, header)`, `values(match, header)`, `columnValues(header)`, `contains(header, value)`, `elements(match, "checkbox")` |
| `GridActions` (`grid.actions()`) | Column checks: `verifyColumnsVisible`, `resizeColumn`, `verifyMaxWidth` / `verifyMinWidth`, `verifyFilter(s)`, `sortColumn`, `verifySorted`, `verifySorting` |
| [`locators/grid.json`](../src/main/resources/locators/grid.json) | AG Grid's standard selectors, once: `root` (`.ag-root-wrapper`), `headerCell`, `row`, `cell`, `loadingOverlay`, filter and resize parts |
| [`GridSteps`](../src/test/java/com/agenticqa/steps/GridSteps.java) | One set of grid steps for every window: `Verify grid is loaded`, `Verify grid column ... contains ...`, `I use the grid with column ...` |

Columns are found by header text, not position, and rows by the values they show:

```java
GridLibrary grid = pricePage.grid().waitUntilLoaded();
grid.rows(Map.of("Header 1", "Value A"));                     // rows showing Value A in Header 1
grid.values(Map.of("Header 1", "Value A"), "Header 2");      // what Header 2 shows in those rows
grid.elements(Map.of("Header 1", "Value A"), "checkbox");    // checkboxes in those rows
grid.actions().verifySorted("Header 2", Direction.ASC, Kind.TEXT, null);

customersPage.grid().contains("Header 3", "Value C");         // same class, another page
```

### Grid architecture: before vs after

![Grid architecture before vs after](images/grid-architecture.png)

<details>
<summary>Same diagram as Mermaid (text source)</summary>

**Before: legacy framework**

```mermaid
flowchart TB
    PS["PriceSteps<br/>own steps"] --> PP["PricePage<br/>own grid code"] --> PG["PriceGrid<br/>row(value), cell(row, col)<br/>sortBy(...), own waits"] --> PW["AG Grid<br/>Price window"]
    CS["CustSteps<br/>own steps"] --> CP["CustomersPage<br/>own grid code"] --> CG["CustomerGrid<br/>row(value), cell(row, col)<br/>sortBy(...), own waits"] --> CW["AG Grid<br/>Customer window"]
    HS["HomeSteps<br/>own steps"] --> HP["HomePage<br/>own grid code"] --> HG["HomeGrid<br/>row(value), cell(row, col)<br/>sortBy(...), own waits"] --> HW["AG Grid<br/>Home window"]
```

**After: agentic-qa-java**

```mermaid
flowchart TB
    S["GridSteps, one set for every window<br/>windows.current().grid()"]
    S --> PP["PricePage<br/>window()"]
    S --> CP["CustomersPage<br/>window()"]
    S --> HP["HomePage<br/>window()"]
    PP & CP & HP --> G["PageComponent.grid(), inherited<br/>grid(column), gridIn(container); pick per window"]
    G --> L["GridLibrary<br/>rows, cells, values, elements, columnValues<br/>waitUntilLoaded(), selectors: grid.json"]
    L -- "actions()" --> A["GridActions<br/>sort, filter, resize, visible"]
    L & A --> W["AG Grid in the caller's window<br/>every lookup stays inside one grid root"]
```

</details>

Before, each page had its own steps, grid class and selectors for the same AG Grid. After, one set of steps asks the
current page object for `grid()`, and every page object hands the same `GridLibrary` its own window.

### How one grid object works with different page objects

The grid never depends on which page object it is used from. It needs only the browser window (`Page`) and the
healer, and every page object can give those. Six pieces make that work.

1. **The grid takes a window, not a page class.** `new GridLibrary(Page window, Healer healer)` has no `PricePage` or
   `CustomersPage` parameter. Any page object passes its own `window()`, so the grid searches that page's window, just
   like `shared()` for shared locators.
2. **`grid()` is a default method on `PageComponent`.** Every page object implements
   [`PageComponent`](../src/main/java/com/agenticqa/pages/PageComponent.java), so `pricePage.grid()`,
   `customersPage.grid()` and `pages.home().grid()` all exist without a line of grid code in those classes. They
   return the same `GridLibrary` type bound to their own window.
3. **Steps use the current page object through the interface.** `GridSteps` calls `windows.current().grid()`.
   `WindowNavigator.current()` returns a `PageComponent` (the page object of the window the scenario is on), so one
   step class works on the Price, Customer or any other window. No step per page.
4. **Columns by header text, rows by value.** `headerCell` finds the header showing the text and reads its AG Grid
   `col-id`; cells are `.ag-cell[col-id=...]` and rows are matched by `row-index`, including pinned parts. No column
   positions, so the same code fits every grid's columns.
5. **Every lookup stays inside one grid root.** The library searches only inside its `.ag-root-wrapper`. With several
   grids in a window, pick one: `grid("Header 1")` (a column only that grid has) or `gridIn("firstGrid")` (a container
   locator of the page). Steps: `I use the grid with column ...`, `I use the grid in ...`. The pick is kept per window
   in the scenario's `TestSession`, so each window remembers its own grid (see [multiple-grids.md](multiple-grids.md)).
6. **Page-specific grid checks build on the shared grid.** A check only one page needs stays in its page object but
   uses `grid()`, for example `PricePage.verifySelectionShown` calls `grid().cells(match, header)`. Markup lives in
   `grid.json`, so a grid change is one edit.

```java
// PageComponent: every page object inherits these
default GridLibrary grid()                       // the window's grid, or the one picked for it
default GridLibrary grid(String column)          // the grid with this column
default GridLibrary gridIn(String containerName) // the grid inside a locator of this page

// GridSteps: one step for every window
@Then("Verify grid column {string} contains {string}")
public void columnContains(String header, String value) {
    assertTrue(windows.current().grid().contains(header, value), ...);   // Price, Customer, any window
}
```

## The building blocks that make sharing possible

Shared locators and one grid library work because every page object is created on the right window, kept for the
scenario, and given the same common methods. Each class below does one part of that.

| Class | Its part in sharing |
|---|---|
| [`TestSession`](../src/main/java/com/agenticqa/core/TestSession.java) | One per scenario: holds the browser `Page`, the healer, the page objects (one per type) and the grid picked per window. Every page object, `shared()` and `grid()` get their window from here, with no static globals, so parallel scenarios never share pages or locators |
| [`PageComponent`](../src/main/java/com/agenticqa/pages/PageComponent.java) | The interface every page object implements: `window()` and `healer()`, plus default `shared()`, `grid()`, `selectDropdownOption()` and `verifyDisplayed()`. Common behaviour is written once and inherited, and code can work with "any page" as a `PageComponent` |
| [`PageComponentFactory`](../src/main/java/com/agenticqa/pages/PageComponentFactory.java) | Creates each page object once per scenario through its `(Page, Healer)` constructor and stores it in `TestSession`, so the same instance, bound to the right window, comes back every time |
| [`Pages`](../src/main/java/com/agenticqa/pages/Pages.java) | The holder the legacy framework lacked: `pages.home()`, `pages.price()` give steps the scenario's page objects, so steps never build page objects or pass windows by hand |
| [`Window`](../src/main/java/com/agenticqa/pages/Window.java) | The app's windows in one enum: each one's dropdown text (also its title) and its page object class, so a newly opened window maps to the right page object type |
| [`WindowNavigator`](../src/main/java/com/agenticqa/pages/shared/WindowNavigator.java) | Opens or switches to a window, finds its `Page`, builds the page object on it and registers it in the session. `current()` returns the page object of the window steps are on, so shared and grid steps work on any window |
| `SharedElements`, `CommonActions` | The single definition of shared elements and actions; bound to whichever window they are given |
| `GridLibrary`, `GridActions`, `grid.json` | The single grid solution; takes a window, not a page class |
| [`LocatorRepository`](../src/main/java/com/agenticqa/ui/LocatorRepository.java), `common.json` | JSON locators: a name missing from a page's file is looked up in `common.json` |
| Playwright `Locator` | A lazy query resolved at each action, so one definition always finds the element showing now |
| `HealingPage`, `Healer` (optional) | Not needed for sharing; with healing on, a shared element keeps one fingerprint for every page |

Together: `TestSession` keeps the scenario's page objects, `PageComponentFactory` and `WindowNavigator` bind each one
to its own window, and `PageComponent` gives every one `shared()` and `grid()`. So one definition runs in whichever
window the caller is in.
