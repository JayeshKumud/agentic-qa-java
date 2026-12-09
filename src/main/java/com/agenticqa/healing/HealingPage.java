package com.agenticqa.healing;

import com.agenticqa.Config;
import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Page;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.Set;

/**
 * A {@link Page} whose locator() and getBy*() heal: {@code this.page = HealingPage.of(page, healer, this)}.
 * Locators are named after their field or method; may-be-missing elements go on {@link #plain(Page)}.
 */
public final class HealingPage {

    /** Page methods that find elements. */
    private static final Set<String> FINDERS = Set.of("locator", "getByRole", "getByText", "getByLabel",
            "getByPlaceholder", "getByAltText", "getByTitle", "getByTestId");

    private HealingPage() {}

    /** A page whose locators heal; {@code owner} is the first part of each element's key. */
    public static Page of(Page page, Healer healer, String owner) {
        return create(page, healer, owner, null);
    }

    /** A page whose locators heal, for a page object ({@code this}): locators in its fields are named after them. */
    public static Page of(Page page, Healer healer, Object pageObject) {
        return create(page, healer, pageObject.getClass().getSimpleName(), pageObject);
    }

    private static Page create(Page page, Healer healer, String owner, Object pageObject) {
        Page window = plain(page);
        return (Page) Proxy.newProxyInstance(HealingPage.class.getClassLoader(), new Class<?>[] {Page.class},
                new Handler(window, healer, owner, pageObject));
    }

    /** The plain Playwright page inside a healing one; its locators never heal. */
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
        private final Object pageObject;

        Handler(Page window, Healer healer, String owner, Object pageObject) {
            this.window = window;
            this.healer = healer;
            this.owner = owner;
            this.pageObject = pageObject;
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
                    && Config.isHealingEnabled()) {
                return HealingLocator.wrap(locator, window, healer, owner, pageObject, CallSite.find());
            }
            return result;
        }
    }
}
