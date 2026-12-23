@from:cucumber
@allure.label.epic:E0340_Invoicing
@allure.label.feature:F00700_Invoicing
@allure.label.feature:F00963_Bank_Statement
@ghActions:run_on_executor5
Feature: Cash journal - plain cash line without account
## A hand-entered cash journal (Kassenbuch) line without account posts cash against cash in transit.

  Background:
    Given infrastructure and metasfresh are running
    And set sys config boolean value true for sys config SKIP_WP_PROCESSOR_FOR_AUTOMATION
    And the existing user with login 'metasfresh' receives a random a API token for the existing role with name 'WebUI'
    And metasfresh has date and time 2026-12-04T10:00:00+01:00[Europe/Berlin]
    And documents are accounted immediately
    And load C_AcctSchema:
      | C_AcctSchema_ID | Name                  |
      | acctSchema      | metas fresh UN/34 CHF |
    And metasfresh contains organization bank accounts
      | Identifier | C_Currency_ID | IsCashBank |
      | cashAcct   | EUR           | Y          |



# ############################################################################################################################################
# ############################################################################################################################################
# ############################################################################################################################################
  @from:cucumber
  Scenario: plain cash line posts cash against cash in transit
    Given metasfresh contains C_BankStatement:
      | Identifier | C_BP_BankAccount_ID | StatementDate       | BeginningBalance |
      | kb         | cashAcct            | 2026-12-04T23:59:00 | 512.00           |
    And metasfresh contains C_BankStatementLines:
      | Identifier | C_BankStatement_ID | StmtAmt |
      | kbl        | kb                 | -23.00  |
    When the C_BankStatement kb is completed
    Then validate cash journal C_BankStatement:
      | Identifier | BeginningBalance | EndingBalance | StatementDifference | DocStatus |
      | kb         | 512.00           | 489.00        | -23.00              | CO        |
    And Fact_Acct records are matching
      | AccountConceptualName | AmtSourceDr | AmtSourceCr | Record_ID | C_Tax_ID | C_VAT_Code_ID |
      | B_Asset_Acct          |             | 23 EUR      | kb        | -        | -             |
      | B_InTransit_Acct      | 23 EUR      |             | kb        | -        | -             |
    And no C_Payment exists for C_BankStatementLine kbl



# ############################################################################################################################################
# ############################################################################################################################################
# ############################################################################################################################################
  @from:cucumber
  Scenario: plain cash-in line posts cash in transit against cash
    Given metasfresh contains C_BankStatement:
      | Identifier | C_BP_BankAccount_ID | StatementDate       | BeginningBalance |
      | kb         | cashAcct            | 2026-12-04T23:59:00 | 512.00           |
    And metasfresh contains C_BankStatementLines:
      | Identifier | C_BankStatement_ID | StmtAmt |
      | kbl        | kb                 | 23.00   |
    When the C_BankStatement kb is completed
    Then validate cash journal C_BankStatement:
      | Identifier | BeginningBalance | EndingBalance | StatementDifference | DocStatus |
      | kb         | 512.00           | 535.00        | 23.00               | CO        |
    And Fact_Acct records are matching
      | AccountConceptualName | AmtSourceDr | AmtSourceCr | Record_ID | C_Tax_ID | C_VAT_Code_ID |
      | B_Asset_Acct          | 23 EUR      |             | kb        | -        | -             |
      | B_InTransit_Acct      |             | 23 EUR      | kb        | -        | -             |
    And no C_Payment exists for C_BankStatementLine kbl
