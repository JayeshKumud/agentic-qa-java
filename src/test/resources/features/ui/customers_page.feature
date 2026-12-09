@ui
Feature: Customers page
  Users can find customers by name, page through results and add new customers.

  @smoke @PRGBATR-1008
  Scenario: A customer created through the API appears on the page
    Given a customer named "Ada Lovelace" exists
    When I search the customers page for that customer
    Then Verify results show only that customer with status "active"

  @PRGBATR-1009
  Scenario: Add a customer through the form
    When I add a customer named "Grace Hopper" through the form
    Then Verify customer can be found by id with status "active"
    And Verify customer appears in the customer list

  @PRGBATR-1010
  Scenario: Search shows a message when nothing matches
    When I search the customers page for a name that matches nobody
    Then Verify page says no customers were found

  @PRGBATR-1011
  Scenario: Results are shown five per page
    Given 6 customers share a unique name tag
    When I search the customers page for that tag
    Then Verify page shows 5 customers and "Page 1 of 2"
    When I go to the next page
    Then Verify page shows 1 customer and "Page 2 of 2"
    When I go to the previous page
    Then Verify page shows 5 customers and "Page 1 of 2"
