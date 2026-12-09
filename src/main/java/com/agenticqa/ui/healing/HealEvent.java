package com.agenticqa.ui.healing;

/**
 * One healed locator: the original selector found nothing and another element was used instead.
 * The page object (or locator file) named by {@code file} should be updated to the new selector.
 *
 * @param key         the element key, for example "CustomersPage > #search-input"
 * @param description readable element name, for example "search input"
 * @param file        what to update: a locator file ({@code locators/grid.json}) or a page object's line
 *                    ({@code CustomersPage.java:58})
 * @param oldSelector the selector in the page object
 * @param newSelector the selector that was used instead
 * @param score       similarity of the chosen element to the stored fingerprint (0..1)
 * @param runnerUp    score of the second best element, 0 if there was none
 * @param url         page URL when it happened
 * @param at          ISO-8601 timestamp
 * @param suggestion  for a page object's locator: the Playwright code to put in place of the old one, for example
 *                    {@code page.getByPlaceholder("Search by name", new Page.GetByPlaceholderOptions().setExact(true))};
 *                    null for a locator file entry, which takes {@code newSelector}
 */
public record HealEvent(String key, String description, String file, String oldSelector, String newSelector,
                        double score, double runnerUp, String url, String at, String suggestion) {

    /** A heal of a locator file entry, fixed with {@code newSelector}. */
    public HealEvent(String key, String description, String file, String oldSelector, String newSelector,
                     double score, double runnerUp, String url, String at) {
        this(key, description, file, oldSelector, newSelector, score, runnerUp, url, at, null);
    }

    /** @return what to write instead of the old locator: the suggested code, else the new selector */
    public String fix() {
        return suggestion != null ? suggestion : newSelector;
    }

    /**
     * One readable line for logs and reports.
     *
     * @return for example: search input: '#search-input' -> '#customer-search' (score 0.80, runner-up 0.27)
     */
    public String summary() {
        return String.format("%s: '%s' -> '%s' (score %.2f, runner-up %.2f) on %s",
                description, oldSelector, newSelector, score, runnerUp, url)
                + (suggestion == null ? "" : " - update " + file + " to: " + suggestion);
    }
}
