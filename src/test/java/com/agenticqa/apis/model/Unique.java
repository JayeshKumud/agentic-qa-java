package com.agenticqa.apis.model;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonInclude;

/** A unique created in a scenario, stored by base name ({@code ScenarioContext.putBaseUnique}) for later steps. */
@JsonInclude(JsonInclude.Include.NON_NULL)
@JsonIgnoreProperties(ignoreUnknown = true)
public class Unique {

    private String uniqRegId;

    /** For Jackson. */
    public Unique() {}

    /** @param uniqRegId the registration id the service gave the unique */
    public Unique(String uniqRegId) {
        this.uniqRegId = uniqRegId;
    }

    public String getUniqRegId() {
        return uniqRegId;
    }

    public void setUniqRegId(String uniqRegId) {
        this.uniqRegId = uniqRegId;
    }

    @Override
    public String toString() {
        return "Unique[uniqRegId=" + uniqRegId + "]";
    }
}
