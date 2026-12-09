package com.agenticqa.apis;

import lombok.extern.slf4j.Slf4j;
import com.agenticqa.api.Api;

import java.util.Set;

/**
 * PLACEHOLDER for the company EnergyProfileCalculatorApi, used by {@code TestInitializeHooks.teardownData}. This
 * version calls no service and deletes nothing. Paste the real API class here.
 */
@Slf4j
public class EnergyProfileCalculatorApi implements Api {
    /**
     * Deletes the summaries of zones. Placeholder: deletes nothing.
     *
     * @param zoneIds the zone ids
     */
    public void deleteZoneSummaries(Set<Long> zoneIds) {
        log.warn("EnergyProfileCalculatorApi is a placeholder: summaries of zones {} were not deleted", zoneIds);
    }
}
