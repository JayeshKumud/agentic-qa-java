package com.agenticqa.runner.hooks;

import lombok.extern.slf4j.Slf4j;
import com.agenticqa.runner.ScenarioContext;
import com.agenticqa.core.TestSession;
import com.microsoft.playwright.Page;
import io.qameta.allure.Allure;
import io.restassured.response.Response;

/**
 * Attaches "debug-info" to Allure for a failed scenario: page URL and title, and the last API response. Must run
 * before the browser closes; best effort.
 */
@Slf4j
public class DebugInformationCollector {
    private static final int MAX_BODY = 4000;

    /** Collects and attaches the debug information of the current scenario. */
    public void collect() {
        StringBuilder info = new StringBuilder();
        try {
            TestSession session = TestSession.current();
            if (session.hasPage()) {
                Page page = session.page();
                info.append("Page URL: ").append(page.url()).append('\n')
                        .append("Page title: ").append(page.title()).append('\n');
            }
            Response response = ScenarioContext.current().getLastResponse();
            if (response != null) {
                String body = response.asString();
                if (body.length() > MAX_BODY) body = body.substring(0, MAX_BODY) + "... (cut)";
                info.append("Last API response: ").append(response.getStatusLine()).append('\n').append(body);
            }
        } catch (RuntimeException e) {
            info.append("Debug information incomplete: ").append(e.getMessage());
        }
        if (info.isEmpty()) return;
        log.info("Debug information:\n{}", info);
        Allure.addAttachment("debug-info", "text/plain", info.toString());
    }
}
