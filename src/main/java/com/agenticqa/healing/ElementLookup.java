package com.agenticqa.healing;

import com.microsoft.playwright.Page;
import com.microsoft.playwright.PlaywrightException;

/**
 * One element lookup: the element, its selector and what was found (or why healing failed). A failed step logs
 * the last ones, so a timeout shows what it waited for; page is null for an inner element.
 */
public record ElementLookup(String key, String description, String selector, String outcome, Page page) {

    /** A few lines for the report, with how many elements the selector matches now. */
    public String describe() {
        return key + " (" + description + ")" + System.lineSeparator()
                + "    selector: " + selector + System.lineSeparator()
                + "    lookup:   " + outcome + System.lineSeparator()
                + "    now:      " + matchesNow();
    }

    /** How many elements the selector matches at this moment, without waiting, and on which URL. */
    private String matchesNow() {
        try {
            if (page == null) return "not checked (relative to its parent element)";
            if (page.isClosed()) return "the page is closed";
            int count = page.locator(selector).count();
            return count + (count == 1 ? " element matches" : " elements match") + " on " + page.url();
        } catch (PlaywrightException e) {
            return "could not check: " + e.getMessage().lines().findFirst().orElse("");
        }
    }
}
