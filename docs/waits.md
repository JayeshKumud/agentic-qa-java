# Waiting for pages and grids: which wait to use when

Four waits look alike but answer different questions. Pick by the question you need answered:

| Wait | Question it answers | Knows which page? |
|---|---|---|
| `page.waitForLoadState()` | Has whatever is in this tab right now finished loading? | No |
| `PageComponent.verifyDisplayed()` (the default) | Is this window ready: loaded, something drawn, no spinner? | No |
| A page's own `verifyDisplayed()` (`HomePage`, `LoginPage` ...) | Is **this** page shown, and is it ready? | Yes |
| `grid().waitUntilLoaded()` | Has this window's grid drawn its header and rows, with no loading overlay? | It checks the grid, not the page |

The rule in one line: after a click that changes page, call the next page's own `verifyDisplayed()`; before reading a
grid, call `grid().waitUntilLoaded()`; use `waitForLoadState()` only on a page you already hold.

## 1. `page.waitForLoadState()`

Waits until the document **currently** in the tab reaches the `load` state. It does not know which page you expect: if
the old page is still there, already loaded, it returns at once.

**Use it** when you already hold the page you want, for example a new window you just caught:

```java
// CommonActions.openHelp: the help window is a new Page, so its load state is the one that matters
Page help = HealingPage.plain(page).waitForPopup(() -> new SharedElements(page, healer).helpButton.click());
help.waitForLoadState();
```

`WindowNavigator` does the same for every window it opens (`window.waitForLoadState()` on the new `Page`), then checks
the window with its page object's `verifyDisplayed()`.

**Do not rely on it** right after a click that changes page in the same tab:

```java
signInButton().click();
page.waitForLoadState();   // may still see the login page, already loaded: returns before the home page comes
```

Right after the click the navigation may not have started, so this checks the old page. Wait for the next page
instead (section 3).

## 2. `PageComponent.verifyDisplayed()`: the default

The default in [`PageComponent`](../src/main/java/com/agenticqa/pages/PageComponent.java) only calls
`shared().waitUntilReady()`, which waits (each up to `gui.openTimeoutMs`) until:

1. the window has loaded (`load` state),
2. something is drawn in the body,
3. no loading indicator (`SharedElements.LOADING_INDICATORS`: spinners, progress bars, `aria-busy`) is visible.

```java
default PageComponent verifyDisplayed() {
    shared().waitUntilReady();
    return this;
}
```

**Use it** for a page object that has no checks of its own, such as `GenericPage` for a window the framework does not
know, or when you are already sure you are on the right page and only need it settled:

```java
PageComponent page = windows.current();   // a window opened by the app, not one we have a page class for
page.verifyDisplayed();                   // ready, whatever page it is
```

**It does not prove** which page is shown. A finished old page passes it too.

## 3. A page's own `verifyDisplayed()`

Every real page object overrides it: first proof that **this** page is shown (its title and an element only it has,
each waited for up to `ui.waits.assertionMs`), then `shared().waitUntilReady()`.

```java
// HomePage
@Override
public HomePage verifyDisplayed() {
    CommonActions.assertTitle(page, PAGE_TITLE);                                     // 1. the right page...
    CommonActions.assertVisible(shared().dropdownButton, "the home page's dropdown button");
    shared().waitUntilReady();                                                       // 2. ...and ready
    return this;
}
```

The order matters. The checks keep retrying until the new page arrives, so they cannot pass on the old one.
`waitUntilReady()` comes last to catch what the checks miss: the page is there but still filling in (a spinner, data
being fetched). Calling `waitUntilReady()` first adds nothing, because right after a click it may pass on the old page.

**Use it** after any action that should land on that page, in the step that knows where it goes:

```java
// sign in, then the home page
pages.login().signIn(user, password);
pages.home().verifyDisplayed();

// log out, then the login page
CommonActions.logout(home);
pages.login().verifyDisplayed();
```

`WindowNavigator.switchToWindow(...)` calls it for you on every window it opens.

When you write a new page object, override it: the page's title, one element only that page has, then
`shared().waitUntilReady()`.

## 4. `grid().waitUntilLoaded()`

A page can be ready while its grid is still loading its rows. `GridLibrary.waitUntilLoaded()` waits (each up to
`ui.waits.assertionMs`) until:

1. the grid (`.ag-root-wrapper`) is visible, and only one grid matches (else it asks you to pick one, see
   [multiple-grids.md](multiple-grids.md)),
2. its header is visible,
3. its loading overlay is gone,
4. a row, or the "no rows" message, is shown.

**Use it** after the page is verified and before reading the grid:

```java
PricePage price = windows.switchToWindow(Window.PRICE_BOOKING);   // page verified
GridLibrary grid = price.grid().waitUntilLoaded();                // grid loaded
List<String> values = grid.columnValues("Header 1");
```

Grid steps do the same: `Then Verify grid is loaded`.

**After a search or filter that reloads the grid**, `waitUntilLoaded()` alone can pass on the old rows, because they
are still shown until the reload starts. Wait for the value you expect instead: `rows(match)`, `contains(...)` and
`cell(...)` keep looking until it is shown.

```java
price.applySearchs(bookings, days);
grid.rows(Map.of("Header 1", "Value A"));   // waits until a row shows Value A, not just any row
```

## Putting it together

```java
// 1. open the window: the navigator catches the new Page, waits for its load state, runs PricePage.verifyDisplayed()
PricePage price = windows.switchToWindow(Window.PRICE_BOOKING);

// 2. wait for its grid before reading it
GridLibrary grid = price.grid().waitUntilLoaded();

// 3. after an action that reloads the grid, wait for the expected value
price.applySearchs(List.of("Item A"), List.of("Item B"));
grid.contains("Header 1", "Value A");

// 4. after an action that changes page, verify the next page
CommonActions.logout(pages.home());
pages.login().verifyDisplayed();
```

## Known places to revisit

These call `page.waitForLoadState()` right after a click in the same tab, the pattern section 1 warns about:

| Where | What it does | Better wait |
|---|---|---|
| `LoginPage.signIn` | click Sign in, then `waitForLoadState()` | none needed: the caller runs `pages.home().verifyDisplayed()` |
| `HomePage.clickAndWait` (`selectRole`, `selectByName`) | click, then `waitForLoadState()` | `selectRole` already waits for the role button after it; `selectByName` should wait for something the next view shows |
| `CustomersPage.clickAndWait` (`search`, `addCustomer`, paging) | click, then `waitForLoadState()` | wait for the result: the expected row or the new page number |
