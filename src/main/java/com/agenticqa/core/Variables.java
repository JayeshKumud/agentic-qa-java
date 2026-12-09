package com.agenticqa.core;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Named values of one scenario, used as {@code ${name}} by later steps; {@code {unique}} becomes one random token
 * per scenario. Pico creates one per scenario.
 */
public class Variables {

    /** Placeholder replaced by the scenario's random token. */
    public static final String UNIQUE = "{unique}";

    private static final Pattern REFERENCE = Pattern.compile("\\$\\{([A-Za-z0-9_.-]+)}");

    private final Map<String, String> values = new LinkedHashMap<>();
    private String token;

    /** Stores a value; the name may hold letters, digits and _ . - only. */
    public synchronized void put(String name, String value) {
        if (!name.matches("[A-Za-z0-9_.-]+")) {
            throw new IllegalArgumentException("Variable names may only contain letters, digits, _ . and -: " + name);
        }
        values.put(name, value);
    }

    /** Reads a value; fails if nothing was saved under that name. */
    public synchronized String get(String name) {
        String value = values.get(name);
        if (value == null) {
            throw new IllegalStateException("Unknown variable ${" + name + "}. Saved so far: " + values.keySet()
                    + ". Save one first, for example: I save the \"x\" response field \"id\" as \"" + name + "\"");
        }
        return value;
    }

    /** Reads a value, or null if nothing was saved under that name. */
    public synchronized String find(String name) {
        return values.get(name);
    }

    /** The scenario's 8-character token, created on first use. */
    public synchronized String token() {
        if (token == null) token = UniqueData.token();
        return token;
    }

    /** Replaces {@code {unique}} and every {@code ${name}} in a text; fails on an unknown variable. */
    public synchronized String resolve(String text) {
        if (text == null) return null;
        String result = text.contains(UNIQUE) ? text.replace(UNIQUE, token()) : text;
        Matcher matcher = REFERENCE.matcher(result);
        StringBuilder out = new StringBuilder();
        while (matcher.find()) matcher.appendReplacement(out, Matcher.quoteReplacement(get(matcher.group(1))));
        matcher.appendTail(out);
        return out.toString();
    }
}
