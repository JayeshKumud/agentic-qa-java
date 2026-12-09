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
 * Locators from JSON files (locators/NAME.json), used by the grid and {@link PageElements}. An entry is a selector or
 * {@code {"selector", "description", "heal"}}; keys starting with _ are ignored; files are read once per JVM.
 */
public final class LocatorRepository {

    /** Classpath folder of the locator files. */
    public static final String FOLDER = "locators/";

    /** locators/common.json, which {@link #get} searches when a page's own file has no such name. */
    public static final String COMMON = "common";

    private static final ObjectMapper MAPPER = new ObjectMapper();
    private static final Map<String, Map<String, Definition>> PAGES = new ConcurrentHashMap<>();

    /** Utility class, not instantiable. */
    private LocatorRepository() {}

    /**
     * One locator: its key (PAGE.NAME, which names its fingerprint), selector, readable name and whether it heals.
     */
    public record Definition(String key, String selector, String description, boolean heal) {}

    /** The locators of a page file, in file order; fails if the file is missing or malformed. */
    public static Map<String, Definition> page(String page) {
        return PAGES.computeIfAbsent(page, LocatorRepository::load);
    }

    /** One locator from the page's file, else from common.json (keeping the key common.NAME); fails listing names. */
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
