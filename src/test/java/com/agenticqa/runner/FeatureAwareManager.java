package com.agenticqa.runner;

import lombok.extern.slf4j.Slf4j;
import io.cucumber.testng.Pickle;

/** PLACEHOLDER for the company FeatureAwareManager (feature flags pick the scenarios); paste the real code here. */
@Slf4j
public class FeatureAwareManager {
    /** Loads the feature flags. Placeholder: loads nothing. */
    public void initializeFeatureSet() {
        log.warn("FeatureAwareManager is a placeholder: no feature flags are loaded, every scenario runs");
    }

    /** True if a scenario runs with the loaded feature flags; always true here. */
    public boolean shouldRunTest(Pickle pickle) {
        return true;
    }
}
