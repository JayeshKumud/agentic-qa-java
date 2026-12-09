package com.agenticqa.reporting;

import lombok.extern.slf4j.Slf4j;


/** PLACEHOLDER for the company ArtifactoryPublisher (uploads reports in the pipeline); paste the real code here. */
@Slf4j
public final class ArtifactoryPublisher {
    /** URL of the published report; set by {@link #publishArtifactoryReports()}. */
    public static String JFROG_ARTIFACTORY_REPORT_URL = "";

    private ArtifactoryPublisher() {}

    /** Uploads the reports. Placeholder: uploads nothing. */
    public static void publishArtifactoryReports() {
        log.warn("ArtifactoryPublisher is a placeholder: no reports were uploaded");
    }
}
