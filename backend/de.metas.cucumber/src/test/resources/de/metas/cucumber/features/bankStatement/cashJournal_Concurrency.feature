@from:cucumber
@allure.label.epic:E0220_Financial
@allure.label.feature:F00963_Bank_Statement
@ghActions:run_on_executor5
Feature: Cash journal - two saves at the same moment
## Two transactions that save a new Kassenbuch of the same cash box and day at the same moment must not both succeed:
## the second one waits for the first (lock on the cash bank account) and is then refused as a duplicate day.
## - Each scenario creates its own cash bank account.

  Background:
    Given infrastructure and metasfresh are running
    And set sys config boolean value true for sys config SKIP_WP_PROCESSOR_FOR_AUTOMATION
    And the existing user with login 'metasfresh' receives a random a API token for the existing role with name 'WebUI'
    And metasfresh has date and time 2026-12-04T10:00:00+01:00[Europe/Berlin]
    And documents are accounted immediately

# ############################################################################################################################################
# ############################################################################################################################################
# ############################################################################################################################################
  @from:cucumber
  Scenario: TC12b: two saves of a Kassenbuch of the same cash box and day at the same moment - exactly one succeeds
    Given a new cash bank account cashAcct in EUR exists
    When two transactions save a new C_BankStatement for bank account cashAcct and statement date 2026-12-04 at the same time
    Then exactly one of them succeeded and the other was refused with error code CASH_JOURNAL_DUPLICATE_DAY
    And the cash journals of bank account cashAcct on 2026-12-04 are:
      | Identifier | DocStatus |
      | kb         | DR        |
