Feature: Test identity

  Scenario: Plain scenario
    Then the test is the scenario "Plain scenario" in line 3

  Scenario Outline: Example
    Then the test is the scenario "Example" in line <line>

    Examples:
      | line |
      | 11   |
      | 12   |
