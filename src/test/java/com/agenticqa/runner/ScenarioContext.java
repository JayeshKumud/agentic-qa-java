package com.agenticqa.runner;

import com.agenticqa.apis.model.Customer;
import com.agenticqa.apis.model.UnitCall;
import com.agenticqa.apis.model.Unique;
import com.agenticqa.mq.MqMessage;
import io.restassured.response.Response;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedList;
import java.util.List;
import java.util.Map;

/**
 * The data the steps of one scenario share: one public static ThreadLocal per value, used anywhere as
 * {@code ScenarioContext.customer.set(c)} and {@code ScenarioContext.customer.get()}. Cucumber runs a scenario on one
 * thread, so parallel scenarios never mix. {@link #clearAll()} (hook {@code TestInitializeHooks.clearScenarioContext})
 * empties every value after the scenario, so a pooled thread starts the next one empty. Framework state is in
 * {@code TestSession}.
 */
public final class ScenarioContext {

    /** The customer the scenario is working with ("the customer" in feature files), for GUI and API steps alike. */
    public static final ThreadLocal<Customer> customer = new ThreadLocal<>();

    /** The REST Assured response of the last API call. */
    public static final ThreadLocal<Response> lastResponse = new ThreadLocal<>();

    /** A unique text shared by a batch of customers, so a search finds exactly that batch. */
    public static final ThreadLocal<String> nameTag = new ThreadLocal<>();

    /** Path of the base data: src/test/resources/testdata/ + the BaseData value of the test data table. */
    public static final ThreadLocal<String> baseDataPath = new ThreadLocal<>();

    /** Path of the scenario data: src/test/resources/testdata/ + the Scenario value of the test data table. */
    public static final ThreadLocal<String> scenarioPath = new ThreadLocal<>();

    /** The zone id set by {@code Given a unique zone id is set}; the zone is deleted after the scenario. */
    public static final ThreadLocal<Long> zoneId = new ThreadLocal<>();

    /** The views of the scenario; empty if none were set. */
    public static final ThreadLocal<List<String>> views = ThreadLocal.withInitial(ArrayList::new);

    /** The uniques the scenario created, oldest first. */
    public static final ThreadLocal<List<Unique>> createdUnique = ThreadLocal.withInitial(ArrayList::new);

    /** Uniques created in the scenario, by base name, in the order they were first put. */
    public static final ThreadLocal<Map<String, Unique>> baseUnique = ThreadLocal.withInitial(LinkedHashMap::new);

    /** The units the scenario created. */
    public static final ThreadLocal<List<UnitCall>> createdUnits = ThreadLocal.withInitial(LinkedList::new);

    /** The last MQ message a step read or found ({@code MqSteps}). */
    public static final ThreadLocal<MqMessage> mqMessage = new ThreadLocal<>();

    /** The MQ messages the last "read all" or "browse all" step returned ({@code MqSteps}); empty if none. */
    public static final ThreadLocal<List<MqMessage>> mqMessages = ThreadLocal.withInitial(ArrayList::new);

    private ScenarioContext() {}

    /** Empties every value on this thread; called once after each scenario. Add a line for each new field. */
    public static void clearAll() {
        customer.remove();
        lastResponse.remove();
        nameTag.remove();
        baseDataPath.remove();
        scenarioPath.remove();
        zoneId.remove();
        views.remove();
        createdUnique.remove();
        baseUnique.remove();
        createdUnits.remove();
        mqMessage.remove();
        mqMessages.remove();
    }
}
