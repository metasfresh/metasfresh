@from:cucumber
@allure.label.epic:E0220_Financial
@allure.label.feature:F00963_Bank_Statement
@ghActions:run_on_executor5
Feature: Cash journal - completion re-checks the tax, marks account (Konto) lines reconciled, void reverses the posting
## - The SOPOType of a tax can be changed after a line was saved, so completing re-checks the tax direction of every account line and refuses the journal.
## - Completing marks an account line reconciled: there is no payment or bank transfer to reconcile it with, and the reconcile actions only take open lines.
## - Voiding deletes the facts and does not re-check the tax, so a journal stays voidable after the tax was changed.

  Background:
    Given infrastructure and metasfresh are running
    And Clear previous Tax Declaration documents
    And set sys config boolean value true for sys config SKIP_WP_PROCESSOR_FOR_AUTOMATION
    And the existing user with login 'metasfresh' receives a random a API token for the existing role with name 'WebUI'
    And metasfresh has date and time 2026-12-04T10:00:00+01:00[Europe/Berlin]
    And documents are accounted immediately
    And a 1:1 "EUR" <-> "CHF" conversion rate is in place between "2026-12-01" and "2026-12-31"
    And load C_AcctSchema:
      | C_AcctSchema_ID | Name                  |
      | acctSchema      | metas fresh UN/34 CHF |
    And metasfresh contains organization bank accounts
      | Identifier | C_Currency_ID | IsCashBank |
      | cashAcct   | EUR           | Y          |
    And metasfresh contains new C_ElementValues:
      | Identifier | AccountType |
      | expense    | E           |
      | revenue    | R           |
      | inVat      | A           |
      | outVat     | L           |
    And metasfresh contains C_TaxCategory
      | Identifier |
      | taxCat     |
    And metasfresh contains C_Tax
      | Identifier | C_TaxCategory_ID | Rate | C_Country_ID.CountryCode | To_Country_ID.CountryCode | SOPOType | IsTaxExempt |
      | taxP19     | taxCat           | 19   | DE                       | DE                        | P        | N           |
      | taxS19     | taxCat           | 19   | DE                       | DE                        | S        | N           |
      | taxB19     | taxCat           | 19   | DE                       | DE                        | B        | N           |
      | taxP0      | taxCat           | 0    | DE                       | DE                        | P        | Y           |
    And metasfresh contains C_VAT_Codes:
      | Identifier | C_Tax_ID | IsSOTrx | AmountType |
      | p_net      | taxP19   | N       | N          |
      | p_tax      | taxP19   | N       | T          |
      | s_net      | taxS19   | Y       | N          |
      | s_tax      | taxS19   | Y       | T          |
      | s_net_b    | taxB19   | Y       | N          |
      | s_tax_b    | taxB19   | Y       | T          |
      | p0_net     | taxP0    | N       | N          |
    And the VAT accounts of tax "taxP19" are:
      | T_Due_Acct | T_Credit_Acct |
      | outVat     | inVat         |
    And the VAT accounts of tax "taxS19" are:
      | T_Due_Acct | T_Credit_Acct |
      | outVat     | inVat         |
    And the VAT accounts of tax "taxB19" are:
      | T_Due_Acct | T_Credit_Acct |
      | outVat     | inVat         |
    And metasfresh contains C_BankStatement:
      | Identifier | C_BP_BankAccount_ID | StatementDate       | BeginningBalance |
      | kb         | cashAcct            | 2026-12-04T23:59:00 | 512.00           |



