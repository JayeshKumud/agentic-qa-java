package com.agenticqa.reporting;

import lombok.extern.slf4j.Slf4j;


/**
 * PLACEHOLDER for the company AllurePublisher: publishes the Allure report in the pipeline
 * ({@code TestRunner.afterSuite}). This version publishes nothing. Paste the real implementation here.
 */
@Slf4j
public final class AllurePublisher {
    /** URL of the published Allure report; set by {@link #publishAllureReports()}. */
    public static String ALLURE_REPORT_URL = "";

    private AllurePublisher() {}

    /** Publishes the Allure report. Placeholder: publishes nothing. */
    public static void publishAllureReports() {
        log.warn("AllurePublisher is a placeholder: the Allure report was not published");
    }
}
