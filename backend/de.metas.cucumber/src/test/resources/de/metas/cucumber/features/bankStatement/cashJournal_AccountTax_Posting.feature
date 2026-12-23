@from:cucumber
@allure.label.epic:E0340_Invoicing
@allure.label.feature:F00700_Invoicing
@allure.label.feature:F00963_Bank_Statement
@ghActions:run_on_executor5
Feature: Cash journal - posting of a line with account (Konto) and tax (Steuer)
## A cash journal (Kassenbuch) line with an account posts cash against the net amount on that account and the tax on the VAT account of the tax,
## each leg with the tax and its VAT code, so the line appears on the VAT return (Steuererklaerung).
## - The VAT direction comes only from the sign of the line: a cash out is a purchase (input VAT), a cash in is a sales (output VAT), whatever the SOPOType of the tax.
## - The amount of the line is the gross amount; the tax is calculated out of it. A line without a tax posts cash against the full amount on the account.
## - The "Fact_Acct records are matching" step fails for a fact that is not listed, so each scenario also asserts what is NOT booked (no cash in transit, no exchange gain / loss, no tax leg).
## - The accounting schema is in CHF; a 1:1 rate makes the amounts of the VAT return (accounting currency) equal to those of the document (EUR).
## - VAT return amounts are debit minus credit, as in tax_declaration.feature: purchase legs are positive, sales legs negative.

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
  Scenario: reference case: cash out with expense account and 19 % input VAT
    Given metasfresh contains C_BankStatementLines:
      | Identifier | C_BankStatement_ID | StmtAmt | C_ValidCombination_ID | C_Tax_ID |
      | kbl        | kb                 | -23.00  | expense               | taxP19   |
    When the C_BankStatement kb is completed
    Then validate cash journal C_BankStatement:
      | Identifier | BeginningBalance | EndingBalance | StatementDifference | DocStatus |
      | kb         | 512.00           | 489.00        | -23.00              | CO        |
    And Fact_Acct records are matching
      | AccountConceptualName | Account_ID | AmtSourceDr | AmtSourceCr | Record_ID | C_Tax_ID | C_VAT_Code_ID | VATCodeAmountType |
      | B_Asset_Acct          |            |             | 23 EUR      | kb        | -        | -             | -                 |
      | *                     | expense    | 19.33 EUR   |             | kb        | taxP19   | p_net         | N                 |
      | *                     | inVat      | 3.67 EUR    |             | kb        | taxP19   | p_tax         | T                 |
    And no C_Payment exists for C_BankStatementLine kbl
    And metasfresh contains C_TaxDeclaration:
      | Identifier | C_AcctSchema_ID | Date       |
      | td1        | acctSchema      | 2026-12-31 |
    When the tax declaration 'td1' is built
    Then the C_TaxDeclarationAcct for declaration 'td1' contains entries for documents:
      | Record_ID | VATCode | AmountType | Amount |
      | kb        | p_net   | N          | 19.33  |
      | kb        | p_tax   | T          | 3.67   |
    And the C_TaxDeclarationAcct for declaration 'td1' has 2 entries for document kb



# ############################################################################################################################################
# ############################################################################################################################################
# ############################################################################################################################################
  @from:cucumber
  Scenario: cash in with revenue account and 19 % output VAT
    Given metasfresh contains C_BankStatementLines:
      | Identifier | C_BankStatement_ID | StmtAmt | C_ValidCombination_ID | C_Tax_ID |
      | kbl        | kb                 | 23.00   | revenue               | taxS19   |
    When the C_BankStatement kb is completed
    Then validate cash journal C_BankStatement:
      | Identifier | BeginningBalance | EndingBalance | StatementDifference | DocStatus |
      | kb         | 512.00           | 535.00        | 23.00               | CO        |
    And Fact_Acct records are matching
      | AccountConceptualName | Account_ID | AmtSourceDr | AmtSourceCr | Record_ID | C_Tax_ID | C_VAT_Code_ID | VATCodeAmountType |
      | B_Asset_Acct          |            | 23 EUR      |             | kb        | -        | -             | -                 |
      | *                     | revenue    |             | 19.33 EUR   | kb        | taxS19   | s_net         | N                 |
      | *                     | outVat     |             | 3.67 EUR    | kb        | taxS19   | s_tax         | T                 |
    And no C_Payment exists for C_BankStatementLine kbl
    And metasfresh contains C_TaxDeclaration:
      | Identifier | C_AcctSchema_ID | Date       |
      | td1        | acctSchema      | 2026-12-31 |
    When the tax declaration 'td1' is built
    Then the C_TaxDeclarationAcct for declaration 'td1' contains entries for documents:
      | Record_ID | VATCode | AmountType | Amount |
      | kb        | s_net   | N          | -19.33 |
      | kb        | s_tax   | T          | -3.67  |
    And the C_TaxDeclarationAcct for declaration 'td1' has 2 entries for document kb



