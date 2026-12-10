package com.agenticqa.apis.model;

/** A unit the scenario created ({@code ScenarioContext.createdUnits}); placeholder until the real unit model is ported. */
public class UnitCall {

    private String unitId;

    /** For Jackson. */
    public UnitCall() {}

    /** @param unitId the id the service gave the unit */
    public UnitCall(String unitId) {
        this.unitId = unitId;
    }

    public String getUnitId() {
        return unitId;
    }

    public void setUnitId(String unitId) {
        this.unitId = unitId;
    }

    @Override
    public String toString() {
        return "UnitCall[unitId=" + unitId + "]";
    }
}
