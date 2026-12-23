@from:cucumber
@allure.label.epic:E0220_Financial
@allure.label.feature:F00963_Bank_Statement
@ghActions:run_on_executor5
Feature: Cash journal - cash box and day stay fixed once a Kassenbuch has lines
## Once a Kassenbuch has lines, its cash box and its day (day of StatementDate in the organisation's time zone) cannot change; only the time of day can.
## - A Kassenbuch without lines can still be moved to another cash box or day.
## - To undo a booking, the payment is reversed: the reversal is booked as a further line into the same Kassenbuch (net 0).
## - Each scenario creates its own cash bank accounts.

  Background:
    Given infrastructure and metasfresh are running
    And set sys config boolean value true for sys config SKIP_WP_PROCESSOR_FOR_AUTOMATION
    And the existing user with login 'metasfresh' receives a random a API token for the existing role with name 'WebUI'
    And metasfresh has date and time 2026-12-04T10:00:00+01:00[Europe/Berlin]
    And metasfresh contains new C_ElementValues:
      | Identifier | AccountType |
      | expense    | E           |



# ############################################################################################################################################
# ############################################################################################################################################
# ############################################################################################################################################
  @from:cucumber
  Scenario: TC26: the cash box of a Kassenbuch with lines cannot be changed
    And a new cash bank account cashAcct in EUR exists
    And a new cash bank account otherAcct in EUR exists
    And metasfresh contains C_BankStatement:
      | Identifier | C_BP_BankAccount_ID | StatementDate       |
      | kb         | cashAcct            | 2026-12-04T23:59:00 |
    And metasfresh contains C_BankStatementLines:
      | Identifier | C_BankStatement_ID | StmtAmt | C_ValidCombination_ID |
      | kbl        | kb                 | -23.00  | expense               |
    When the C_BankStatement kb is updated expecting error code CASH_JOURNAL_BOX_DAY_FIXED:
      | C_BP_BankAccount_ID |
      | otherAcct           |
    Then validate cash journal C_BankStatement:
      | Identifier | C_BP_BankAccount_ID |
      | kb         | cashAcct            |



# ############################################################################################################################################
# ############################################################################################################################################
# ############################################################################################################################################
  @from:cucumber
  Scenario: TC26: the day of a Kassenbuch with lines cannot be changed (23:59 to 23:59 of the next day)
    And a new cash bank account cashAcct in EUR exists
    And metasfresh contains C_BankStatement:
      | Identifier | C_BP_BankAccount_ID | StatementDate       |
      | kb         | cashAcct            | 2026-12-04T23:59:00 |
    And metasfresh contains C_BankStatementLines:
      | Identifier | C_BankStatement_ID | StmtAmt | C_ValidCombination_ID |
      | kbl        | kb                 | -23.00  | expense               |
    When the C_BankStatement kb is updated expecting error code CASH_JOURNAL_BOX_DAY_FIXED:
      | StatementDate       |
      | 2026-12-05T23:59:00 |
    Then validate cash journal C_BankStatement:
      | Identifier | StatementDate       |
      | kb         | 2026-12-04T23:59:00 |



# ############################################################################################################################################
# ############################################################################################################################################
# ############################################################################################################################################
  @from:cucumber
  Scenario: TC26: the time of day of a Kassenbuch with lines can be changed
    And a new cash bank account cashAcct in EUR exists
    And metasfresh contains C_BankStatement:
      | Identifier | C_BP_BankAccount_ID | StatementDate       |
      | kb         | cashAcct            | 2026-12-04T23:59:00 |
    And metasfresh contains C_BankStatementLines:
      | Identifier | C_BankStatement_ID | StmtAmt | C_ValidCombination_ID |
      | kbl        | kb                 | -23.00  | expense               |
    When the C_BankStatement kb is updated:
      | StatementDate       |
      | 2026-12-04T23:58:00 |
    Then validate cash journal C_BankStatement:
      | Identifier | StatementDate       |
      | kb         | 2026-12-04T23:58:00 |



# ############################################################################################################################################
# ############################################################################################################################################
# ############################################################################################################################################
  @from:cucumber
  Scenario: TC26: a Kassenbuch without lines can change its cash box and its day
    And a new cash bank account cashAcct in EUR exists
    And a new cash bank account otherAcct in EUR exists
    And metasfresh contains C_BankStatement:
      | Identifier | C_BP_BankAccount_ID | StatementDate       |
      | kb         | cashAcct            | 2026-12-04T23:59:00 |
    When the C_BankStatement kb is updated:
      | C_BP_BankAccount_ID | StatementDate       |
      | otherAcct           | 2026-12-05T08:00:00 |
    Then validate cash journal C_BankStatement:
      | Identifier | C_BP_BankAccount_ID | StatementDate       |
      | kb         | otherAcct           | 2026-12-05T08:00:00 |



# ############################################################################################################################################
# ############################################################################################################################################
# ############################################################################################################################################
  @from:cucumber
  Scenario: TC26: reversing a cash payment books the reversal into the same draft Kassenbuch (net 0)
    And a new cash bank account cashAcct in EUR exists
    And metasfresh contains C_BPartners without locations:
      | Identifier | IsCustomer | IsVendor |
      | customer   | Y          | N        |
    And metasfresh contains C_Payment
      | Identifier | C_BPartner_ID | PayAmt    | IsReceipt | C_BP_BankAccount_ID | DateTrx    |
      | P          | customer      | 23.00 EUR | true      | cashAcct            | 2026-12-04 |
    When the payment identified by P is completed
    And the payment identified by P is reversed with a reversal identified by P_rev
    Then the cash journals of bank account cashAcct on 2026-12-04 are:
      | Identifier | DocStatus |
      | kb         | DR        |
    And load C_BankStatementLine
      | C_BankStatement_ID.Identifier | Line | C_BankStatementLine_ID.Identifier |
      | kb                            | 10   | kbl                               |
      | kb                            | 20   | kbl_rev                           |
    And validate cash journal C_BankStatementLines:
      | Identifier | StmtAmt | C_Payment_ID |
      | kbl        | 23.00   | P            |
      | kbl_rev    | -23.00  | P_rev        |
    And validate cash journal C_BankStatement:
      | Identifier | StatementDifference |
      | kb         | 0                   |



# ############################################################################################################################################
# ############################################################################################################################################
# ############################################################################################################################################
  @from:cucumber
  Scenario: TC26: moving a Kassenbuch with lines onto a day with another Kassenbuch is refused as fixed day (not as duplicate day)
    And a new cash bank account cashAcct in EUR exists
    And metasfresh contains C_BankStatement:
      | Identifier | C_BP_BankAccount_ID | StatementDate       |
      | kb         | cashAcct            | 2026-12-04T23:59:00 |
      | kb5        | cashAcct            | 2026-12-05T08:00:00 |
    And metasfresh contains C_BankStatementLines:
      | Identifier | C_BankStatement_ID | StmtAmt | C_ValidCombination_ID |
      | kbl        | kb                 | -23.00  | expense               |
    When the C_BankStatement kb is updated expecting error code CASH_JOURNAL_BOX_DAY_FIXED:
      | StatementDate       |
      | 2026-12-05T10:00:00 |
    Then validate cash journal C_BankStatement:
      | Identifier | StatementDate       |
      | kb         | 2026-12-04T23:59:00 |
