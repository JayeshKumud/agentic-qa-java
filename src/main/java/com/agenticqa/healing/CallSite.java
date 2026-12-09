package com.agenticqa.healing;

import java.util.Locale;

/**
 * The page object line that created a locator, found on the call stack: where to fix it after a heal
 * ({@code CustomersPage.java:58}), and the method it is in, which names the element in reports.
 *
 * @param file   the source file and line, for example {@code CustomersPage.java:58}
 * @param method the method that created the locator, for example {@code searchInput}
 */
record CallSite(String file, String method) {

    private static final String HEALING_PACKAGE = CallSite.class.getPackageName() + ".";

    /**
     * The first frame outside the healing code, Java's proxies and reflection.
     *
     * @return the page object's line, or "a page object" if none is found
     */
    static CallSite find() {
        return StackWalker.getInstance(StackWalker.Option.RETAIN_CLASS_REFERENCE).walk(frames -> frames
                .filter(f -> !isHealingCode(f.getDeclaringClass())
                        && !f.getClassName().startsWith("jdk.")
                        && !f.getClassName().startsWith("java.")
                        && !f.getClassName().startsWith("com.sun.proxy")
                        && !f.getClassName().contains("$Proxy"))
                .findFirst()
                .map(f -> new CallSite(f.getFileName() + ":" + f.getLineNumber(), f.getMethodName()))
                .orElse(new CallSite("a page object", null)));
    }

    /**
     * True for the framework's healing classes: in this package and loaded from the same place as this class
     * (target/classes or the framework's jar). A page object in the same package but elsewhere, such as a test's
     * (target/test-classes), is a caller.
     */
    private static boolean isHealingCode(Class<?> type) {
        return type.getName().startsWith(HEALING_PACKAGE) && sameOrigin(type, CallSite.class);
    }

    private static boolean sameOrigin(Class<?> a, Class<?> b) {
        var sourceA = a.getProtectionDomain().getCodeSource();
        var sourceB = b.getProtectionDomain().getCodeSource();
        return sourceA == null || sourceB == null || sourceA.getLocation().equals(sourceB.getLocation());
    }

    /**
     * The element's readable name: the locator method's name in words ({@code searchInput} is "search input",
     * {@code addCustomerButton} "add customer button"). A locator created in a constructor or a lambda is named
     * by its selector here; one kept in a page object's field is then named after the field
     * ({@link HealingPage#of(com.microsoft.playwright.Page, Healer, Object)}).
     *
     * @param selector the locator's selector
     * @return the readable name
     */
    String description(String selector) {
        if (method == null || method.startsWith("<") || method.startsWith("lambda$")) return selector;
        return words(method);
    }

    /**
     * A Java name in words: "addCustomerButton" is "add customer button".
     *
     * @param name a method or field name
     * @return its words, lower case
     */
    static String words(String name) {
        return name.replaceAll("([a-z0-9])([A-Z])", "$1 $2").toLowerCase(Locale.ROOT);
    }
}
