@api
Feature: Customers REST API
  The customers endpoint supports the full create, read, update and delete cycle.

  @smoke @PRGBATR-1003
  Scenario: Create and find a customer
    When I create a customer named "Ada Lovelace"
    Then Verify API responds with status 201
    And Verify customer can be found by id with status "active"
    And Verify customer appears in the customer list

  @PRGBATR-1004
  Scenario: Update a customer's status
    Given a customer named "Grace Hopper" exists
    When I change the customer status to "inactive"
    Then Verify API responds with status 200
    And Verify customer can be found by id with status "inactive"

  @PRGBATR-1005
  Scenario: Delete a customer
    Given a customer named "Alan Turing" exists
    When I delete the customer
    Then Verify API responds with status 204
    And Verify customer no longer appears in the customer list
