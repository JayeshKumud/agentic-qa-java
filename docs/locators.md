# Locators in page objects

A page object writes its locators in Java, with Playwright's own methods, one method per element. It uses no
locator file. The locators heal themselves ([healing.md](healing.md)), because the page object finds them on a
**self-healing page** ([`HealingPage`](../src/main/java/com/agenticqa/ui/healing/HealingPage.java)):

```java
public class CustomersPage implements PageComponents {

    private final Page page;        // its locators heal
    private final Page plainPage;   // the same window: its locators never heal
    private final Healer healer;

    public CustomersPage(Page page, Healer healer) {
        this.page = HealingPage.of(page, healer, "CustomersPage");
        this.plainPage = HealingPage.plain(page);
        this.healer = healer;
    }

    public Locator searchInput()       { return page.locator("#search-input"); }
    public Locator searchButton()      { return page.getByRole(AriaRole.BUTTON, new Page.GetByRoleOptions().setName("Search")); }
    public Locator rows()              { return plainPage.locator("#customers-table tr.customer-row"); }   // may be none

    @Override public Page window()   { return plainPage; }
    @Override public Healer healer() { return healer; }

    public CustomersPage search(String text) {
        searchInput().fill(text);
        searchButton().click();
        page.waitForLoadState();
        return this;
    }
}
```

When the app changes an id, you fix it in the page object's locator method. After a heal, the log names the line
to fix: `[HEAL] HEALED search input: '#search-input' -> '#customer-search' ... - update CustomersPage.java:72`.
(The real [`CustomersPage`](../src/main/java/com/agenticqa/ui/CustomersPage.java) finds every element by id, because
the self-healing scenarios rename ids.)

## `page` or `plainPage`

| Use | For | Why |
|---|---|---|
| `page` | elements that must be there: inputs, buttons, links, headings | if the selector stops matching, the healer finds the element that looks like the one it saw last time |
| `plainPage` | elements that may rightly be missing: result rows, an empty-result or error message, a banner that comes and goes, a list that is only there while open | their absence must not start a search for a look-alike |

Even on `page`, calls that may rightly find nothing never start a heal: `count()`, `isVisible()`, `isHidden()`,
`all()`, `allInnerTexts()`, `allTextContents()`, `evaluateAll()`, and `waitFor` with state HIDDEN or DETACHED.

## What heals

Everything on `page` that finds elements: `locator()`, `getByRole()`, `getByText()`, `getByLabel()`,
`getByPlaceholder()`, `getByAltText()`, `getByTitle()`, `getByTestId()`, and everything chained on them
(`.locator()`, `.getBy*()`, `.filter()`, `.first()`, `.nth()`, `.and()`, `.or()`). Each chained call is its own
element. Nothing is looked up when the locator is created. Each action (`click`, `fill`, `waitFor`, `innerText`,
...) finds the element first, so healing always works on the page as it is at that moment. Frame locators are not
healed. When healing is off (`healing.enabled=false`), the locators are plain Playwright locators.

| | |
|---|---|
| **Key** (names the fingerprint in `healing/fingerprints.<env>.json`) | `<page class> > <selector>`, for example `CustomersPage > #search-input`. Changing the selector starts a new baseline for that element. |
| **Name** in logs and reports | the locator method's name in words: `searchInput()` is "search input", `addCustomerButton()` "add customer button". A locator created in a constructor or a lambda is named by its selector. |
| **Where to fix** | the page object's line that created the locator (`CustomersPage.java:72`), in the heal log and in `heals.jsonl` (`file`). |

A value instead of a placeholder: a parameter of the locator method. Each value has its own key, so a healed
lookup never returns another role's element:

```java
public Locator roleLogin(String role) {
    return page.locator("button.button.button-large.button-ghost.role_login_" + role);
}
```

An element inside another one (a cell in a row): `row.locator(".col-name")`.

## Assertions

Playwright's `assertThat(locator)` accepts only Playwright's own locator class. For page objects' locators, use
[`HealingAssertions`](../src/main/java/com/agenticqa/ui/healing/HealingAssertions.java). It finds the element
first, healing it if needed:

```java
import static com.agenticqa.ui.healing.HealingAssertions.assertThat;

assertThat(pages.customers().pageIndicator()).hasText("Page 1 of 2");
assertThat(pages.customers().rows()).hasCount(0);     // a plainPage locator: never healed
```

`CommonActions.assertVisible(locator, what)` and `CommonActions.assertTitle(page, title)` take either kind.
Elements you check for absence (`hasCount(0)`, `isHidden()`) belong on `plainPage`.

To get the plain Playwright locator, for code that needs Playwright's own class: `HealingLocator.plain(locator)`
(never heals) or `HealingLocator.resolved(locator)` (heals first).

## A step that names an element

`locatorNamed(name)` returns a page object's locator by its name: a public method without parameters that
returns a `Locator`, or a `Locator` field. The step `I use the grid in "bookingsGrid"` uses it. An unknown name
fails with the page's locator names.

## Locator files (grids)

[`locators/grid.json`](../src/main/resources/locators/grid.json) remains: [`GridLibrary`](../src/main/java/com/agenticqa/ui/GridLibrary.java)
builds its row and cell lookups from it, so another kind of grid needs only a new file. A page object may still use a
file of its own through [`PageElements`](../src/main/java/com/agenticqa/ui/PageElements.java)
(`new PageElements(page, healer, "<name>").get("searchInput")`, reading `locators/<name>.json`), in the format:

```json
{
  "_comment": "Keys starting with _ are ignored.",
  "searchInput": { "selector": "#search-input", "description": "search input" },
  "rows":        { "selector": "#customers-table tr.customer-row", "heal": false }
}
```

`heal` (default `true`) makes it a self-healing locator, `description` (default: the name) names it in logs, and
`get("name", "PLACEHOLDER", value)` replaces a placeholder in the selector. Keys are `<file>.<name>`.

## Adding a page

1. Create the page object: it implements `PageComponents` and has a public `(Page page, Healer healer)` constructor
   as above, one method per element, and a `verifyDisplayed()` that ends with `shared().waitUntilReady()`
   ([page-components.md](page-components.md#waiting-until-a-page-is-ready)).
2. Add a method for it to `Pages` (`public XxxPage xxx() { return get(XxxPage.class); }`) and call `pages.xxx()` in
   the steps.

[`HealingPageTest`](../src/test/java/com/agenticqa/ui/HealingPageTest.java) shows a page object healing a renamed id
without the application.
