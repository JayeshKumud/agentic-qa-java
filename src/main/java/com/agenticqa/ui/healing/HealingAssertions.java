package com.agenticqa.ui.healing;

import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.assertions.LocatorAssertions;
import com.microsoft.playwright.assertions.PageAssertions;
import com.microsoft.playwright.assertions.PlaywrightAssertions;

/**
 * Playwright's web-first assertions for page objects' locators. Playwright's own {@code assertThat} accepts only its
 * own Locator class, so use these with a page object's locator:
 * <pre>
 * import static com.agenticqa.ui.healing.HealingAssertions.assertThat;
 *
 * assertThat(pages.customers().pageIndicator()).hasText("Page 1 of 2");
 * </pre>
 * A healing locator is found first (healed if needed), so assert on elements that must be there. Elements that may
 * rightly be missing ({@code hasCount(0)}, {@code isHidden()}) belong on the page object's plain page, which never
 * heals.
 */
public final class HealingAssertions {

    private HealingAssertions() {}

    /**
     * Assertions on a locator, healing or plain.
     *
     * @param locator the locator
     * @return Playwright's assertions on the element found
     */
    public static LocatorAssertions assertThat(Locator locator) {
        return PlaywrightAssertions.assertThat(HealingLocator.resolved(locator));
    }

    /**
     * Assertions on a window, healing or plain.
     *
     * @param page the window
     * @return Playwright's assertions on it
     */
    public static PageAssertions assertThat(Page page) {
        return PlaywrightAssertions.assertThat(HealingPage.plain(page));
    }
}
