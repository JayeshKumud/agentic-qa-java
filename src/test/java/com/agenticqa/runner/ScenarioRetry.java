package com.agenticqa.runner;

import com.agenticqa.Config;
import io.cucumber.testng.Pickle;
import io.cucumber.testng.PickleWrapper;
import org.testng.IRetryAnalyzer;
import org.testng.ITestResult;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Runs a failed scenario again, on its own, per the retry settings (-Dretry.count, -Dretry.tags). Each attempt is
 * a new scenario (new browser context, token, cleanup); TestNG marks earlier attempts skipped.
 */
public class ScenarioRetry implements IRetryAnalyzer {

    private static final Map<String, Integer> RETRIES = new ConcurrentHashMap<>();

    @Override
    public boolean retry(ITestResult result) {
        Object[] parameters = result.getParameters();
        if (parameters.length == 0 || !(parameters[0] instanceof PickleWrapper wrapper)) return false;
        Pickle pickle = wrapper.getPickle();
        if (!Config.retryAppliesTo(pickle.getTags())) return false;

        String key = pickle.getUri() + ":" + pickle.getScenarioLine();
        int retry = RETRIES.merge(key, 1, Integer::sum);
        if (retry > Config.getRetryCount()) return false;
        System.out.printf("[RETRY] %s (%s) failed; running it again, retry %d of %d%n",
                pickle.getName(), key.substring(key.lastIndexOf('/') + 1), retry, Config.getRetryCount());
        return true;
    }
}
