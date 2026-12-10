package com.agenticqa.pages;

import com.agenticqa.core.TestSession;
import io.qameta.allure.Allure;

/** Attaches a full-page screenshot of the current window to Allure; does nothing when the scenario has no browser. */
public class Screenshot {

    public static void takeScreenshot() {
        if (TestSession.isBrowserTest()) {
            Allure.getLifecycle().addAttachment("screenshot", "image/png", ".png", PageComponentFactory.takeScreenshot());
        }
    }
}
