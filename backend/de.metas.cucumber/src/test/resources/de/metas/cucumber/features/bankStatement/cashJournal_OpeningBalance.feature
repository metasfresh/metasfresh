@from:cucumber
@allure.label.epic:E0220_Financial
@allure.label.feature:F00963_Bank_Statement
@ghActions:run_on_executor5
Feature: Cash journal - opening balance of a Kassenbuch created by a cash payment
## A Kassenbuch created by a cash payment starts with the ending balance of the latest earlier active Kassenbuch of the same cash box.
## - Earlier means a StatementDate before the day of the payment (organisation time zone); voided and reversed Kassenbuecher never count.
## - A draft source counts with its current ending balance; the draft-first order of the one-per-day check plays no role here.
## - A cash box without an earlier Kassenbuch starts with 0. A Kassenbuch that already exists is never refilled.
## - Reversed (RE) Kassenbuecher are not tested: a Kassenbuch cannot be reversed (reactivate/reverse are unsupported), so RE is covered by the query filter only.
## - Each scenario creates its own cash bank accounts.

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
  Scenario: TC22: the opening balance is the ending balance of the latest earlier Kassenbuch
    Given a new cash bank account cashAcct in EUR exists
    And metasfresh contains C_BankStatement:
      | Identifier | C_BP_BankAccount_ID | StatementDate       | BeginningBalance |
      | kb         | cashAcct            | 2026-12-04T10:00:00 | 512.00           |
    And metasfresh contains C_BankStatementLines:
      | Identifier | C_BankStatement_ID | StmtAmt |
      | kb_l       | kb                 | -23.00  |
    And the C_BankStatement kb is completed
    And validate cash journal C_BankStatement:
      | Identifier | EndingBalance | DocStatus |
      | kb         | 489.00        | CO        |
    And metasfresh contains C_Payment
      | Identifier | C_BPartner_ID | PayAmt   | IsReceipt | C_BP_BankAccount_ID | DateTrx    |
      | P          | customer      | 5.00 EUR | true      | cashAcct            | 2026-12-05 |
    When the payment identified by P is completed
    Then the cash journals of bank account cashAcct on 2026-12-05 are:
      | Identifier | DocStatus |
      | kbNew      | DR        |
    And validate cash journal C_BankStatement:
      | Identifier | BeginningBalance |
      | kbNew      | 489.00           |



# ############################################################################################################################################
# ############################################################################################################################################
# ############################################################################################################################################
  @from:cucumber
  Scenario: TC23: a voided latest earlier Kassenbuch is skipped, the one before it counts
    Given a new cash bank account cashAcct in EUR exists
    And metasfresh contains C_BankStatement:
      | Identifier | C_BP_BankAccount_ID | StatementDate       | BeginningBalance |
      | kb1        | cashAcct            | 2026-12-02T10:00:00 | 512.00           |
    And metasfresh contains C_BankStatementLines:
      | Identifier | C_BankStatement_ID | StmtAmt |
      | kb1_l      | kb1                | -23.00  |
    And the C_BankStatement kb1 is completed
    And metasfresh contains C_BankStatement:
      | Identifier | C_BP_BankAccount_ID | StatementDate       | BeginningBalance |
      | kb2        | cashAcct            | 2026-12-03T10:00:00 | 489.00           |
    And metasfresh contains C_BankStatementLines:
      | Identifier | C_BankStatement_ID | StmtAmt |
      | kb2_l      | kb2                | 100.00  |
    And the C_BankStatement kb2 is completed
    And the C_BankStatement kb2 is voided
    And metasfresh contains C_Payment
      | Identifier | C_BPartner_ID | PayAmt   | IsReceipt | C_BP_BankAccount_ID | DateTrx    |
      | P          | customer      | 5.00 EUR | true      | cashAcct            | 2026-12-05 |
    When the payment identified by P is completed
    Then the cash journals of bank account cashAcct on 2026-12-05 are:
      | Identifier | DocStatus |
      | kbNew      | DR        |
    And validate cash journal C_BankStatement:
      | Identifier | BeginningBalance |
      | kbNew      | 489.00           |



