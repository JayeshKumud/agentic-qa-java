package com.agenticqa.runner;

import com.agenticqa.apis.model.Customer;
import com.agenticqa.apis.model.Unique;
import com.agenticqa.apis.model.UnitCall;
import com.agenticqa.core.TestSession;
import com.agenticqa.mq.MqMessage;
import io.restassured.response.Response;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedList;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * The data the steps of one scenario share: one field per value, with a getter and a setter. Pico creates one per
 * scenario, so nothing is cleared; static code uses {@link #current()}. Framework state is in {@link TestSession}.
 */
public class ScenarioContext {

    /**
     * The units the scenario created, per thread: used as {@code ScenarioContext.createdUnits.set(list)} and
     * {@code .get()}. Cucumber runs a scenario on one thread; {@code TestInitializeHooks.clearCreatedUnits} empties it
     * after each scenario, so a pooled thread starts the next one empty.
     */
    public static final ThreadLocal<List<UnitCall>> createdUnits = ThreadLocal.withInitial(LinkedList::new);

    /** The customer the scenario is working with ("the customer" in feature files), for GUI and API steps alike. */
    private Customer customer;

    /** The REST Assured response of the last API call. */
    private Response lastResponse;

    /** A unique text shared by a batch of customers, so a search finds exactly that batch. */
    private String nameTag;

    /** Path of the base data: src/test/resources/testdata/ + the BaseData value of the test data table. */
    private String baseDataPath;

    /** Path of the scenario data: src/test/resources/testdata/ + the Scenario value of the test data table. */
    private String scenarioPath;

    /** The zone id set by {@code Given a unique zone id is set}; the zone is deleted after the scenario. */
    private Long zoneId;

    /** The views of the scenario. */
    private List<String> views = new ArrayList<>();

    /** The uniques the scenario created, oldest first. */
    private final List<Unique> createdUnique = new ArrayList<>();

    /** Uniques created in the scenario, by base name, in the order they were first put. */
    private final Map<String, Unique> baseUnique = new LinkedHashMap<>();

    /** The last MQ message a step read or found ({@code MqSteps}). */
    private MqMessage mqMessage;

    /** The MQ messages the last "read all" or "browse all" step returned ({@code MqSteps}). */
    private List<MqMessage> mqMessages = new ArrayList<>();

    /** Created by Pico once per scenario; registers itself in the session so {@link #current()} finds it. */
    public ScenarioContext(TestSession session) {
        session.keep(ScenarioContext.class, this);
    }

    /** The context of the scenario on this thread, for code Pico does not create; fails outside a scenario. */
    public static ScenarioContext current() {
        ScenarioContext context = TestSession.current().kept(ScenarioContext.class);
        if (context == null) {
            throw new IllegalStateException("The running scenario has no ScenarioContext yet: a hook or step class"
                    + " must receive it in its constructor (TestInitializeHooks does)");
        }
        return context;
    }

    public Customer getCustomer() {
        return customer;
    }

    public void setCustomer(Customer customer) {
        this.customer = customer;
    }

    public Response getLastResponse() {
        return lastResponse;
    }

    public void setLastResponse(Response lastResponse) {
        this.lastResponse = lastResponse;
    }

    public String getNameTag() {
        return nameTag;
    }

    public void setNameTag(String nameTag) {
        this.nameTag = nameTag;
    }

    public String getBaseDataPath() {
        return baseDataPath;
    }

    public void setBaseDataPath(String baseDataPath) {
        this.baseDataPath = baseDataPath;
    }

    public String getScenarioPath() {
        return scenarioPath;
    }

    public void setScenarioPath(String scenarioPath) {
        this.scenarioPath = scenarioPath;
    }

    /** @return the zone id, or null if no step set one */
    public Long getZoneId() {
        return zoneId;
    }

    public void setZoneId(Long zoneId) {
        this.zoneId = zoneId;
    }

    /** @return the views; empty if none were set */
    public List<String> getViews() {
        return views;
    }

    /** Stores a copy of the views, so later changes to the caller's list do not change them. */
    public void setViews(List<String> views) {
        this.views = new ArrayList<>(views);
    }

    /** @return the uniques the scenario created, oldest first; empty if none */
    public List<Unique> getCreatedUnique() {
        return createdUnique;
    }

    /** Adds a unique the scenario created. */
    public void addCreatedUnique(Unique unique) {
        createdUnique.add(Objects.requireNonNull(unique, "unique"));
    }

    /** @return the uniques by base name; empty if none */
    public Map<String, Unique> getBaseUnique() {
        return baseUnique;
    }

    /** Stores a unique by its base name, replacing an earlier one with that name. */
    public void putBaseUnique(String baseName, Unique unique) {
        baseUnique.put(Objects.requireNonNull(baseName, "baseName"), Objects.requireNonNull(unique, "unique"));
    }

    public MqMessage getMqMessage() {
        return mqMessage;
    }

    public void setMqMessage(MqMessage mqMessage) {
        this.mqMessage = mqMessage;
    }

    /** @return the MQ messages of the last "read all" or "browse all" step; empty if none */
    public List<MqMessage> getMqMessages() {
        return mqMessages;
    }

    /** Stores a copy of the messages. */
    public void setMqMessages(List<MqMessage> mqMessages) {
        this.mqMessages = new ArrayList<>(mqMessages);
    }
}
