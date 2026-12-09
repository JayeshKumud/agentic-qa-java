package com.agenticqa.healing;

import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.options.WaitForSelectorState;

import java.lang.reflect.Field;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.lang.reflect.Proxy;
import java.util.Set;

/**
 * A {@link Locator} of a {@link HealingPage} that heals: each action first finds its element through the
 * {@link Healer}. Calls that may find nothing (count, isVisible, all, waitFor hidden) never start a heal.
 */
public final class HealingLocator {

    /** Calls that may rightly find nothing: they never start a heal. */
    private static final Set<String> CHECKS = Set.of("count", "isVisible", "isHidden", "all", "elementHandles",
            "allInnerTexts", "allTextContents", "evaluateAll");

    /** Calls that do not need the element: they run on the locator as it is. */
    private static final Set<String> PASS_THROUGH = Set.of("page", "toString", "frameLocator", "contentFrame");

    private HealingLocator() {}

    /** Wraps a page object's locator so that it heals. */
    static Locator wrap(Locator original, Page page, Healer healer, String owner, Object pageObject,
                        CallSite origin) {
        String selector = selectorOf(original);
        ElementDefinition element = new ElementDefinition(owner + " > " + selector, origin.description(selector),
                selector, origin.file(), original);
        boolean inConstructor = "<init>".equals(origin.method());
        return (Locator) Proxy.newProxyInstance(HealingLocator.class.getClassLoader(), new Class<?>[] {Locator.class},
                new Handler(element, page, healer, owner, inConstructor ? pageObject : null));
    }

    /** The plain Playwright locator inside a healing one (a plain one is returned as is). */
    public static Locator plain(Locator locator) {
        Handler handler = handlerOf(locator);
        return handler == null ? locator : handler.element.locator();
    }

    /** Finds the element now (healing if needed) and returns the plain locator that found it. */
    public static Locator resolved(Locator locator) {
        Handler handler = handlerOf(locator);
        return handler == null ? locator : handler.healer.resolve(handler.page, handler.element(locator), true);
    }

    /** The element definition of a healing locator, or null for a plain one. */
    public static ElementDefinition definitionOf(Locator locator) {
        Handler handler = handlerOf(locator);
        return handler == null ? null : handler.element(locator);
    }

    private static Handler handlerOf(Locator locator) {
        if (locator != null && Proxy.isProxyClass(locator.getClass())
                && Proxy.getInvocationHandler(locator) instanceof Handler handler) {
            return handler;
        }
        return null;
    }

    /** Whether a call may heal: actions and waits for an element do; counts and waits for its absence do not. */
    private static boolean mayHeal(String method, Object[] args) {
        if (CHECKS.contains(method)) return false;
        if (method.equals("waitFor") && args != null && args.length == 1 && args[0] instanceof Locator.WaitForOptions o) {
            return o.state != WaitForSelectorState.HIDDEN && o.state != WaitForSelectorState.DETACHED;
        }
        return true;
    }

    /** The selector inside a Playwright locator, which {@code page.locator(selector)} finds again. */
    static String selectorOf(Locator locator) {
        String text = String.valueOf(locator);
        return text.startsWith("Locator@") ? text.substring("Locator@".length()) : text;
    }

    /** The arguments with healing locators unwrapped, inside option objects too, for Playwright. */
    static Object[] plainArguments(Object[] args) {
        if (args == null) return null;
        Object[] plain = args.clone();
        for (int i = 0; i < plain.length; i++) plain[i] = plainArgument(plain[i]);
        return plain;
    }

    /** A Playwright argument with its healing locators unwrapped (also inside options objects). */
    private static Object plainArgument(Object arg) {
        if (arg instanceof Locator locator) return plain(locator);
        if (arg == null || !arg.getClass().getName().startsWith("com.microsoft.playwright.")) return arg;
        try {
            boolean wraps = false;
            for (Field field : arg.getClass().getFields()) {
                if (isLocatorField(field) && handlerOf((Locator) field.get(arg)) != null) wraps = true;
            }
            if (!wraps) return arg;
            Object copy = arg.getClass().getConstructor().newInstance();
            for (Field field : arg.getClass().getFields()) {
                if (Modifier.isStatic(field.getModifiers()) || Modifier.isFinal(field.getModifiers())) continue;
                Object value = field.get(arg);
                field.set(copy, isLocatorField(field) ? plain((Locator) value) : value);
            }
            return copy;
        } catch (ReflectiveOperationException e) {
            return arg;
        }
    }

    private static boolean isLocatorField(Field field) {
        return Locator.class.isAssignableFrom(field.getType()) && !Modifier.isStatic(field.getModifiers());
    }

    /** Runs a call on a target, throwing what Playwright threw. */
    static Object invoke(Method method, Object target, Object[] args) throws Throwable {
        try {
            return method.invoke(target, args);
        } catch (InvocationTargetException e) {
            throw e.getCause();
        }
    }

    /** The name of the page object's field that holds this locator, or null. */
    static String fieldHolding(Object pageObject, Locator locator) {
        for (Class<?> type = pageObject.getClass(); type != null && type != Object.class; type = type.getSuperclass()) {
            for (Field field : type.getDeclaredFields()) {
                if (!isLocatorField(field)) continue;
                try {
                    field.setAccessible(true);
                    if (field.get(pageObject) == locator) return field.getName();
                } catch (ReflectiveOperationException | RuntimeException inaccessible) {
                    // not readable: not this one
                }
            }
        }
        return null;
    }

    /** Runs the calls of one healing locator. */
    private static final class Handler implements InvocationHandler {
        private volatile ElementDefinition element;
        private final Page page;
        private final Healer healer;
        private final String owner;
        /** The page object whose constructor made this locator, until it is named after its field. */
        private volatile Object unnamedIn;

        Handler(ElementDefinition element, Page page, Healer healer, String owner, Object unnamedIn) {
            this.element = element;
            this.page = page;
            this.healer = healer;
            this.owner = owner;
            this.unnamedIn = unnamedIn;
        }

        /** The element; a constructor-made locator is first renamed after its field, once that field is set. */
        ElementDefinition element(Object proxy) {
            Object pageObject = unnamedIn;
            if (pageObject != null) {
                String field = fieldHolding(pageObject, (Locator) proxy);
                if (field != null) {
                    ElementDefinition e = element;
                    element = new ElementDefinition(e.key(), CallSite.words(field), e.selector(), e.file(),
                            e.locator());
                    unnamedIn = null;
                }
            }
            return element;
        }

        @Override
        public Object invoke(Object proxy, Method method, Object[] args) throws Throwable {
            String name = method.getName();
            if (method.getDeclaringClass() == Object.class) {
                if (name.equals("equals")) return proxy == args[0];
                if (name.equals("hashCode")) return System.identityHashCode(proxy);
                return "Healing" + element.locator();   // toString
            }
            Object[] plainArgs = plainArguments(args);
            if (Locator.class.equals(method.getReturnType())) {
                Locator child = (Locator) HealingLocator.invoke(method, element.locator(), plainArgs);
                return wrap(child, page, healer, owner, null, CallSite.find());
            }
            if (PASS_THROUGH.contains(name)) return HealingLocator.invoke(method, element.locator(), plainArgs);
            Locator found = healer.resolve(page, element(proxy), mayHeal(name, args));
            return HealingLocator.invoke(method, found, plainArgs);
        }
    }
}
