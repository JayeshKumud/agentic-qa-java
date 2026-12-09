# Windows: which function to use

A scenario often has several browser windows (tabs) open: Home, Price Booking, Customer Window, a report popup.
[`WindowNavigator`](../src/main/java/com/agenticqa/pages/shared/WindowNavigator.java), injected into step classes by
PicoContainer, knows which one the scenario is **on**: the **current window**. Every grid step, the screenshots and
`windows.current()` use that window.

| Function | In one line | Opens a window? | Changes the current window? | Returns |
|---|---|---|---|---|
| `current()` | **Which window am I on** | no | no | the page object |
| `switchToWindow(Window.X)` | **Go to an app window by name, opening it if needed** | if it is not open | yes | the page object |
| `open(action, title)` | **Open a window with your own action and go to it** | your action does | yes | the browser page |
| `switchTo(title)` | **Go to a window that is already open, by title** | never | yes | the browser page |
| `window(title)` | **Find an open window by title, without going to it** | never | no | the browser page |
| `makeCurrent(page)` | **Make this page object's window current**, no checks | never | yes | the page object |

```
Is the window one of the app's (in Window.java)?
├── yes ─────────────────────────────────────────────► switchToWindow(Window.X)     (opens it if needed)
└── no
    ├── I open it myself (a click, a navigate) ─────► open(() -> ..., "Title")
    └── it is already open (the app opened it)
        ├── and I want to work in it ───────────────► switchTo("Title")
        └── I only want to look at it ──────────────► window("Title")
```

In a feature you need none of them: `When I open the Price Booking window` and `When I switch to the "Price
Booking" window` call `switchToWindow`. They are for your own steps and page objects.

## `open(action, title)`

```java
Page report = windows.open(() -> pages.home().window().getByRole(AriaRole.LINK,
        new Page.GetByRoleOptions().setName("Report")).click(), "Report");
windows.current().grid().waitUntilLoaded();     // the Report window's grid
```

Runs the action, then finds the window it opened: a new tab, else an open window with that title (reused), else the
current tab once it shows that title (replaced in place). It checks the title, waits until the window is ready
(`SharedElements.waitUntilReady()`) and makes it current. With `title` null any new tab is accepted. An overload
takes a third argument that checks the current window first: `open(action, "Report", () -> price.verifyDisplayed())`.

## Which page object a window gets

- a window of [`Window.java`](../src/main/java/com/agenticqa/pages/Window.java) (by title): its own page object, kept
  in the session, so `pages.price()` and `switchToWindow(Window.PRICE_BOOKING)` find it later;
- the scenario's first window: the home page;
- any other: a [`GenericPage`](../src/main/java/com/agenticqa/pages/shared/GenericPage.java), which has what every page has
  (`grid()`, `shared()`, the dropdown, `verifyDisplayed()`).

## Tests

[`WindowNavigatorTest`](../src/test/java/com/agenticqa/pages/shared/WindowNavigatorTest.java): popups, a reused window, a
page replaced in the same tab, and the failure messages, on pages made with `setContent`.
