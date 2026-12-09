package com.agenticqa.healing;

import java.util.Locale;

/** Where a page object created a locator: its file and line (what to fix after a heal) and its method name. */
record CallSite(String file, String method) {

    private static final String HEALING_PACKAGE = CallSite.class.getPackageName() + ".";

    /** The first stack frame outside the healing code, proxies and reflection; "a page object" if none. */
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
     * True for the framework's own healing classes; a test's class in this package (target/test-classes) is a caller.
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
     * The element's readable name: its method in words ({@code searchInput} is "search input"), or the selector
     * for a constructor or lambda (renamed after its field later).
     */
    String description(String selector) {
        if (method == null || method.startsWith("<") || method.startsWith("lambda$")) return selector;
        return words(method);
    }

    /** A Java name in words: "addCustomerButton" is "add customer button". */
    static String words(String name) {
        return name.replaceAll("([a-z0-9])([A-Z])", "$1 $2").toLowerCase(Locale.ROOT);
    }
}
