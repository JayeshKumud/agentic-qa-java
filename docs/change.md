# Migration plan: shared locators and one grid library in the legacy framework

The legacy framework can adopt shared locators and one AG Grid library in about 7 weeks (plus 1 week buffer), in six
phases. Each phase adds a layer alongside the old code, moves callers over, and ends with a gate: all 140 tests pass
twice in a row before the next phase starts. Feature files do not change. The order matters: first a per-scenario
session and window-aware page objects, because shared locators and the shared grid only work once every page object is
built on its own window.

Assumptions (confirm in [Open questions](#open-questions-to-confirm-before-week-1)):

- The legacy framework is Java, Playwright and Cucumber, with its own PageFactory and no Pages holder.
- None of the agentic-qa-java pieces exist there yet: no `TestSession`, `PageComponent`, `PageComponentFactory`,
  `Pages`, `WindowNavigator` or self-healing. They are built in the legacy codebase, modelled on agentic-qa-java, not
  copied as a dependency.
- One engineer, part of whose time goes to keeping the suite running. Two engineers can run phases 3 and 4 in parallel
  and save about 2 weeks.
- Self-healing is out of scope. It can be added after week 7 without changing this plan.

## Rules that keep all 140 tests green

Every change is additive first, switched over second, and deleted last. No phase removes old code until every caller
uses the new code and the suite is green.

| Rule | How it is applied |
|---|---|
| Add, switch, then delete | New code is added next to the old. Callers move over one at a time. Old code is deleted only in phase 5 |
| Old methods delegate, they do not vanish | A legacy field or method such as `priceButton` or `PriceGrid.cell(...)` stays, but its body calls the new code. Step definitions keep compiling and behaving the same |
| Feature files are frozen | No Gherkin line changes. Step text stays; only the Java behind a step changes |
| One kind of change per pull request | For example "help button moves to SharedElements". Small pull requests are easy to review and to revert |
| Every pull request runs all 140 | A merge needs the full suite green. Phase gates need it green twice in a row, to separate real breaks from flaky tests |
| Baseline first | Known-flaky and known-failing tests are listed in week 1, so a new failure is never confused with an old one |
| A switch for the riskiest change | The grid swap (phase 4) runs behind a setting such as `grid.impl=legacy` or `new`, so one setting rolls it back |

## Roadmap at a glance

The phases run in order because each builds on the one before: the session and window-aware page objects come first,
then shared locators and the grid library on top of them.

```text
           +------------------------------------------+
Week 1     | Phase 0: Baseline and inventory          |  <> Baseline saved; CI runs all 140 per PR
           | Run 140 x3, flaky list, inventories      |
           +------------------------------------------+
                                 |
                                 v
           +------------------------------------------+
Week 2     | Phase 1: Scenario session, PageComponent |  <> 140 green twice; no step changed
           | One session per scenario; window()       |
           +------------------------------------------+
                                 |
                                 v
           +------------------------------------------+
Week 3     | Phase 2: Pages holder, factory, windows  |  <> 140 green twice; window steps moved
           | Page object per window; navigator        |
           +------------------------------------------+
                                 |
                                 v
           +------------------------------------------+
Week 4     | Phase 3: Shared locators                 |  <> 140 green twice; one shared class
           | SharedElements, shared(); delegates      |
           +------------------------------------------+
                                 |
                                 v
           +==========================================+
Weeks 5-6  | Phase 4: One grid library (riskiest)     |  <> 140 green twice on grid.impl=new
           | GridLibrary, grid(); grid.impl switch    |
           +==========================================+
                                 |
                                 v
           +------------------------------------------+
Week 7     | Phase 5: Clean up and finalize           |  <> Definition of done
           | Delete delegates; parallel run; guide    |
           +------------------------------------------+
                                 |
                                 v
           +------------------------------------------+
Week 8     | Buffer                                   |
           | Flaky fixes, reviews, holidays           |
           +------------------------------------------+

<> = gate: the next phase starts only when it is met.  +===+ = riskiest phase
```

With two engineers, phases 3 and 4 can run side by side after the phase 2 gate, which brings the plan to about 5 weeks
plus buffer.

## Phase-by-phase steps

### Phase 0: Baseline and inventory (week 1)

Goal: know exactly what passes today and what will move.

1. Run all 140 tests three times on the main branch. Record pass, fail and flaky per test, plus total run time.
2. Fix or quarantine (tag `@known-flaky`) tests that fail without any change. They must not block gates later.
3. List every place a Playwright `Page` is created, stored (static fields, base classes) or switched when a new window
   opens.
4. List the duplicated locators: help, keyboard shortcuts, dropdown button, `ul > li` options, text buttons, filter
   dropdowns. Note which page objects hold each copy. The offline framework scanner (`D:\Projects\framework-scanner`)
   can find duplicate selectors.
5. List every grid class and grid method (`PriceGrid`, `CustomerGrid` ...) and the steps that call them. Mark which
   use column positions.
6. Map tests to areas: which of the 140 touch new windows, shared elements, grids. These are the tests to watch in
   each phase.

Exit gate: baseline report saved; inventories reviewed; CI runs all 140 on every pull request.

### Phase 1: Scenario session and PageComponent (week 2)

Goal: one place per scenario holds the browser, and every page object can say which window it is on.

1. Add a `ScenarioSession` (the legacy version of `TestSession`): one per scenario, holding the context, the first
   `Page`, and later the page objects. Create it in a `@Before` hook and close it in `@After`.
2. Make the legacy static page holder (for example `DriverManager.getPage()`) read from the session. Old callers keep
   working unchanged.
3. Add a `PageComponent` interface with `Page window()`. Make each page object implement it by returning the `Page` it
   already holds: one method per class, no behaviour change.

Exit gate: 140 green twice; page objects compile against `PageComponent`; no step definition changed.

### Phase 2: Pages holder, factory, windows (week 3)

Goal: each window has its own page object, created once per scenario and built on that window's `Page`. Each step is
explained with code in [Phase 2 explained](#phase-2-explained-pages-holder-factory-windows).

1. Add a factory method that creates a page object once per scenario through a `(Page)` constructor and caches it in
   the session. Make the legacy PageFactory call it, so existing calls get the cached object.
2. Add `Pages` (the holder): `pages.home()`, `pages.price()` ... injected into step classes. New code uses it; old code
   may keep using PageFactory.
3. Add a `Window` enum: each app window's title and page object class.
4. Add `WindowNavigator`: `switchToWindow(Window)` opens the window, finds its new `Page`, builds the page object on
   it, registers it; `current()` returns the page object of the window steps are on.
5. Move the window-switching step definitions to `WindowNavigator`, one step per pull request. Step text unchanged.

Exit gate: 140 green twice; every test that opens a new window passes through `WindowNavigator`.

### Phase 3: Shared locators (week 4)

Goal: each shared element is defined once and works in every window. Each step is explained with code in
[Phase 3 explained](#phase-3-explained-shared-locators).

1. Add `SharedElements(Page)` and a default `shared()` on `PageComponent` that returns
   `new SharedElements(window())`. Add `CommonActions` for help, shortcuts and log out.
2. Move one element at a time, in this order: help, keyboard shortcuts, log out and text buttons, dropdown button,
   dropdown `ul > li` options, filter dropdowns. Pass page text (Add Master, Price) as a parameter, and scope
   `ul > li` to the menu with exact text.
3. For each element, turn the page-level copies into delegates (`helpButton` returns `shared().helpButton`) and mark
   them deprecated. Run the suite.
4. Add `selectDropdownOption(option)` on `PageComponent` with the reopen-once retry; point the per-page "open menu and
   click" methods at it.

Exit gate: 140 green twice; no selector for a shared element exists outside `SharedElements`, except in deprecated
delegates.

### Phase 4: One grid library (weeks 5 and 6)

Goal: every grid is handled by `GridLibrary` and `GridActions`, reached through `grid()`.

1. Add `grid.json` (or constants) with AG Grid's selectors: root, header cell, row, cell, loading overlay, filter and
   resize parts.
2. Add `GridLibrary(Page)`: `waitUntilLoaded`, `rows(match)`, `cells(match, header)`, `values`, `columnValues`,
   `contains`, `elements`. Add `GridActions` for sort, filter, resize and visible columns. Unit-test both against one
   real page first.
3. Add default `grid()`, `grid(column)` and `gridIn(container)` on `PageComponent`, and a per-window grid choice in the
   session for windows with two grids.
4. Behind `grid.impl`, make one legacy grid class (start with the one used by the fewest tests) delegate to
   `GridLibrary`. Map position-based calls to headers (`cell(row, 3)` becomes the header of column 3). Run the suite
   with `grid.impl=new` and with `legacy`.
5. Repeat for the other grid classes, one per pull request.
6. Add generic grid steps (`Verify grid column ... contains ...`) next to the old ones. New tests use them; old step
   text stays and delegates.

Exit gate: 140 green twice with `grid.impl=new`; every grid class only delegates.

### Phase 5: Clean up and finalize (week 7)

Goal: one way to do each thing, documented.

1. Point remaining callers at `shared()` and `grid()` directly; delete the deprecated delegates and the legacy grid
   classes.
2. Remove the `grid.impl` switch once every run since the phase 4 gate (at least 5 full runs) is green on `new`.
3. Run the suite in parallel (if the legacy suite runs in parallel) to prove the per-scenario session holds.
4. Compare run time and pass rate with the week 1 baseline.
5. Write the team guide: where shared elements live, when to share a locator, how to use `grid()`, how to add a
   window.

Exit gate: [definition of done](#finalize-definition-of-done).

### Week 8: buffer

For flaky tests found on the way, review rounds, and holiday time.

## Test changes

The 140 tests keep their feature files. What changes is the Java behind them, in small steps, and nothing a test checks
changes.

| Layer | Phases 0 to 4 | Phase 5 |
|---|---|---|
| Feature files (140 scenarios) | No change | No change |
| Step text (`@Given`, `@When`, `@Then`) | No change | No change; new generic grid and window steps are only added |
| Step definition bodies | Window steps move to `WindowNavigator` (phase 2); otherwise unchanged, because old page methods delegate | Call `pages.x()`, `shared()` and `grid()` directly |
| Page objects | Implement `PageComponent`; duplicated locators and grid methods become delegates | Delegates deleted; only page-only locators remain |
| Grid classes (`PriceGrid` ...) | Delegate to `GridLibrary` behind `grid.impl` | Deleted |
| Hooks | `ScenarioSession` created in `@Before`, closed in `@After` (phase 1) | No change |
| Assertions and test data | No change | No change |

Which tests to watch per phase (from the week 1 map):

- Phase 1: all 140, because the session touches browser start-up.
- Phase 2: tests that open or switch windows.
- Phase 3: tests that use help, menus, dropdown options or text buttons.
- Phase 4: tests that read, sort or filter a grid, run with both `grid.impl` values.

New tests written during the migration use the new API from the start (`pages`, `shared()`, `grid()`), so they never
need moving.

## Risks and rollback

Every phase can be undone by reverting its pull requests, because old code is only deleted in phase 5.

| Risk | Phase | Sign | Mitigation | Rollback |
|---|---|---|---|---|
| A static `Page` is still used somewhere and points at the wrong window | 1, 2 | A test fails only after a new window opens | Phase 0 inventory of every `Page` holder; make the old holder read from the session | Revert the pull request; the old holder still works |
| Parallel scenarios share a session | 1 | Tests pass alone and fail together | Session per scenario (Cucumber object factory or `ThreadLocal`), never static | Run serially until fixed |
| A "shared" element differs on one page | 3 | Only that page's tests fail | Check the selector on every window before moving it; keep that page's own locator | Keep the page-level locator for that page |
| Grid columns read by position break when mapped to headers | 4 | A grid test reads the wrong column | Map position to header once per grid class, checked against the real header row | `grid.impl=legacy` |
| A window has two grids | 4 | Strict-mode error or rows mixed from two grids | `grid(column)` or `gridIn(container)`; per-window choice in the session | `grid.impl=legacy` |
| Flaky tests hide real breaks | All | Random failures at gates | Week 1 baseline; gates need two green runs | Quarantine with `@known-flaky`, fix in the buffer week |
| Delivery work competes for the same engineer | All | Phases slip | Week 8 buffer; phases 3 and 4 can run in parallel with a second engineer | Pause between phases: every gate leaves the suite green and shippable |

## Finalize: definition of done

The migration is finished when every box below is ticked.

- [ ] All 140 tests pass on three consecutive full runs, with no test newly quarantined since week 1
- [ ] Pass rate is the same as or better than the week 1 baseline, and run time is within 10% of it
- [ ] Feature files are unchanged (`git diff` of the feature folder against the week 1 tag is empty)
- [ ] Every page object implements `PageComponent` and is created through the factory, once per scenario
- [ ] Every window switch goes through `WindowNavigator`
- [ ] Help, shortcuts, log out, text buttons, dropdown button and `ul > li` options exist only in `SharedElements`
- [ ] Every grid read, sort and filter goes through `GridLibrary` or `GridActions`; legacy grid classes are deleted
- [ ] The `grid.impl` switch and all deprecated delegates are removed
- [ ] The suite passes in parallel, if it is run in parallel
- [ ] The team guide is written and reviewed: shared elements, `grid()`, adding a window, when to share a locator

## Open questions to confirm before week 1

- [ ] Test runner: Cucumber with TestNG or JUnit? Does the suite run in parallel today?
- [ ] How do step classes get page objects now: dependency injection (PicoContainer), static fields, or `new` in each
  step?
- [ ] Where is the Playwright `Page` held today: a static driver manager, a base page class, or a hook field?
- [ ] How many windows does the app open, and do any windows show two grids at once?
- [ ] Do the legacy grid classes read cells by column position, by header, or both?
- [ ] How many engineers, and what share of their time? This sets whether the timeline is 7 or 5 weeks.
- [ ] Start date, and holidays to plan around.

## Phase 2 and phase 3 explained, with code

Each step of phase 2 and phase 3 below has a one or two line explanation and one or two lines of code. Class names
follow agentic-qa-java (`ScenarioSession` is the legacy name for its `TestSession`); the code is a sketch to adapt, not
to paste as is.

Why these two phases go together: in the legacy framework a shared locator failed because it was bound to the first
window's `Page`. Phase 2 makes sure every page object is built on its own window; phase 3 then puts each shared locator
in one place and binds it to the caller's window.

### Phase 2 explained: Pages holder, factory, windows

#### Step 1: The factory creates each page object once per scenario

Instead of `new PricePage(page)` in many places (a new object each time, maybe on the wrong `Page`), ask the factory.
It builds the page object once with the scenario's `Page`, keeps it in the session, and returns the same one after.

```java
PricePage price = PageFactory.get(PricePage.class);   // 1st call: new PricePage(session.page()); later: same object
// inside get(): return session.pages().computeIfAbsent(type, t -> create(t, session.page()));
```

#### Step 2: A Pages holder, injected into the step classes

One class with a getter per page object. Cucumber (PicoContainer) gives every step class the same `Pages`, so all
steps of a scenario share the same page objects and never construct them.

```java
public PriceSteps(Pages pages) { this.pages = pages; }   // PicoContainer injects it
pages.price().openFilter();                             // no new PricePage(...) in steps
```

#### Step 3: A Window enum lists the app's windows

Each entry says how the window is recognised (its title or menu text) and which page object belongs to it, so the
code knows which class to build when that window opens.

```java
enum Window { HOME("Home", HomePage.class), PRICE_BOOKING("Price Booking", PricePage.class) }
```

#### Step 4: WindowNavigator opens a window and builds its page object on it

It clicks what opens the window, catches the new `Page`, creates the page object with that `Page` and stores it in the
session. From then on `pages.price()` is bound to the Price window, not the home window.

```java
Page win = home.window().context().waitForPage(() -> home.selectDropdownOption("Price Booking")); // the new window
PricePage price = session.put(PricePage.class, new PricePage(win));                                // built on it
```

Steps then only call: `PricePage price = windows.switchToWindow(Window.PRICE_BOOKING);`

#### Step 5: Move the window steps to WindowNavigator, one per pull request

Each step that switches windows by hand is rewritten to use the navigator. The step text stays the same, so the
feature files and the 140 tests do not change.

```java
// before: Page p = context.pages().get(1); PricePage price = new PricePage(p);
windows.switchToWindow(Window.PRICE_BOOKING);   // after: same @When text, new body
```

### Phase 3 explained: Shared locators

#### Step 1: SharedElements, shared() and CommonActions

`SharedElements` holds every element that is the same on all pages. `shared()` on the `PageComponent` interface
creates it with the calling page object's window on every call, so it always searches the right window.

```java
default SharedElements shared() { return new SharedElements(window()); }   // in PageComponent
pricePage.shared().helpButton.click();                                      // the help button of the Price window
```

`CommonActions` holds the one-line actions built on them, for any window: `CommonActions.openHelp(price.window());`

#### Step 2: Move one element at a time, text as a parameter, `ul > li` scoped

Move help first, then shortcuts, log out and text buttons, dropdown button, dropdown options, filter dropdowns. Text
that differs per page becomes a parameter, and `ul > li` is limited to the dropdown menu with an exact text match.

```java
// before, per page: priceOption = "ul li:has(span:text-is('Item A'))"   (broad, text fixed)
public Locator dropdownOption(String o) { return page.locator("ul[aria-label='Dropdown Menu'] li:has(span:text-is('" + o + "'))"); }
```

#### Step 3: The old copies become deprecated delegates

The page-level locator stays, so every existing caller still compiles and works, but it now returns the shared one.
Assign it in the constructor, after the page is set: a field initializer runs before the constructor body, when
`window()` is still null.

```java
@Deprecated public final Locator helpButton;   // in PricePage
this.helpButton = shared().helpButton;         // in the constructor, after this.page = page
```

Callers move to `shared().helpButton` over time; phase 5 deletes the delegates.

#### Step 4: One selectDropdownOption, with the retry, for every page

The "open the menu, click the option" code is written once on `PageComponent`, with one retry when the list closes too
soon. The per-page methods (`selectAddMasterOption`, ...) keep their names but just call it.

```java
default void selectDropdownOption(String o) { shared().dropdownButton.click(); shared().dropdownOption(o).click(); }
public HomePage selectAddMasterOption(String o) { selectDropdownOption(o); return this; }   // old name, new body
```

The full version wraps the first click in `try { ... } catch (PlaywrightException listClosed) { ... }` and opens the
menu once more, as `PageComponent.selectDropdownOption` does in agentic-qa-java.
