package com.agenticqa.apis;

import lombok.extern.slf4j.Slf4j;
import com.agenticqa.api.Api;

/** PLACEHOLDER for the company UnitManagerApi (teardownData deletes the zone with it); paste the real class here. */
@Slf4j
public class UnitManagerApi implements Api {
    /** Deletes a zone ({@code force}: even if in use). Placeholder: deletes nothing. */
    public void deleteZone(long zoneId, boolean force) {
        log.warn("UnitManagerApi is a placeholder: zone {} was not deleted", zoneId);
    }
}