# ############################################################################################################################################
# ############################################################################################################################################
# ############################################################################################################################################
  @from:cucumber
  Scenario: completing is refused if the tax was changed to the other direction after the line was saved
    Given metasfresh contains C_BankStatementLines:
      | Identifier | C_BankStatement_ID | StmtAmt | C_ValidCombination_ID | C_Tax_ID |
      | kbl        | kb                 | -23.00  | expense               | taxP19   |
    And update C_Tax:
      | Identifier | SOPOType |
      | taxP19     | S        |
    When the C_BankStatement kb is completed expecting error code CASH_JOURNAL_TAX_DIRECTION_ON_COMPLETE
    Then validate cash journal C_BankStatement:
      | Identifier | BeginningBalance | EndingBalance | DocStatus |
      | kb         | 512.00           | 489.00        | DR        |
    And validate cash journal C_BankStatementLines:
      | Identifier | IsReconciled |
      | kbl        | N            |
    And no Fact_Acct records exist for documents kb



# ############################################################################################################################################
# ############################################################################################################################################
# ############################################################################################################################################
  @from:cucumber
  Scenario: completing marks the account line reconciled and the reconcile actions do not offer it
    Given metasfresh contains C_BankStatementLines:
      | Identifier | C_BankStatement_ID | StmtAmt | C_ValidCombination_ID | C_Tax_ID |
      | kbl        | kb                 | -23.00  | expense               | taxP19   |
    And validate cash journal C_BankStatementLines:
      | Identifier | IsReconciled |
      | kbl        | N            |
    When the C_BankStatement kb is completed
    Then validate cash journal C_BankStatement:
      | Identifier | DocStatus |
      | kb         | CO        |
    And validate cash journal C_BankStatementLines:
      | Identifier | IsReconciled |
      | kbl        | Y            |
    And C_BankStatementLine kbl is not offered as open for reconciliation



# ############################################################################################################################################
# ############################################################################################################################################
# ############################################################################################################################################
  @from:cucumber
  Scenario: voiding a completed and posted cash journal deletes its facts
    Given metasfresh contains C_BankStatementLines:
      | Identifier | C_BankStatement_ID | StmtAmt | C_ValidCombination_ID | C_Tax_ID |
      | kbl        | kb                 | -23.00  | expense               | taxP19   |
    And the C_BankStatement kb is completed
    And Fact_Acct records are matching
      | AccountConceptualName | Account_ID | AmtSourceDr | AmtSourceCr | Record_ID | C_Tax_ID | C_VAT_Code_ID | VATCodeAmountType |
      | B_Asset_Acct          |            |             | 23 EUR      | kb        | -        | -             | -                 |
      | *                     | expense    | 19.33 EUR   |             | kb        | taxP19   | p_net         | N                 |
      | *                     | inVat      | 3.67 EUR    |             | kb        | taxP19   | p_tax         | T                 |
    When the C_BankStatement kb is voided
    Then validate cash journal C_BankStatement:
      | Identifier | StatementDifference | DocStatus |
      | kb         | 0.00                | VO        |
    And no Fact_Acct records are found for documents kb



# ############################################################################################################################################
# ############################################################################################################################################
# ############################################################################################################################################
  @from:cucumber
  Scenario: voiding is not blocked by a tax that was changed to the other direction after completion
    Given metasfresh contains C_BankStatementLines:
      | Identifier | C_BankStatement_ID | StmtAmt | C_ValidCombination_ID | C_Tax_ID |
      | kbl        | kb                 | -23.00  | expense               | taxP19   |
    And the C_BankStatement kb is completed
    And Fact_Acct records are matching
      | AccountConceptualName | Account_ID | AmtSourceDr | AmtSourceCr | Record_ID | C_Tax_ID | C_VAT_Code_ID | VATCodeAmountType |
      | B_Asset_Acct          |            |             | 23 EUR      | kb        | -        | -             | -                 |
      | *                     | expense    | 19.33 EUR   |             | kb        | taxP19   | p_net         | N                 |
      | *                     | inVat      | 3.67 EUR    |             | kb        | taxP19   | p_tax         | T                 |
    And update C_Tax:
      | Identifier | SOPOType |
      | taxP19     | S        |
    When the C_BankStatement kb is voided
    Then validate cash journal C_BankStatement:
      | Identifier | StatementDifference | DocStatus |
      | kb         | 0.00                | VO        |
    And no Fact_Acct records are found for documents kb
