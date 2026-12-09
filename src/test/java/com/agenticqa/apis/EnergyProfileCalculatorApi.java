package com.agenticqa.apis;

import lombok.extern.slf4j.Slf4j;
import com.agenticqa.api.Api;

import java.util.Set;

/** PLACEHOLDER for the company EnergyProfileCalculatorApi (used by teardownData); paste the real class here. */
@Slf4j
public class EnergyProfileCalculatorApi implements Api {
    /** Deletes the summaries of zones. Placeholder: deletes nothing. */
    public void deleteZoneSummaries(Set<Long> zoneIds) {
        log.warn("EnergyProfileCalculatorApi is a placeholder: summaries of zones {} were not deleted", zoneIds);
    }
}
