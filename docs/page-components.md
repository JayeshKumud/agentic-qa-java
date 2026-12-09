# Page objects per scenario: `TestSession.pageComponent`

Steps get their page objects from [`Pages`](../src/main/java/com/agenticqa/ui/Pages.java), which PicoContainer
injects like the `TestSession`:

```java
// HomeSteps, CustomerUiSteps
public CustomerUiSteps(TestSession session, ServiceCleanup cleanup, Pages pages) {
    this.pages = pages;
}

pages.customers().open().search(name);
pages.home().selectRole(role);
pages.klm().open();                       // KLM GUI, its own URL: gui.klm.url
pages.gsn().open();                       // GSN GUI, its own URL: gui.gsn.url
pages.get(OrdersPage.class);              // a page that has no named method yet
```

`Pages` holds only the scenario's session and calls `PageComponentsFactory.get(type, session)`, so it needs no
`TestSession.current()` lookup. Code that is not injected (a helper, a listener) can still call
`PageComponentsFactory.get(HomePage.class)`, which finds the session through `TestSession.current()`. Both go
through the same session cache, so they return the same object.

Every call in one scenario returns the **same** `HomePage`. A new scenario gets a new one. The page objects are
kept by this method in
[`TestSession`](../src/main/java/com/agenticqa/core/TestSession.java):

```java
private final Map<Class<? extends PageComponents>, PageComponents> pageComponents = new HashMap<>();

public synchronized <T extends PageComponents> T pageComponent(Class<T> type, Supplier<T> create) {
    PageComponents existing = pageComponents.get(type);
    if (existing == null) {
        existing = create.get();
        pageComponents.put(type, existing);
    }
    return type.cast(existing);
}
```

## How a call goes

```java
// PageComponentsFactory.get
TestSession session = TestSession.current();                          // 1. the scenario on this thread
return session.pageComponent(HomePage.class,
        () -> create(HomePage.class, session));                       // 2. how to make one, if needed
```

| Call in the scenario | `pageComponents` before | What happens | Returned |
|---|---|---|---|
| 1st `get(HomePage.class)` | `{}` | `get` finds nothing, `create.get()` runs `new HomePage(page, healer)`, it is stored | the new `HomePage` |
| 2nd `get(HomePage.class)` | `{HomePage → #1}` | found, the supplier is **not** called | the same `HomePage` #1 |
| `get(CustomersPage.class)` | `{HomePage → #1}` | nothing for that class, a `CustomersPage` is created and stored | the new `CustomersPage` |
| next scenario, `get(HomePage.class)` | `{}` (new session) | created again, in the new scenario's browser context | a new `HomePage` #2 |

## The method line by line

### `<T extends PageComponents> T ... (Class<T> type, ...)`

The generic `T` ties the argument to the result: `pageComponent(HomePage.class, ...)` returns a `HomePage`, so the
step needs no cast. `extends PageComponents` means only page objects can be stored, not any class.

### `Map<Class<...>, PageComponents> pageComponents`

The key is the **class** itself. There is at most one page object of each type per scenario, and a class cannot be
mistyped the way a string name like `"homePage"` can.

The map's values are declared as plain `PageComponents`, because one map holds many different page types. That is
why the method reads into `PageComponents existing` and not into a `T`.

### `Supplier<T> create`

The caller passes **how** to make the page, not the page itself. The supplier runs only when the page does not
exist yet. That matters because creating a page calls `session.page()`, which opens the browser context:

- a page is created once, not on every `get`;
- nothing in the session knows about constructors or reflection; that stays in `PageComponentsFactory`;
- an API-only scenario that never asks for a page never starts a browser.

Passing an already-made page (`pageComponent(HomePage.class, new HomePage(...))`) would build a new page object,
and open the browser, on every call, and then throw it away.

### `if (existing == null) { existing = create.get(); pageComponents.put(type, existing); }`

Classic "create on first use": look up, create if missing, store, return.

Why not the shorter `pageComponents.computeIfAbsent(type, t -> create.get())`? A page constructor may itself ask
for another page, for example a `HomePage` that builds its `HeaderComponent` with
`PageComponentsFactory.get(HeaderComponent.class)`. That would change the map while `computeIfAbsent` is still
computing, and `HashMap.computeIfAbsent` throws `ConcurrentModificationException` in that case. With a plain
`get` and `put`, the supplier runs before the map is touched, so nested pages work.

### `return type.cast(existing);`

`existing` is a `PageComponents`; the method promises a `T`. `type.cast` converts it, checked at run time. It cannot
fail here, because the only thing ever stored under `HomePage.class` is the `HomePage` the supplier made, but
unlike a raw `(T) existing` it gives no "unchecked cast" warning and would fail at once, with the class names, if
something wrong ever got in.

### `synchronized`

A scenario runs on one thread, so in normal use no two threads call this on the same session. The keyword is a
cheap guard for code that does go to another thread (a parallel stream, a listener): without it, two threads could
both see `null` and create two pages of the same type. `TestSession`'s other lazy getters (`page()`, `healer()`)
are `synchronized` for the same reason.

Java locks are re-entrant, so the nested case above (a page constructor that calls `pageComponent` again on the
same thread) does not deadlock.

## Where the pages end

`TestSession.close(failed)`, which `TestInitializeHooks.closeBrowser` calls pass or fail, does:

```java
context = null;
page = null;
pageComponents.clear();
```

