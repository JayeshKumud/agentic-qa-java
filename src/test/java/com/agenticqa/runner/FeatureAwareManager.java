package com.agenticqa.runner;

import lombok.extern.slf4j.Slf4j;
import io.cucumber.testng.Pickle;

/**
 * PLACEHOLDER for the company FeatureAwareManager: decides from feature flags which scenarios run when
 * {@code Config.isFeatureAware()} is true. This version runs every scenario. Paste the real implementation here.
 */
@Slf4j
public class FeatureAwareManager {
    /** Loads the feature flags. Placeholder: loads nothing. */
    public void initializeFeatureSet() {
        log.warn("FeatureAwareManager is a placeholder: no feature flags are loaded, every scenario runs");
    }

    /**
     * Tells whether a scenario runs with the loaded feature flags.
     *
     * @param pickle the scenario
     * @return always true in this placeholder
     */
    public boolean shouldRunTest(Pickle pickle) {
        return true;
    }
}
