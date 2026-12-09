package com.agenticqa.healing;

import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Page;

/**
 * A locator file element that heals when its selector stops matching; call {@link #locator()} on each use.
 * Only for elements that must be there; may-be-missing ones stay plain locators.
 */
public final class SmartLocator {

    private final Page page;
    private final Healer healer;
    private final String key;
    private final String description;
    private final String selector;

    /** Defines an element; {@code key} (for example "grid.root") names its stored fingerprint. */
    public SmartLocator(Page page, Healer healer, String key, String description, String selector) {
        this.page = page;
        this.healer = healer;
        this.key = key;
        this.description = description;
        this.selector = selector;
    }

    /** Finds the element now, healing the selector if needed. */
    public Locator locator() {
        return healer.resolve(page, this);
    }

    /** @return the stable key of the element */
    public String key() {
        return key;
    }

    /** @return the readable name of the element */
    public String description() {
        return description;
    }

    /** @return the selector written in the page object */
    public String selector() {
        return selector;
    }
}
