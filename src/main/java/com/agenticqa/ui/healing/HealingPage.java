package com.agenticqa.ui.healing;

import com.agenticqa.config.Settings;
import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Page;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.Set;

/**
 * A {@link Page} whose {@code locator()} and {@code getBy*()} heal, and everything chained on them, so a page object
 * writes its locators in Java with Playwright's own methods, without a locator file:
 * <pre>
 * private final Page page;        // HealingPage.of(window, healer, "CustomersPage")
 *
 * public Locator searchInput() {
 *     return page.locator("#search-input");
 * }
 * </pre>
 * Every other method ({@code navigate}, {@code waitForLoadState}, {@code keyboard}, ...) is the window's own.
 * When healing is off ({@code healing.enabled=false}) the locators are plain. Frame locators are not healed.
 * <p>
 * Elements that may rightly be missing (an empty-result message, result rows) go on the plain page
 * ({@link #plain(Page)}), which never heals.
 */
public final class HealingPage {

    /** Page methods that find elements. */
    private static final Set<String> FINDERS = Set.of("locator", "getByRole", "getByText", "getByLabel",
            "getByPlaceholder", "getByAltText", "getByTitle", "getByTestId");

    private HealingPage() {}

    /**
     * A page whose locators heal.
     *
     * @param page   the window (a plain or healing page)
     * @param healer the scenario's healer
     * @param owner  the page object's class name, the first part of each element's key
     * @return the healing page
     */
    public static Page of(Page page, Healer healer, String owner) {
        Page window = plain(page);
        return (Page) Proxy.newProxyInstance(HealingPage.class.getClassLoader(), new Class<?>[] {Page.class},
                new Handler(window, healer, owner));
    }

    /**
     * The Playwright page a healing page wraps; its locators never heal. A plain page is returned as it is.
     *
     * @param page a healing or plain page
     * @return the plain page
     */
    public static Page plain(Page page) {
        if (page != null && Proxy.isProxyClass(page.getClass())
                && Proxy.getInvocationHandler(page) instanceof Handler handler) {
            return handler.window;
        }
        return page;
    }

    /** Runs the calls of one healing page. */
    private static final class Handler implements InvocationHandler {
        private final Page window;
        private final Healer healer;
        private final String owner;

        Handler(Page window, Healer healer, String owner) {
            this.window = window;
            this.healer = healer;
            this.owner = owner;
        }

        @Override
        public Object invoke(Object proxy, Method method, Object[] args) throws Throwable {
            if (method.getDeclaringClass() == Object.class) {
                if (method.getName().equals("equals")) return proxy == args[0];
                if (method.getName().equals("hashCode")) return System.identityHashCode(proxy);
                return "HealingPage(" + owner + ", " + window + ")";
            }
            Object result = HealingLocator.invoke(method, window, HealingLocator.plainArguments(args));
            if (FINDERS.contains(method.getName()) && result instanceof Locator locator
                    && Settings.isHealingEnabled()) {
                return HealingLocator.wrap(locator, window, healer, owner, CallSite.find());
            }
            return result;
        }
    }
}
