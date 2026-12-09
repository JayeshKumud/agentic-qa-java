package com.agenticqa.healing;

/**
 * One healed locator: the old selector found nothing, newSelector was used (score vs runner-up). Update
 * {@code file} (a page object line or locator file); {@code suggestion} is the Playwright code to paste.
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

    /** One line for logs: search input: '#search-input' -> '#customer-search' (score 0.80, runner-up 0.27). */
    public String summary() {
        return String.format("%s: '%s' -> '%s' (score %.2f, runner-up %.2f) on %s",
                description, oldSelector, newSelector, score, runnerUp, url)
                + (suggestion == null ? "" : " - update " + file + " to: " + suggestion);
    }
}
