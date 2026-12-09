package com.agenticqa.apis;

import lombok.extern.slf4j.Slf4j;
import com.agenticqa.api.Api;

/**
 * PLACEHOLDER for the company UnitManagerApi, used by {@code TestInitializeHooks.teardownData} to delete the zone
 * a scenario created. This version calls no service and deletes nothing. Paste the real API class here (its
 * base URL is {@code Config.getBaseUrl()}).
 */
@Slf4j
public class UnitManagerApi implements Api {
    /**
     * Deletes a zone. Placeholder: deletes nothing.
     *
     * @param zoneId the zone id
     * @param force  delete even if the zone is in use
     */
    public void deleteZone(long zoneId, boolean force) {
        log.warn("UnitManagerApi is a placeholder: zone {} was not deleted", zoneId);
    }
}
