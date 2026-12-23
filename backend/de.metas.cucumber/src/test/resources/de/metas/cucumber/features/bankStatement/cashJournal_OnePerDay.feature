@from:cucumber
@allure.label.epic:E0220_Financial
@allure.label.feature:F00963_Bank_Statement
@ghActions:run_on_executor5
Feature: Cash journal - one active Kassenbuch per cash box and day
## A cash box (cash bank account) has at most one active Kassenbuch per calendar day (day of StatementDate in the organisation's time zone).
## - Active = DocStatus other than VO (voided) and RE (reversed). A voided Kassenbuch frees its day.
## - The refusal names the existing Kassenbuch (DocumentNo); it applies on creation and when StatementDate or the cash box of a Kassenbuch changes.
## - A Kassenbuch can still be completed and voided; normal bank statements and other cash boxes are not affected.
## - RE (reversed) is covered by the query filter only: reactivate / reverse is not supported for bank statements (BankStatementDocumentHandler), so no scenario can reach it.
## - Each scenario creates its own cash bank account.

  Background:
    Given infrastructure and metasfresh are running
    And set sys config boolean value true for sys config SKIP_WP_PROCESSOR_FOR_AUTOMATION
    And the existing user with login 'metasfresh' receives a random a API token for the existing role with name 'WebUI'
    And metasfresh has date and time 2026-12-04T10:00:00+01:00[Europe/Berlin]
    And documents are accounted immediately
    And load C_AcctSchema:
      | C_AcctSchema_ID | Name                  |
      | acctSchema      | metas fresh UN/34 CHF |



# ############################################################################################################################################
# ############################################################################################################################################
# ############################################################################################################################################
  @from:cucumber
  Scenario: TC12: a second draft on the same day is refused, naming the existing Kassenbuch (23:59 existing, 00:00 new)
    And a new cash bank account cashAcct in EUR exists
    And metasfresh contains C_BankStatement:
      | Identifier | C_BP_BankAccount_ID | StatementDate       | Name    |
      | kb         | cashAcct            | 2026-12-04T23:59:00 | kb-1204 |
    When metasfresh contains C_BankStatement expecting error code CASH_JOURNAL_DUPLICATE_DAY naming C_BankStatement kb:
      | Identifier | C_BP_BankAccount_ID | StatementDate       | Name      |
      | kb2        | cashAcct            | 2026-12-04T00:00:00 | kb2-1204  |



# ############################################################################################################################################
# ############################################################################################################################################
# ############################################################################################################################################
  @from:cucumber
  Scenario: TC12: a second Kassenbuch is refused when the existing one is completed
    And a new cash bank account cashAcct in EUR exists
    And metasfresh contains C_BankStatement:
      | Identifier | C_BP_BankAccount_ID | StatementDate       | BeginningBalance |
      | kb         | cashAcct            | 2026-12-04T23:59:00 | 512.00           |
    And metasfresh contains C_BankStatementLines:
      | Identifier | C_BankStatement_ID | StmtAmt |
      | kbl        | kb                 | -23.00  |
    And the C_BankStatement kb is completed
    When metasfresh contains C_BankStatement expecting error code CASH_JOURNAL_DUPLICATE_DAY naming C_BankStatement kb:
      | Identifier | C_BP_BankAccount_ID | StatementDate       | Name     |
      | kb2        | cashAcct            | 2026-12-04T00:00:00 | kb2-1204 |



# ############################################################################################################################################
# ############################################################################################################################################
# ############################################################################################################################################
  @from:cucumber
  Scenario: TC12: moving a draft onto a day that has a Kassenbuch is refused
    And a new cash bank account cashAcct in EUR exists
    And metasfresh contains C_BankStatement:
      | Identifier | C_BP_BankAccount_ID | StatementDate       |
      | kb         | cashAcct            | 2026-12-04T23:59:00 |
      | kb5        | cashAcct            | 2026-12-05T08:00:00 |
    When the C_BankStatement kb5 is updated expecting error code CASH_JOURNAL_DUPLICATE_DAY naming C_BankStatement kb:
      | StatementDate       |
      | 2026-12-04T10:00:00 |
    Then the cash journals of bank account cashAcct on 2026-12-05 are:
      | Identifier | DocStatus |
      | kb5        | DR        |



# ############################################################################################################################################
# ############################################################################################################################################
# ############################################################################################################################################
  @from:cucumber
  Scenario: TC12: a Kassenbuch for another day is saved
    And a new cash bank account cashAcct in EUR exists
    And metasfresh contains C_BankStatement:
      | Identifier | C_BP_BankAccount_ID | StatementDate       |
      | kb         | cashAcct            | 2026-12-04T23:59:00 |
      | kb5        | cashAcct            | 2026-12-05T00:00:00 |
    Then the cash journals of bank account cashAcct on 2026-12-04 are:
      | Identifier | DocStatus |
      | kb         | DR        |
    And the cash journals of bank account cashAcct on 2026-12-05 are:
      | Identifier | DocStatus |
      | kb5        | DR        |



# ############################################################################################################################################
# ############################################################################################################################################
# ############################################################################################################################################
  @from:cucumber
  Scenario: TC13: a voided Kassenbuch frees its day
    And a new cash bank account cashAcct in EUR exists
    And metasfresh contains C_BankStatement:
      | Identifier | C_BP_BankAccount_ID | StatementDate       | BeginningBalance |
      | kb         | cashAcct            | 2026-12-04T23:59:00 | 512.00           |
    And metasfresh contains C_BankStatementLines:
      | Identifier | C_BankStatement_ID | StmtAmt |
      | kbl        | kb                 | -23.00  |
    And the C_BankStatement kb is completed
    And the C_BankStatement kb is voided
    When metasfresh contains C_BankStatement:
      | Identifier | C_BP_BankAccount_ID | StatementDate       |
      | kb2        | cashAcct            | 2026-12-04T09:00:00 |
    Then the cash journals of bank account cashAcct on 2026-12-04 are:
      | Identifier | DocStatus |
      | kb2        | DR        |



# ############################################################################################################################################
# ############################################################################################################################################
# ############################################################################################################################################
  @from:cucumber
  Scenario: TC14: another cash box has its own Kassenbuch on the same day
    And a new cash bank account cashAcct in EUR exists
    And a new cash bank account cashAcct2 in EUR exists
    And metasfresh contains C_BankStatement:
      | Identifier | C_BP_BankAccount_ID | StatementDate       |
      | kb         | cashAcct            | 2026-12-04T23:59:00 |
      | kb2        | cashAcct2           | 2026-12-04T23:59:00 |
    Then the cash journals of bank account cashAcct2 on 2026-12-04 are:
      | Identifier | DocStatus |
      | kb2        | DR        |



# ############################################################################################################################################
# ############################################################################################################################################
# ############################################################################################################################################
  @from:cucumber
  Scenario: TC14: two normal bank statements of the same bank account and day are saved
    And a new normal bank account bankAcct in EUR exists
    And metasfresh contains C_BankStatement:
      | Identifier | C_BP_BankAccount_ID | StatementDate       | Name   |
      | bs1        | bankAcct            | 2026-12-04T09:00:00 | bs-1   |
      | bs2        | bankAcct            | 2026-12-04T10:00:00 | bs-2   |
    Then the cash journals of bank account bankAcct on 2026-12-04 are:
      | Identifier | DocStatus |
      | bs1        | DR        |
      | bs2        | DR        |
