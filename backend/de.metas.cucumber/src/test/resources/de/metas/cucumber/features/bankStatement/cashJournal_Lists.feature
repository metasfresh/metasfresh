@from:cucumber
@allure.label.epic:E0220_Financial
@allure.label.feature:F00963_Bank_Statement
@ghActions:run_on_executor5
Feature: Cash journal - lists of the account (Konto) and tax (Steuer) of a line
## The dropdown of the account offers only plain accounts that a cash journal can post on: not an open-item account (it would need an invoice to be settled against)
## and not the cash box's own asset / in-transit accounts (booking the cash box on itself).
## The dropdown of the tax offers only taxes that fit the direction of the line: cash out is a purchase (P or B), cash in a sale (S or B), a zero amount has no direction (all).
## Summary taxes and reverse-charge taxes are never offered on a cash journal line.
## The tax list (validation rule C_BankStatementLine_CashJournal_Tax) and the save check of the line (CashJournalLineChecks.isTaxFitting) express the same direction rule.

  Background:
    Given infrastructure and metasfresh are running
    And set sys config boolean value true for sys config SKIP_WP_PROCESSOR_FOR_AUTOMATION
    And the existing user with login 'metasfresh' receives a random a API token for the existing role with name 'WebUI'
    And metasfresh has date and time 2026-12-04T10:00:00+01:00[Europe/Berlin]
    And metasfresh contains organization bank accounts
      | Identifier | C_Currency_ID | IsCashBank |
      | cashAcct   | EUR           | Y          |
    And load C_ElementValues of the cash accounts of C_BP_BankAccount cashAcct:
      | Identifier  | AccountConceptualName |
      | cashAsset   | B_Asset_Acct          |
      | cashTransit | B_InTransit_Acct      |
    And metasfresh contains new C_ElementValues:
      | Identifier | AccountType | IsOpenItem |
      | expense    | E           | N          |
      | oiAcct     | A           | Y          |
    And metasfresh contains C_TaxCategory
      | Identifier |
      | taxCat     |
    And metasfresh contains C_Tax
      | Identifier | C_TaxCategory_ID | Rate | C_Country_ID.CountryCode | To_Country_ID.CountryCode | SOPOType | IsReverseCharge | IsSummary |
      | taxP19     | taxCat           | 19   | DE                       | DE                        | P        | N               | N         |
      | taxS19     | taxCat           | 19   | DE                       | DE                        | S        | N               | N         |
      | taxB19     | taxCat           | 19   | DE                       | DE                        | B        | N               | N         |
      | rc19       | taxCat           | 19   | DE                       | DE                        | B        | Y               | N         |
      | sum19      | taxCat           | 19   | DE                       | DE                        | B        | N               | Y         |
    And metasfresh contains C_BankStatement:
      | Identifier | C_BP_BankAccount_ID | StatementDate       | BeginningBalance |
      | kb         | cashAcct            | 2026-12-04T23:59:00 | 0.00             |
    And metasfresh contains C_BankStatementLines:
      | Identifier | C_BankStatement_ID | StmtAmt | C_ValidCombination_ID |
      | lineOut    | kb                 | -23.00  | expense               |
      | lineIn     | kb                 | 23.00   | expense               |
      | lineZero   | kb                 | 0.00    | expense               |



# ############################################################################################################################################
# ############################################################################################################################################
# ############################################################################################################################################
  @from:cucumber
  Scenario: the account list offers plain accounts only, not open-item accounts and not the cash box's own accounts
    Then for C_BankStatementLine lineOut the validation rule of column C_ValidCombination_ID offers:
      | Identifier  | Offered |
      | expense     | Y       |
      | oiAcct      | N       |
      | cashAsset   | N       |
      | cashTransit | N       |



# ############################################################################################################################################
# ############################################################################################################################################
# ############################################################################################################################################
  @from:cucumber
  Scenario: the tax list of a cash out line offers purchase and both-direction taxes
    Then for C_BankStatementLine lineOut the validation rule of column C_Tax_ID offers:
      | Identifier | Offered |
      | taxP19     | Y       |
      | taxB19     | Y       |
      | taxS19     | N       |
      | rc19       | N       |
      | sum19      | N       |



# ############################################################################################################################################
# ############################################################################################################################################
# ############################################################################################################################################
  @from:cucumber
  Scenario: the tax list of a cash in line offers sales and both-direction taxes
    Then for C_BankStatementLine lineIn the validation rule of column C_Tax_ID offers:
      | Identifier | Offered |
      | taxS19     | Y       |
      | taxB19     | Y       |
      | taxP19     | N       |
      | rc19       | N       |
      | sum19      | N       |



# ############################################################################################################################################
# ############################################################################################################################################
# ############################################################################################################################################
  @from:cucumber
  Scenario: the tax list of a zero amount line offers every direction
    Then for C_BankStatementLine lineZero the validation rule of column C_Tax_ID offers:
      | Identifier | Offered |
      | taxP19     | Y       |
      | taxS19     | Y       |
      | taxB19     | Y       |
      | rc19       | N       |
      | sum19      | N       |
