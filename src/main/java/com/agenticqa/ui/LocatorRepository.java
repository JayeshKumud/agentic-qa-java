package com.agenticqa.ui;

import com.agenticqa.pages.shared.SharedElements;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.Collections;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Locators read from JSON files, {@code src/main/resources/locators/NAME.json}, for example
 * {@code locators/grid.json}. Page objects write their locators in Java ({@link com.agenticqa.healing.HealingPage});
 * locator files are for the grid ({@link GridLibrary}) and for any page object that prefers one
 * ({@link PageElements}).
 * <p>
 * Each entry maps a name to a selector, either short ({@code "searchInput": "#search-input"}) or as an object:
 * <pre>
 * "searchInput": { "selector": "#search-input", "description": "search input" },
 * "rows":        { "selector": "#customers-table tr.customer-row", "heal": false }
 * </pre>
 * {@code heal} (default true) makes the element a self-healing locator; {@code description} (default: the name)
 * is used in logs and heal reports. Keys starting with {@code _} are ignored, so a file can hold a
 * {@code "_comment"}. A file is read once per JVM and the result is shared by all threads (read-only).
 * <p>
 * If there is a {@code locators/common.json}, every file finds its locators by name as if they were in its own
 * file (optional; the shared elements are in {@link SharedElements}).
 */
public final class LocatorRepository {

    /** Classpath folder of the locator files. */
    public static final String FOLDER = "locators/";

    /**
     * Name of the file with the locators every page shares, locators/common.json (for example a help button).
     * {@link #get} looks there when a page's own file has no locator with the name.
     */
    public static final String COMMON = "common";

    private static final ObjectMapper MAPPER = new ObjectMapper();
    private static final Map<String, Map<String, Definition>> PAGES = new ConcurrentHashMap<>();

    /** Utility class, not instantiable. */
    private LocatorRepository() {}

    /**
     * One locator of a page.
     *
     * @param key         stable unique key, PAGE.NAME (for example customers.searchInput); it names the
     *                    element's fingerprint for self-healing
     * @param selector    the Playwright selector
     * @param description readable name for logs and reports
     * @param heal        true if the element should heal itself when the selector stops matching
     */
    public record Definition(String key, String selector, String description, boolean heal) {}

    /**
     * The locators of a page.
     *
     * @param page the page name, the file name without .json
     * @return name to definition, in file order (unmodifiable)
     * @throws IllegalArgumentException if the file is missing or an entry is malformed
     */
    public static Map<String, Definition> page(String page) {
        return PAGES.computeIfAbsent(page, LocatorRepository::load);
    }

    /**
     * One locator of a page: from the page's own file, or else from {@value #COMMON}.json, the locators every
     * page shares. A shared locator keeps the key common.NAME, so all pages use one healing fingerprint for it.
     *
     * @param page the page name
     * @param name the locator name
     * @return the definition
     * @throws IllegalArgumentException if neither file has a locator with that name (the message lists the names)
     */
    public static Definition get(String page, String name) {
        Definition definition = page(page).get(name);
        if (definition == null && !COMMON.equals(page)) definition = common().get(name);
        if (definition == null) {
            throw new IllegalArgumentException("No locator '" + name + "' in " + FOLDER + page + ".json or "
                    + FOLDER + COMMON + ".json. Locators: " + page(page).keySet() + ", common: "
                    + common().keySet());
        }
        return definition;
    }

    /** The shared locators of {@value #COMMON}.json, or none if there is no such file (it is optional). */
    private static Map<String, Definition> common() {
        if (LocatorRepository.class.getClassLoader().getResource(FOLDER + COMMON + ".json") == null) return Map.of();
        return page(COMMON);
    }

    private static Map<String, Definition> load(String page) {
        String resource = FOLDER + page + ".json";
        JsonNode root;
        try (InputStream in = LocatorRepository.class.getClassLoader().getResourceAsStream(resource)) {
            if (in == null) {
                throw new IllegalArgumentException("Locator file not found on the classpath: " + resource
                        + " (expected under src/main/resources/" + FOLDER + ")");
            }
            root = MAPPER.readTree(in);
        } catch (IOException e) {
            throw new UncheckedIOException("Cannot read locator file " + resource, e);
        }
        if (root == null || !root.isObject()) throw new IllegalArgumentException(resource + " must hold a JSON object");

        Map<String, Definition> result = new LinkedHashMap<>();
        Iterator<Map.Entry<String, JsonNode>> entries = root.fields();
        while (entries.hasNext()) {
            Map.Entry<String, JsonNode> entry = entries.next();
            String name = entry.getKey();
            if (name.startsWith("_")) continue;
            result.put(name, definition(resource, page + "." + name, name, entry.getValue()));
        }
        return Collections.unmodifiableMap(result);
    }

    private static Definition definition(String resource, String key, String name, JsonNode value) {
        if (value.isTextual() && !value.asText().isBlank()) return new Definition(key, value.asText(), name, true);
        JsonNode selector = value.path("selector");
        if (!value.isObject() || !selector.isTextual() || selector.asText().isBlank()) {
            throw new IllegalArgumentException(resource + ": locator '" + name + "' needs a selector, either "
                    + "\"" + name + "\": \"#id\" or \"" + name + "\": { \"selector\": \"#id\" }");
        }
        String description = value.path("description").asText(name);
        return new Definition(key, selector.asText(), description, value.path("heal").asBoolean(true));
    }
}
