@from:cucumber
@allure.label.epic:E0220_Financial
@allure.label.feature:F00963_Bank_Statement
@ghActions:run_on_executor5
Feature: Cash journal - cash payment dated into a gap day
## A cash payment creates the Kassenbuch of its day. It is refused when a later active Kassenbuch of the same cash box exists that is dated today or earlier:
## the day lies in a gap between two Kassenbuecher and a new one would break the balance chain.
## - A later Kassenbuch dated in the future (saved early) does not block; neither does a voided one.
## - Creating a gap-day Kassenbuch by hand stays possible; only the cash payment is refused.
## - Completing a Kassenbuch does not refill the BeginningBalance of an already saved later one.
## - Each scenario creates its own cash bank account.

  Background:
    Given infrastructure and metasfresh are running
    And set sys config boolean value true for sys config SKIP_WP_PROCESSOR_FOR_AUTOMATION
    And the existing user with login 'metasfresh' receives a random a API token for the existing role with name 'WebUI'
    And metasfresh contains C_BPartners without locations:
      | Identifier | IsCustomer | IsVendor |
      | customer   | Y          | N        |



# ############################################################################################################################################
# ############################################################################################################################################
# ############################################################################################################################################
  @from:cucumber
  Scenario: TC25: a cash payment dated into a gap day is refused, a payment of today is booked after the latest Kassenbuch
    And metasfresh has date and time 2026-12-06T10:00:00+01:00[Europe/Berlin]
    And a new cash bank account cashAcct in EUR exists
    And metasfresh contains C_BankStatement:
      | Identifier | C_BP_BankAccount_ID | StatementDate       | BeginningBalance |
      | kb03       | cashAcct            | 2026-12-03T10:00:00 | 512.00           |
    And metasfresh contains C_BankStatementLines:
      | Identifier | C_BankStatement_ID | StmtAmt |
      | kb03_l     | kb03               | -23.00  |
    And the C_BankStatement kb03 is completed
    And metasfresh contains C_BankStatement:
      | Identifier | C_BP_BankAccount_ID | StatementDate       | BeginningBalance |
      | kb05       | cashAcct            | 2026-12-05T10:00:00 | 489.00           |
    And metasfresh contains C_BankStatementLines:
      | Identifier | C_BankStatement_ID | StmtAmt |
      | kb05_l     | kb05               | 11.00   |
    And the C_BankStatement kb05 is completed
    And metasfresh contains C_Payment
      | Identifier | C_BPartner_ID | PayAmt   | IsReceipt | C_BP_BankAccount_ID | DateTrx    |
      | P04        | customer      | 5.00 EUR | true      | cashAcct            | 2026-12-04 |
    And metasfresh contains C_Payment
      | Identifier | C_BPartner_ID | PayAmt   | IsReceipt | C_BP_BankAccount_ID | DateTrx    |
      | P06        | customer      | 5.00 EUR | true      | cashAcct            | 2026-12-06 |
    When the completion of the payment identified by P04 is refused with error code CASH_JOURNAL_LATER_EXISTS naming:
      | C_BP_BankAccount_ID | LaterDay   | PaymentDay |
      | cashAcct            | 2026-12-05 | 2026-12-04 |
    Then validate payments
      | C_Payment_ID | DocStatus |
      | P04          | DR        |
    And the cash journals of bank account cashAcct on 2026-12-04 are:
      | Identifier | DocStatus |
    When the payment identified by P06 is completed
    Then the cash journals of bank account cashAcct on 2026-12-06 are:
      | Identifier | DocStatus |
      | kb06       | DR        |
    And validate cash journal C_BankStatement:
      | Identifier | BeginningBalance |
      | kb06       | 500.00           |


# ############################################################################################################################################
# ############################################################################################################################################
# ############################################################################################################################################
  @from:cucumber
  Scenario: TC25: a later Kassenbuch saved early (dated in the future) does not block the payment of today
    And metasfresh has date and time 2026-12-04T10:00:00+01:00[Europe/Berlin]
    And a new cash bank account cashAcct in EUR exists
    And metasfresh contains C_BankStatement:
      | Identifier | C_BP_BankAccount_ID | StatementDate       | BeginningBalance |
      | kb03       | cashAcct            | 2026-12-03T10:00:00 | 512.00           |
    And metasfresh contains C_BankStatementLines:
      | Identifier | C_BankStatement_ID | StmtAmt |
      | kb03_l     | kb03               | -23.00  |
    And the C_BankStatement kb03 is completed
    And metasfresh contains C_BankStatement:
      | Identifier | C_BP_BankAccount_ID | StatementDate       | BeginningBalance |
      | kb05       | cashAcct            | 2026-12-05T10:00:00 | 489.00           |
    And metasfresh contains C_BankStatementLines:
      | Identifier | C_BankStatement_ID | StmtAmt |
      | kb05_l     | kb05               | 11.00   |
    And metasfresh contains C_Payment
      | Identifier | C_BPartner_ID | PayAmt   | IsReceipt | C_BP_BankAccount_ID | DateTrx    |
      | P04        | customer      | 5.00 EUR | true      | cashAcct            | 2026-12-04 |
    When the payment identified by P04 is completed
    Then the cash journals of bank account cashAcct on 2026-12-04 are:
      | Identifier | DocStatus |
      | kb04       | DR        |