The page objects hold the scenario's Playwright `Page`, and that page belongs to the browser context that was just
closed. Clearing the map means no one can get an old page object pointing to a closed browser. And because the
session is per scenario (PicoContainer creates a new one each time), the next scenario starts with an empty map
anyway; the `clear()` just makes sure a closed session cannot hand out dead pages.

| Without the session map | With `TestSession.pageComponent` |
|---|---|
| `new HomePage(page, healer)` in every step class, or a field in each one | one `PageComponentsFactory.get(HomePage.class)` from anywhere |
| two step classes have two different `HomePage` objects for one scenario | both get the same object |
| a static cache or `ThreadLocal` of pages must be cleared after each scenario, or the next scenario gets a page of a closed browser | pages live in the session and end with it, see [scenario-context.md](scenario-context.md#one-per-scenario-nothing-to-clear) |
| parallel scenarios on a shared cache can get each other's pages | each scenario has its own session and its own map |

## Adding a page object

A page on another URL (like `KlmPage` and `GsnPage`) opens with the full URL from the properties files,
`page.navigate(Settings.getKlmUrl())`, instead of a path relative to `ui.baseUrl`.

Nothing to register. A class that implements `PageComponents` and has a public `(Page page, Healer healer)`
constructor can be used at once, in the same style as `HomePage`:

```java
public class OrdersPage implements PageComponents {

    public static final String PAGE_TITLE = "Orders";

    private final Page page;        // its locators heal
    private final Page plainPage;   // its locators never heal
    private final Healer healer;

    /** The search box. */
    public final Locator searchInput;
    /** The "No orders found" message; may rightly be missing. */
    public final Locator noOrders;

    public OrdersPage(Page page, Healer healer) {
        this.page = HealingPage.of(page, healer, this);
        this.plainPage = HealingPage.plain(page);
        this.healer = healer;
        this.searchInput = this.page.getByPlaceholder("Search by name");
        this.noOrders = this.plainPage.getByText("No orders found");
    }

    @Override public Page window()   { return plainPage; }
    @Override public Healer healer() { return healer; }

    @Override
    public OrdersPage verifyDisplayed() {
        CommonActions.assertTitle(page, PAGE_TITLE);                        // 1. the right page
        CommonActions.assertVisible(searchInput, "the orders search box");   // 2. its own element is there
        shared().waitUntilReady();                                           // 3. it has finished loading
        return this;
    }
}

// in Pages, so steps can call pages.orders()
public OrdersPage orders() {
    return get(OrdersPage.class);
}
```

Until the named method is added, `pages.get(OrdersPage.class)` works too.

If the constructor is missing, `PageComponentsFactory` fails with
`OrdersPage needs a public constructor (Page page, Healer healer)`. How to write the locators:
[locators.md](locators.md).

## Waiting until a page is ready

The applications are single-page apps: their HTML has the `<title>` and an empty element, and their scripts draw the
screen a moment later, often behind a spinner while they fetch data. A navigation that waits for DOMContentLoaded
and a title check both pass before that, so a screenshot taken then is blank. Every page's `verifyDisplayed()`
therefore checks, in this order:

| | Check | Rules out |
|---|---|---|
| 1 | `CommonActions.assertTitle(page, PAGE_TITLE)` | the wrong page, or the old page still showing (when the title changes) |
| 2 | one element only this page has, `CommonActions.assertVisible(...)` | the old screen still showing when the title stays the same |
| 3 | [`shared().waitUntilReady()`](../src/main/java/com/agenticqa/ui/SharedElements.java): the scripts have loaded (`load`), something is drawn, no loading indicator is visible | a screen that is drawn but still loading (a spinner, a progress bar, a form fetching its data) |

Step 3 comes last on purpose: right after a click, before the app has started to load the next screen, no spinner is
visible either, so only step 2 proves the new screen is there. Each wait of step 3 lasts up to `gui.openTimeoutMs`,
and passes at once on a page that is ready. The default `verifyDisplayed()` of `PageComponents` does step 3 only.

It works whichever way the next page opens:

| The app | Checked by |
|---|---|
| opens a new window, reuses an open one, or replaces the page in the same window | `WindowNavigator.switchToWindow()`, which checks the title and calls the window's `verifyDisplayed()` |
| changes the screen without a new page (a route of the app) | the next page object's `verifyDisplayed()`: `return new NextPage(window(), healer()).verifyDisplayed();` |
| is opened by URL | `open()`, which calls `verifyDisplayed()` (`CustomersPage`), or waits for its own element and then `waitUntilReady()` (`KlmPage`, `GsnPage`) |

**The loading indicators** are `SharedElements.LOADING_INDICATORS`: one selector that lists the usual ones
(`[aria-busy='true']`, Angular Material's spinner and progress bar, `.spinner`, `.loading`, `.loader`, Kendo's and
ngx-spinner's masks, BlockUI). Only visible ones count. If the application uses a loader of its own, add its selector
to the list (comma-separated). If a page always fails with "a loading indicator is still visible" although it is
loaded, something on it permanently matches one of the entries (a `.loading` class that means something else):
remove that entry. A grid's "Loading..." overlay is not in the list: `GridLibrary.waitUntilLoaded()` waits for that.

`waitForLoadState(NETWORKIDLE)` is not used: Playwright discourages it for tests, it never settles on apps that poll
the server, it adds at least 500 ms to every page, and an app can still draw its screen after the network is quiet.