# ############################################################################################################################################
# ############################################################################################################################################
# ############################################################################################################################################
  @from:cucumber
  Scenario: cash out with an expense account and no tax posts the full amount without tax or VAT code
    Given metasfresh contains C_BankStatementLines:
      | Identifier | C_BankStatement_ID | StmtAmt | C_ValidCombination_ID |
      | kbl        | kb                 | -50.00  | expense               |
    When the C_BankStatement kb is completed
    Then validate cash journal C_BankStatement:
      | Identifier | BeginningBalance | EndingBalance | StatementDifference | DocStatus |
      | kb         | 512.00           | 462.00        | -50.00              | CO        |
    And Fact_Acct records are matching
      | AccountConceptualName | Account_ID | AmtSourceDr | AmtSourceCr | Record_ID | C_Tax_ID | C_VAT_Code_ID |
      | B_Asset_Acct          |            |             | 50 EUR      | kb        | -        | -             |
      | *                     | expense    | 50 EUR      |             | kb        | -        | -             |
    And no C_Payment exists for C_BankStatementLine kbl
    And metasfresh contains C_TaxDeclaration:
      | Identifier | C_AcctSchema_ID | Date       |
      | td1        | acctSchema      | 2026-12-31 |
    When the tax declaration 'td1' is built
    Then the C_TaxDeclarationAcct for declaration 'td1' has 0 entries for document kb



# ############################################################################################################################################
# ############################################################################################################################################
# ############################################################################################################################################
  @from:cucumber
  Scenario: cash out with a tax-exempt tax posts the net VAT code and no tax leg
    Given metasfresh contains C_BankStatementLines:
      | Identifier | C_BankStatement_ID | StmtAmt | C_ValidCombination_ID | C_Tax_ID |
      | kbl        | kb                 | -10.00  | expense               | taxP0    |
    When the C_BankStatement kb is completed
    Then validate cash journal C_BankStatement:
      | Identifier | BeginningBalance | EndingBalance | StatementDifference | DocStatus |
      | kb         | 512.00           | 502.00        | -10.00              | CO        |
    And Fact_Acct records are matching
      | AccountConceptualName | Account_ID | AmtSourceDr | AmtSourceCr | Record_ID | C_Tax_ID | C_VAT_Code_ID | VATCodeAmountType |
      | B_Asset_Acct          |            |             | 10 EUR      | kb        | -        | -             | -                 |
      | *                     | expense    | 10 EUR      |             | kb        | taxP0    | p0_net        | N                 |
    And no C_Payment exists for C_BankStatementLine kbl
    And metasfresh contains C_TaxDeclaration:
      | Identifier | C_AcctSchema_ID | Date       |
      | td1        | acctSchema      | 2026-12-31 |
    When the tax declaration 'td1' is built
    Then the C_TaxDeclarationAcct for declaration 'td1' contains entries for documents:
      | Record_ID | VATCode | AmountType | Amount |
      | kb        | p0_net  | N          | 10.00  |
    And the C_TaxDeclarationAcct for declaration 'td1' has 1 entries for document kb



# ############################################################################################################################################
# ############################################################################################################################################
# ############################################################################################################################################
  @from:cucumber
  Scenario: zero amount Konto line posts nothing
    Given metasfresh contains C_BankStatementLines:
      | Identifier | C_BankStatement_ID | StmtAmt | C_ValidCombination_ID | C_Tax_ID |
      | zeroLine   | kb                 | 0.00    | expense               | taxS19   |
      | plainLine  | kb                 | -5.00   |                       |          |
    When the C_BankStatement kb is completed
    Then validate cash journal C_BankStatement:
      | Identifier | BeginningBalance | EndingBalance | StatementDifference | DocStatus |
      | kb         | 512.00           | 507.00        | -5.00               | CO        |
    And Fact_Acct records are matching
      | AccountConceptualName | AmtSourceDr | AmtSourceCr | Record_ID | C_Tax_ID | C_VAT_Code_ID |
      | B_Asset_Acct          |             | 5 EUR       | kb        | -        | -             |
      | B_InTransit_Acct      | 5 EUR       |             | kb        | -        | -             |



# ############################################################################################################################################
# ############################################################################################################################################
# ############################################################################################################################################
  @from:cucumber
  Scenario: cash in with a both-direction tax uses the sales VAT codes
    Given metasfresh contains C_BankStatementLines:
      | Identifier | C_BankStatement_ID | StmtAmt | C_ValidCombination_ID | C_Tax_ID |
      | kbl        | kb                 | 11.90   | revenue               | taxB19   |
    When the C_BankStatement kb is completed
    Then validate cash journal C_BankStatement:
      | Identifier | BeginningBalance | EndingBalance | StatementDifference | DocStatus |
      | kb         | 512.00           | 523.90        | 11.90               | CO        |
    And Fact_Acct records are matching
      | AccountConceptualName | Account_ID | AmtSourceDr | AmtSourceCr | Record_ID | C_Tax_ID | C_VAT_Code_ID | VATCodeAmountType |
      | B_Asset_Acct          |            | 11.90 EUR   |             | kb        | -        | -             | -                 |
      | *                     | revenue    |             | 10 EUR      | kb        | taxB19   | s_net_b       | N                 |
      | *                     | outVat     |             | 1.90 EUR    | kb        | taxB19   | s_tax_b       | T                 |
