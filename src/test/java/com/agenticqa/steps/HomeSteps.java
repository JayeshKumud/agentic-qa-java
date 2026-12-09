package com.agenticqa.steps;

import com.agenticqa.pages.Pages;
import io.cucumber.java.en.When;

/** Steps for the home page. */
public class HomeSteps {

    private final Pages pages;

    /** Pico injects the scenario's page objects. */
    public HomeSteps(Pages pages) {
        this.pages = pages;
    }

    /** Selects a role in the change-role dialog: {@code When I select the "COE" role}. */
    @When("I select the {string} role")
    public void selectRole(String role) {
        pages.home().selectRole(role);
    }
}