# ############################################################################################################################################
# ############################################################################################################################################
# ############################################################################################################################################
  @from:cucumber
  Scenario: TC23: a Kassenbuch of a later day is not the source
    Given a new cash bank account cashAcct in EUR exists
    And metasfresh contains C_BankStatement:
      | Identifier | C_BP_BankAccount_ID | StatementDate       | BeginningBalance |
      | kb         | cashAcct            | 2026-12-04T10:00:00 | 512.00           |
    And metasfresh contains C_BankStatementLines:
      | Identifier | C_BankStatement_ID | StmtAmt |
      | kb_l       | kb                 | -23.00  |
    And the C_BankStatement kb is completed
    And metasfresh contains C_BankStatement:
      | Identifier | C_BP_BankAccount_ID | StatementDate       | BeginningBalance |
      | kbLater    | cashAcct            | 2026-12-06T10:00:00 | 1000.00          |
    And metasfresh contains C_BankStatementLines:
      | Identifier | C_BankStatement_ID | StmtAmt |
      | kbLater_l  | kbLater            | 5.00    |
    And metasfresh contains C_Payment
      | Identifier | C_BPartner_ID | PayAmt   | IsReceipt | C_BP_BankAccount_ID | DateTrx    |
      | P          | customer      | 5.00 EUR | true      | cashAcct            | 2026-12-05 |
    When the payment identified by P is completed
    Then the cash journals of bank account cashAcct on 2026-12-05 are:
      | Identifier | DocStatus |
      | kbNew      | DR        |
    And validate cash journal C_BankStatement:
      | Identifier | BeginningBalance |
      | kbNew      | 489.00           |



# ############################################################################################################################################
# ############################################################################################################################################
# ############################################################################################################################################
  @from:cucumber
  Scenario: TC23: the first Kassenbuch of a cash box starts with 0
    Given a new cash bank account cashAcct in EUR exists
    And metasfresh contains C_Payment
      | Identifier | C_BPartner_ID | PayAmt   | IsReceipt | C_BP_BankAccount_ID | DateTrx    |
      | P          | customer      | 5.00 EUR | true      | cashAcct            | 2026-12-05 |
    When the payment identified by P is completed
    Then the cash journals of bank account cashAcct on 2026-12-05 are:
      | Identifier | DocStatus |
      | kbNew      | DR        |
    And validate cash journal C_BankStatement:
      | Identifier | BeginningBalance |
      | kbNew      | 0                |



# ############################################################################################################################################
# ############################################################################################################################################
# ############################################################################################################################################
  @from:cucumber
  Scenario: TC23: the Kassenbuch of another cash box is never the source
    Given a new cash bank account cashAcct in EUR exists
    And a new cash bank account otherAcct in EUR exists
    And metasfresh contains C_BankStatement:
      | Identifier | C_BP_BankAccount_ID | StatementDate       | BeginningBalance |
      | kbOther    | otherAcct           | 2026-12-04T10:00:00 | 512.00           |
    And metasfresh contains C_BankStatementLines:
      | Identifier | C_BankStatement_ID | StmtAmt |
      | kbOther_l  | kbOther            | -23.00  |
    And the C_BankStatement kbOther is completed
    And metasfresh contains C_Payment
      | Identifier | C_BPartner_ID | PayAmt   | IsReceipt | C_BP_BankAccount_ID | DateTrx    |
      | P          | customer      | 5.00 EUR | true      | cashAcct            | 2026-12-05 |
    When the payment identified by P is completed
    Then the cash journals of bank account cashAcct on 2026-12-05 are:
      | Identifier | DocStatus |
      | kbNew      | DR        |
    And validate cash journal C_BankStatement:
      | Identifier | BeginningBalance |
      | kbNew      | 0                |



# ############################################################################################################################################
# ############################################################################################################################################
# ############################################################################################################################################
  @from:cucumber
  Scenario: TC23: completing or changing an earlier Kassenbuch afterwards does not change the later one
    Given a new cash bank account cashAcct in EUR exists
    And metasfresh contains C_BankStatement:
      | Identifier | C_BP_BankAccount_ID | StatementDate       | BeginningBalance |
      | kb         | cashAcct            | 2026-12-04T10:00:00 | 100.00           |
    And metasfresh contains C_BankStatementLines:
      | Identifier | C_BankStatement_ID | StmtAmt |
      | kb_l       | kb                 | 20.00   |
    And metasfresh contains C_Payment
      | Identifier | C_BPartner_ID | PayAmt   | IsReceipt | C_BP_BankAccount_ID | DateTrx    |
      | P          | customer      | 5.00 EUR | true      | cashAcct            | 2026-12-05 |
    When the payment identified by P is completed
    Then the cash journals of bank account cashAcct on 2026-12-05 are:
      | Identifier | DocStatus |
      | kbNew      | DR        |
    And validate cash journal C_BankStatement:
      | Identifier | BeginningBalance |
      | kbNew      | 120.00           |
    And metasfresh contains C_BankStatementLines:
      | Identifier | C_BankStatement_ID | StmtAmt |
      | kb_l2      | kb                 | 30.00   |
    And the C_BankStatement kb is completed
    Then validate cash journal C_BankStatement:
      | Identifier | EndingBalance |
      | kb         | 150.00        |
    And validate cash journal C_BankStatement:
      | Identifier | BeginningBalance |
      | kbNew      | 120.00           |



