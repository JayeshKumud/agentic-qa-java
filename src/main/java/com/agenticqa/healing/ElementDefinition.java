package com.agenticqa.healing;

import com.microsoft.playwright.Locator;

/**
 * An element as the {@link Healer} sees it: a locator file entry or a page object's locator, with its fingerprint
 * key, readable name, selector, where to fix it, and the page object's own locator (null for a file entry).
 */
public record ElementDefinition(String key, String description, String selector, String file, Locator locator) {}
