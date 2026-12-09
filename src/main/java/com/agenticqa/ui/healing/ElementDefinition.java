package com.agenticqa.ui.healing;

import com.microsoft.playwright.Locator;

/**
 * An element as the {@link Healer} sees it: an entry of a locator file ({@link SmartLocator}), or a locator written
 * in a page object ({@link HealingPage}).
 *
 * @param key         names the stored fingerprint: {@code <file>.<name>[.<value>]} for a locator file entry, or
 *                    {@code <page class> > <selector>} for a page object's locator
 * @param description readable name for logs and reports, for example "search input"
 * @param selector    the selector to try first
 * @param file        where to fix it: a locator file ({@code locators/grid.json}) or a page object's line
 *                    ({@code CustomersPage.java:58})
 * @param locator     the page object's own locator, or null for a locator file entry (then
 *                    {@code page.locator(selector)} is used)
 */
public record ElementDefinition(String key, String description, String selector, String file, Locator locator) {}