# ############################################################################################################################################
# ############################################################################################################################################
# ############################################################################################################################################
  @from:cucumber
  Scenario: TC23: a draft source counts with its current ending balance
    Given a new cash bank account cashAcct in EUR exists
    And metasfresh contains C_BankStatement:
      | Identifier | C_BP_BankAccount_ID | StatementDate       | BeginningBalance |
      | kb         | cashAcct            | 2026-12-04T10:00:00 | 200.00           |
    And metasfresh contains C_BankStatementLines:
      | Identifier | C_BankStatement_ID | StmtAmt |
      | kb_l       | kb                 | 100.00  |
    And metasfresh contains C_Payment
      | Identifier | C_BPartner_ID | PayAmt   | IsReceipt | C_BP_BankAccount_ID | DateTrx    |
      | P          | customer      | 5.00 EUR | true      | cashAcct            | 2026-12-05 |
    When the payment identified by P is completed
    Then the cash journals of bank account cashAcct on 2026-12-05 are:
      | Identifier | DocStatus |
      | kbNew      | DR        |
    And validate cash journal C_BankStatement:
      | Identifier | BeginningBalance |
      | kbNew      | 300.00           |



# ############################################################################################################################################
# ############################################################################################################################################
# ############################################################################################################################################
  @from:cucumber
  Scenario: TC23: an older draft and a newer completed earlier Kassenbuch: the newer completed one is the source
    Given a new cash bank account cashAcct in EUR exists
    And metasfresh contains C_BankStatement:
      | Identifier | C_BP_BankAccount_ID | StatementDate       | BeginningBalance |
      | kbDraft    | cashAcct            | 2026-12-01T10:00:00 | 200.00           |
    And metasfresh contains C_BankStatementLines:
      | Identifier | C_BankStatement_ID | StmtAmt |
      | kbDraft_l  | kbDraft            | 100.00  |
    And metasfresh contains C_BankStatement:
      | Identifier | C_BP_BankAccount_ID | StatementDate       | BeginningBalance |
      | kbDone     | cashAcct            | 2026-12-03T10:00:00 | 500.00           |
    And metasfresh contains C_BankStatementLines:
      | Identifier | C_BankStatement_ID | StmtAmt |
      | kbDone_l   | kbDone             | 12.00   |
    And the C_BankStatement kbDone is completed
    And metasfresh contains C_Payment
      | Identifier | C_BPartner_ID | PayAmt   | IsReceipt | C_BP_BankAccount_ID | DateTrx    |
      | P          | customer      | 5.00 EUR | true      | cashAcct            | 2026-12-04 |
    When the payment identified by P is completed
    Then the cash journals of bank account cashAcct on 2026-12-04 are:
      | Identifier | DocStatus |
      | kbNew      | DR        |
    And validate cash journal C_BankStatement:
      | Identifier | BeginningBalance |
      | kbNew      | 512.00           |



# ############################################################################################################################################
# ############################################################################################################################################
# ############################################################################################################################################
  @from:cucumber
  Scenario: TC23: a payment on a normal bank account creates no Kassenbuch
    Given a new normal bank account bankAcct in EUR exists
    And metasfresh contains C_Payment
      | Identifier | C_BPartner_ID | PayAmt   | IsReceipt | C_BP_BankAccount_ID | DateTrx    |
      | P          | customer      | 5.00 EUR | true      | bankAcct            | 2026-12-05 |
    When the payment identified by P is completed
    Then the cash journals of bank account bankAcct on 2026-12-05 are:
      | Identifier | DocStatus |