# ############################################################################################################################################
# ############################################################################################################################################
# ############################################################################################################################################
  @from:cucumber
  Scenario: TC25: a voided later Kassenbuch does not block the payment of the gap day
    And metasfresh has date and time 2026-12-06T10:00:00+01:00[Europe/Berlin]
    And a new cash bank account cashAcct in EUR exists
    And metasfresh contains C_BankStatement:
      | Identifier | C_BP_BankAccount_ID | StatementDate       | BeginningBalance |
      | kb03       | cashAcct            | 2026-12-03T10:00:00 | 512.00           |
    And metasfresh contains C_BankStatementLines:
      | Identifier | C_BankStatement_ID | StmtAmt |
      | kb03_l     | kb03               | -23.00  |
    And the C_BankStatement kb03 is completed
    And metasfresh contains C_BankStatement:
      | Identifier | C_BP_BankAccount_ID | StatementDate       | BeginningBalance |
      | kb05       | cashAcct            | 2026-12-05T10:00:00 | 489.00           |
    And metasfresh contains C_BankStatementLines:
      | Identifier | C_BankStatement_ID | StmtAmt |
      | kb05_l     | kb05               | 11.00   |
    And the C_BankStatement kb05 is completed
    And the C_BankStatement kb05 is voided
    And metasfresh contains C_Payment
      | Identifier | C_BPartner_ID | PayAmt   | IsReceipt | C_BP_BankAccount_ID | DateTrx    |
      | P04        | customer      | 5.00 EUR | true      | cashAcct            | 2026-12-04 |
    When the payment identified by P04 is completed
    Then validate payments
      | C_Payment_ID | DocStatus |
      | P04          | CO        |
    And the cash journals of bank account cashAcct on 2026-12-04 are:
      | Identifier | DocStatus |
      | kb04       | DR        |


# ############################################################################################################################################
# ############################################################################################################################################
# ############################################################################################################################################
  @from:cucumber
  Scenario: TC25: completing the Kassenbuch of the gap day leaves the early saved later one untouched
    And metasfresh has date and time 2026-12-04T10:00:00+01:00[Europe/Berlin]
    And a new cash bank account cashAcct in EUR exists
    And metasfresh contains C_BankStatement:
      | Identifier | C_BP_BankAccount_ID | StatementDate       | BeginningBalance |
      | kb03       | cashAcct            | 2026-12-03T10:00:00 | 512.00           |
    And metasfresh contains C_BankStatementLines:
      | Identifier | C_BankStatement_ID | StmtAmt |
      | kb03_l     | kb03               | -23.00  |
    And the C_BankStatement kb03 is completed
    And metasfresh contains C_BankStatement:
      | Identifier | C_BP_BankAccount_ID | StatementDate       | BeginningBalance |
      | kb05       | cashAcct            | 2026-12-05T23:59:00 | 489.00           |
    And metasfresh contains C_BankStatementLines:
      | Identifier | C_BankStatement_ID | StmtAmt |
      | kb05_l     | kb05               | 11.00   |
    And metasfresh contains C_Payment
      | Identifier | C_BPartner_ID | PayAmt   | IsReceipt | C_BP_BankAccount_ID | DateTrx    |
      | P04        | customer      | 5.00 EUR | true      | cashAcct            | 2026-12-04 |
    When the payment identified by P04 is completed
    Then the cash journals of bank account cashAcct on 2026-12-04 are:
      | Identifier | DocStatus |
      | kb04       | DR        |
    And validate cash journal C_BankStatement:
      | Identifier | BeginningBalance |
      | kb04       | 489.00           |
    When the C_BankStatement kb04 is completed
    Then validate cash journal C_BankStatement:
      | Identifier | BeginningBalance | DocStatus |
      | kb05       | 489.00           | DR        |
    When the C_BankStatement kb05 is updated:
      | StatementDate       |
      | 2026-12-05T23:59:00 |
    Then validate cash journal C_BankStatement:
      | Identifier | BeginningBalance |
      | kb05       | 489.00           |
    When the C_BankStatement kb05 is updated:
      | StatementDate       |
      | 2026-12-05T23:58:00 |
    Then validate cash journal C_BankStatement:
      | Identifier | BeginningBalance |
      | kb05       | 489.00           |

