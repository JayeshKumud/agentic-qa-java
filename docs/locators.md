# Locators in page objects

A page object writes its locators in Java, with Playwright's own methods, one field per element (as the TypeScript
framework's `readonly` fields), and a method for a locator that takes a value. It uses no
locator file. The locators heal themselves ([healing.md](healing.md)), because the page object finds them on a
**self-healing page** ([`HealingPage`](../src/main/java/com/agenticqa/healing/HealingPage.java)):

```java
public class CustomersPage implements PageComponent {

    private final Page page;        // its locators heal
    private final Page plainPage;   // the same window: its locators never heal
    private final Healer healer;

    /** The search box. */
    public final Locator searchInput;
    /** The Search button. */
    public final Locator searchButton;
    /** The result rows; may be none. */
    public final Locator rows;

    public CustomersPage(Page page, Healer healer) {
        this.page = HealingPage.of(page, healer, this);
        this.plainPage = HealingPage.plain(page);
        this.healer = healer;
        this.searchInput = this.page.locator("#search-input");
        this.searchButton = this.page.getByRole(AriaRole.BUTTON, new Page.GetByRoleOptions().setName("Search"));
        this.rows = this.plainPage.locator("#customers-table tr.customer-row");
    }

    @Override public Page window()   { return plainPage; }
    @Override public Healer healer() { return healer; }

    public CustomersPage search(String text) {
        searchInput.fill(text);
        searchButton.click();
        page.waitForLoadState();
        return this;
    }
}
```

Three things to know about the fields:

- **Set them in the constructor, after `this.page`.** A field initializer (`public final Locator searchInput =
  page.locator(...)`) runs before the constructor body, while `page` is still null.
- **Write `this.page`, not `page`, in the constructor.** There `page` is the constructor's parameter, the plain
  window, so its locators would never heal.
- **Pass `this` to `HealingPage.of`.** The page object then names each locator after its field (`searchInput` is
  "search input") and its class is the first part of each key.

Creating a locator looks nothing up, so a field is as fresh as a method: each action finds the element on the page
as it is at that moment.

When the app changes an id, you fix it in the page object's constructor (or locator method). After a heal, the log names the line
to fix: `[HEAL] HEALED search input: '#search-input' -> '#customer-search' ... - update CustomersPage.java:72`.
(The real [`CustomersPage`](../src/main/java/com/agenticqa/pages/sample/CustomersPage.java) finds every element by id, because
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
| **Name** in logs and reports | the field's name in words: `searchInput` is "search input", `addCustomerButton` "add customer button"; for a locator method, the method's name. A locator made in a constructor but kept in no field, or in a lambda, is named by its selector. |
| **Where to fix** | the page object's line that created the locator (`CustomersPage.java:72`), in the heal log and in `heals.jsonl` (`file`). |

A value instead of a placeholder: a locator method with a parameter. Each value has its own key, so a healed
lookup never returns another role's element:

```java
public Locator roleLogin(String role) {
    return page.locator("button.button.button-large.button-ghost.role_login_" + role);
}
```

An element inside another one (a cell in a row): `row.locator(".col-name")`.

## Assertions

Playwright's `assertThat(locator)` accepts only Playwright's own locator class. For page objects' locators, use
[`HealingAssertions`](../src/main/java/com/agenticqa/healing/HealingAssertions.java). It finds the element
first, healing it if needed:

```java
import static com.agenticqa.healing.HealingAssertions.assertThat;

assertThat(pages.customers().pageIndicator()).hasText("Page 1 of 2");
assertThat(pages.customers().rows()).hasCount(0);     // a plainPage locator: never healed
```

`CommonActions.assertVisible(locator, what)` and `CommonActions.assertTitle(page, title)` take either kind.
Elements you check for absence (`hasCount(0)`, `isHidden()`) belong on `plainPage`.

To get the plain Playwright locator, for code that needs Playwright's own class: `HealingLocator.plain(locator)`
(never heals) or `HealingLocator.resolved(locator)` (heals first).

## A step that names an element

`locatorNamed(name)` returns a page object's locator by its name: a public method without parameters that
returns a `Locator`, or a `Locator` field. The step `I use the grid in "firstGrid"` uses it. An unknown name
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

1. Create the page object: it implements `PageComponent` and has a public `(Page page, Healer healer)` constructor
   as above, one method per element, and a `verifyDisplayed()` that ends with `shared().waitUntilReady()`
   ([page-components.md](page-components.md#waiting-until-a-page-is-ready)).
2. Add a method for it to `Pages` (`public XxxPage xxx() { return get(XxxPage.class); }`) and call `pages.xxx()` in
   the steps.

[`HealingPageTest`](../src/test/java/com/agenticqa/healing/HealingPageTest.java) shows a page object healing a renamed id
without the application.
