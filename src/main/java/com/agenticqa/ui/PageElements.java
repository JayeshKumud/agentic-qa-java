package com.agenticqa.ui;

import com.agenticqa.ui.LocatorRepository.Definition;
import com.agenticqa.healing.Healer;
import com.agenticqa.healing.SmartLocator;
import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Page;

/**
 * The elements of one page, looked up by name in locators/PAGE.json on use: {@code elements.get("searchInput")}.
 * Entries marked heal go through the scenario's {@link Healer}.
 */
public final class PageElements {

    private final Page page;
    private final Healer healer;
    private final String pageName;

    /** Binds a locator file (checked now) to the scenario's page. */
    public PageElements(Page page, Healer healer, String pageName) {
        this.page = page;
        this.healer = healer;
        this.pageName = pageName;
        LocatorRepository.page(pageName);
    }

    /** @return the window these elements are looked up in */
    public Page page() {
        return page;
    }

    /** @return the scenario's healer these elements use */
    public Healer healer() {
        return healer;
    }

    /** Finds an element now, healed if needed; fails if the file has no such name. */
    public Locator get(String name) {
        Definition definition = LocatorRepository.get(pageName, name);
        if (!definition.heal()) return plain(definition.key(), definition.description(), definition.selector());
        return new SmartLocator(page, healer, definition.key(), definition.description(), definition.selector())
                .locator();
    }

    /**
     * Finds an element whose selector has a placeholder: {@code el.get("roleLogin", "ROLE", "COE")}. Each value
     * keeps its own fingerprint, so a heal never returns another value's element.
     */
    public Locator get(String name, String placeholder, String value) {
        Definition definition = LocatorRepository.get(pageName, name);
        if (!definition.selector().contains(placeholder)) {
            throw new IllegalArgumentException("Locator '" + name + "' in locators/" + pageName
                    + ".json has no placeholder '" + placeholder + "': " + definition.selector());
        }
        String selector = definition.selector().replace(placeholder, value);
        if (!definition.heal()) {
            return plain(definition.key() + "." + value, definition.description().replace(placeholder, value), selector);
        }
        return new SmartLocator(page, healer, definition.key() + "." + value,
                definition.description().replace(placeholder, value), selector).locator();
    }

    /** An element inside another (for example a cell in a row); never healed, as inner selectors are relative. */
    public Locator within(Locator parent, String name) {
        Definition definition = LocatorRepository.get(pageName, name);
        healer.record(null, definition.key(), definition.description(), definition.selector(),
                "inner element, searched inside its parent element, not healed");
        return parent.locator(definition.selector());
    }

    /** A locator of an element not marked heal; the lookup is recorded so a failed step can show it. */
    private Locator plain(String key, String description, String selector) {
        healer.record(page, key, description, selector, "plain locator, not healed and not checked at lookup (heal is off in the locator file)");
        return page.locator(selector);
    }
}
