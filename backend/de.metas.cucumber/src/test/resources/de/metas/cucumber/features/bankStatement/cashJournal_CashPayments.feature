@from:cucumber
@allure.label.epic:E0220_Financial
@allure.label.feature:F00963_Bank_Statement
@ghActions:run_on_executor5
Feature: Cash journal - cash payments and the day's Kassenbuch
## A completed cash payment lands in the draft Kassenbuch of its day (day of DateTrx in the organisation's time zone), or creates one.
## - A day whose Kassenbuch is already completed takes no further cash payment: completing the payment is refused and the payment stays a draft.
## - A voided Kassenbuch frees its day again.
## - The day is the calendar day, not a 24h window: a payment of the next day never lands in a Kassenbuch of 23:59.
## - Each scenario creates its own cash bank account.

  Background:
    Given infrastructure and metasfresh are running
    And set sys config boolean value true for sys config SKIP_WP_PROCESSOR_FOR_AUTOMATION
    And the existing user with login 'metasfresh' receives a random a API token for the existing role with name 'WebUI'
    And metasfresh has date and time 2026-12-04T10:00:00+01:00[Europe/Berlin]
    And metasfresh contains C_BPartners without locations:
      | Identifier | IsCustomer | IsVendor |
      | customer   | Y          | N        |



# ############################################################################################################################################
# ############################################################################################################################################
# ############################################################################################################################################
  @from:cucumber
  Scenario: TC17: a cash payment for a completed day is refused; after the Kassenbuch is voided it is booked into a new one
    Given a new cash bank account cashAcct in EUR exists
    And metasfresh contains C_BankStatement:
      | Identifier | C_BP_BankAccount_ID | StatementDate       | BeginningBalance |
      | kb         | cashAcct            | 2026-12-04T10:00:00 | 512.00           |
    And metasfresh contains C_BankStatementLines:
      | Identifier | C_BankStatement_ID | StmtAmt |
      | kb_l       | kb                 | -23.00  |
    And the C_BankStatement kb is completed
    And metasfresh contains C_Payment
      | Identifier | C_BPartner_ID | PayAmt   | IsReceipt | C_BP_BankAccount_ID | DateTrx    |
      | P          | customer      | 5.00 EUR | true      | cashAcct            | 2026-12-04 |
    When the payment identified by P is completed expecting error code CASH_JOURNAL_DAY_COMPLETED
    Then validate payments
      | C_Payment_ID | DocStatus |
      | P            | DR        |
    And the cash journals of bank account cashAcct on 2026-12-04 are:
      | Identifier | DocStatus |
      | kb         | CO        |
    When the C_BankStatement kb is voided
    And the payment identified by P is completed
    Then validate payments
      | C_Payment_ID | DocStatus |
      | P            | CO        |
    And the cash journals of bank account cashAcct on 2026-12-04 are:
      | Identifier | DocStatus |
      | kbNew      | DR        |
    And the only line of C_BankStatement kbNew is loaded as kbNew_l
    And validate cash journal C_BankStatementLines:
      | Identifier | C_Payment_ID | StmtAmt |
      | kbNew_l    | P            | 5.00    |



# ############################################################################################################################################
# ############################################################################################################################################
# ############################################################################################################################################
  @from:cucumber
  Scenario: TC18: a cash payment for a day with a draft Kassenbuch is booked into that draft
    Given a new cash bank account cashAcct in EUR exists
    And metasfresh contains C_BankStatement:
      | Identifier | C_BP_BankAccount_ID | StatementDate       | BeginningBalance |
      | kb         | cashAcct            | 2026-12-04T10:00:00 | 512.00           |
    And metasfresh contains C_Payment
      | Identifier | C_BPartner_ID | PayAmt   | IsReceipt | C_BP_BankAccount_ID | DateTrx    |
      | P          | customer      | 5.00 EUR | true      | cashAcct            | 2026-12-04 |
    When the payment identified by P is completed
    Then the cash journals of bank account cashAcct on 2026-12-04 are:
      | Identifier | DocStatus |
      | kbFound    | DR        |
    And the only line of C_BankStatement kbFound is loaded as kbFound_l
    And validate cash journal C_BankStatementLines:
      | Identifier | C_Payment_ID | StmtAmt |
      | kbFound_l  | P            | 5.00    |



# ############################################################################################################################################
# ############################################################################################################################################
# ############################################################################################################################################
  @from:cucumber
  Scenario: Review Focus 4: a payment of the next day does not land in a late-evening Kassenbuch
    Given a new cash bank account cashAcct in EUR exists
    And metasfresh contains C_BankStatement:
      | Identifier | C_BP_BankAccount_ID | StatementDate       | BeginningBalance |
      | kb         | cashAcct            | 2026-12-04T23:59:00 | 512.00           |
    And metasfresh contains C_Payment
      | Identifier | C_BPartner_ID | PayAmt   | IsReceipt | C_BP_BankAccount_ID | DateTrx    |
      | P          | customer      | 5.00 EUR | true      | cashAcct            | 2026-12-05 |
    When the payment identified by P is completed
    Then the cash journals of bank account cashAcct on 2026-12-05 are:
      | Identifier | DocStatus |
      | kbNext     | DR        |
    And the cash journals of bank account cashAcct on 2026-12-04 are:
      | Identifier | DocStatus |
      | kb         | DR        |
    And validate cash journal C_BankStatement:
      | Identifier | StatementDate       |
      | kbNext     | 2026-12-05T00:00:00 |
