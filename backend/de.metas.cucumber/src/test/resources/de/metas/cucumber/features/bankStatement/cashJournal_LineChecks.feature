@from:cucumber
@allure.label.epic:E0340_Invoicing
@allure.label.feature:F00700_Invoicing
@allure.label.feature:F00963_Bank_Statement
@ghActions:run_on_executor5
Feature: Cash journal - line checks on account (Konto) and tax (Steuer)
## A tax needs an account; an account line has no other reference; the tax fits the direction; only cash journals.

  Background:
    Given infrastructure and metasfresh are running
    And set sys config boolean value true for sys config SKIP_WP_PROCESSOR_FOR_AUTOMATION
    And the existing user with login 'metasfresh' receives a random a API token for the existing role with name 'WebUI'
    And metasfresh has date and time 2026-12-04T10:00:00+01:00[Europe/Berlin]
    And metasfresh contains organization bank accounts
      | Identifier | C_Currency_ID | IsCashBank |
      | cashAcct   | EUR           | Y          |
    And metasfresh contains new C_ElementValues:
      | Identifier | AccountType |
      | expense    | E           |
      | revenue    | R           |
    And metasfresh contains C_TaxCategory
      | Identifier |
      | taxCat     |
    And metasfresh contains C_Tax
      | Identifier | C_TaxCategory_ID | Rate | C_Country_ID.CountryCode | To_Country_ID.CountryCode | SOPOType |
      | taxP19     | taxCat           | 19   | DE                       | DE                        | P        |
      | taxS19     | taxCat           | 19   | DE                       | DE                        | S        |
      | taxB19     | taxCat           | 19   | DE                       | DE                        | B        |
    And metasfresh contains C_VAT_Codes:
      | Identifier | C_Tax_ID | IsSOTrx | AmountType |
      | p_net      | taxP19   | N       | N          |
      | p_tax      | taxP19   | N       | T          |
      | s_net      | taxP19   | Y       | N          |
      | s_tax      | taxP19   | Y       | T          |
      | p_net_s    | taxS19   | N       | N          |
      | p_tax_s    | taxS19   | N       | T          |
      | s_net_s    | taxS19   | Y       | N          |
      | s_tax_s    | taxS19   | Y       | T          |
      | p_net_b    | taxB19   | N       | N          |
      | p_tax_b    | taxB19   | N       | T          |
      | s_net_b    | taxB19   | Y       | N          |
      | s_tax_b    | taxB19   | Y       | T          |
    And the VAT accounts of tax "taxP19" are:
      | T_Due_Acct | T_Credit_Acct |
      | revenue    | expense       |
    And the VAT accounts of tax "taxS19" are:
      | T_Due_Acct | T_Credit_Acct |
      | revenue    | expense       |
    And the VAT accounts of tax "taxB19" are:
      | T_Due_Acct | T_Credit_Acct |
      | revenue    | expense       |
    And metasfresh contains M_PricingSystems
      | Identifier    |
      | pricingSystem |
    And metasfresh contains M_PriceLists
      | Identifier     | M_PricingSystem_ID | C_Country_ID | C_Currency_ID | SOTrx |
      | salesPriceList | pricingSystem      | DE           | EUR           | true  |
    And metasfresh contains M_PriceList_Versions
      | Identifier | M_PriceList_ID |
      | salesPLV   | salesPriceList |
    And metasfresh contains M_Products:
      | Identifier |
      | product    |
    And metasfresh contains M_ProductPrices
      | M_PriceList_Version_ID | M_Product_ID | PriceStd | C_UOM_ID | C_TaxCategory_ID |
      | salesPLV               | product      | 100.00   | PCE      | taxCat           |
    And metasfresh contains C_BPartners without locations:
      | Identifier | IsCustomer | IsVendor | M_PricingSystem_ID |
      | customer   | Y          | N        | pricingSystem      |
    And metasfresh contains C_BPartner_Locations:
      | Identifier       | C_BPartner_ID | IsShipToDefault | IsBillToDefault |
      | customerLocation | customer      | Y               | Y               |
    And metasfresh contains C_BP_BankAccount
      | Identifier | C_BPartner_ID | C_Currency_ID |
      | bankAcct   | customer      | EUR           |
    And metasfresh contains C_Invoice:
      | Identifier | C_BPartner_ID | DateInvoiced | IsSOTrx | C_Currency_ID |
      | invoice    | customer      | 2026-12-04   | true    | EUR           |
    And metasfresh contains C_InvoiceLines
      | Identifier | C_Invoice_ID | M_Product_ID | QtyInvoiced | C_Tax_ID$set |
      | invoiceL1  | invoice      | product      | 1 PCE       | taxS19       |
    And the invoice identified by invoice is completed
    And metasfresh contains C_BankStatement:
      | Identifier | C_BP_BankAccount_ID | StatementDate       | BeginningBalance |
      | kb         | cashAcct            | 2026-12-04T23:59:00 | 512.00           |


# ############################################################################################################################################
# ############################################################################################################################################
# ############################################################################################################################################
  @from:cucumber
  Scenario: Steuer without Konto is refused
    And metasfresh contains C_BankStatementLines:
      | Identifier | C_BankStatement_ID | StmtAmt |
      | kbl        | kb                 | -23.00  |
    And the C_BankStatementLine kbl is updated expecting error code CASH_JOURNAL_TAX_WITHOUT_ACCOUNT:
      | C_Tax_ID |
      | taxP19   |


# ############################################################################################################################################
# ############################################################################################################################################
# ############################################################################################################################################
  @from:cucumber
  Scenario: Konto without Steuer is accepted
    And metasfresh contains C_BankStatementLines:
      | Identifier | C_BankStatement_ID | StmtAmt | C_ValidCombination_ID |
      | kbl        | kb                 | -23.00  | expense               |
    Then validate cash journal C_BankStatementLines:
      | Identifier | StmtAmt |
      | kbl        | -23.00  |


# ############################################################################################################################################
# ############################################################################################################################################
# ############################################################################################################################################
  @from:cucumber
  Scenario: clearing Konto on a line with Steuer is refused
    And metasfresh contains C_BankStatementLines:
      | Identifier | C_BankStatement_ID | StmtAmt | C_ValidCombination_ID | C_Tax_ID |
      | kbl        | kb                 | -23.00  | expense               | taxP19   |
    And the C_BankStatementLine kbl is updated expecting error code CASH_JOURNAL_TAX_WITHOUT_ACCOUNT:
      | C_ValidCombination_ID |
      |                       |


# ############################################################################################################################################
# ############################################################################################################################################
# ############################################################################################################################################
  @from:cucumber
  Scenario: Konto with a business partner is refused
    And metasfresh contains C_BankStatementLines:
      | Identifier | C_BankStatement_ID | StmtAmt |
      | kbl        | kb                 | -23.00  |
    And the C_BankStatementLine kbl is updated expecting error code CASH_JOURNAL_ACCOUNT_OTHER_REFERENCE:
      | C_ValidCombination_ID | C_BPartner_ID |
      | expense               | customer      |


# ############################################################################################################################################
# ############################################################################################################################################
# ############################################################################################################################################
  @from:cucumber
  Scenario: Konto with an invoice is refused
    And metasfresh contains C_BankStatementLines:
      | Identifier | C_BankStatement_ID | StmtAmt |
      | kbl        | kb                 | -23.00  |
    And the C_BankStatementLine kbl is updated expecting error code CASH_JOURNAL_ACCOUNT_OTHER_REFERENCE:
      | C_ValidCombination_ID | C_Invoice_ID |
      | expense               | invoice      |


# ############################################################################################################################################
# ############################################################################################################################################
# ############################################################################################################################################
  @from:cucumber
  Scenario: Konto on an existing partner line is refused
    And metasfresh contains C_BankStatementLines:
      | Identifier | C_BankStatement_ID | StmtAmt | C_BPartner_ID |
      | kbl        | kb                 | -23.00  | customer      |
    And the C_BankStatementLine kbl is updated expecting error code CASH_JOURNAL_ACCOUNT_OTHER_REFERENCE:
      | C_ValidCombination_ID |
      | expense               |


# ############################################################################################################################################
# ############################################################################################################################################
# ############################################################################################################################################
  @from:cucumber
  Scenario: purchase Steuer on a cash-in line is refused
    And metasfresh contains C_BankStatementLines:
      | Identifier | C_BankStatement_ID | StmtAmt |
      | kbl        | kb                 | 23.00   |
    And the C_BankStatementLine kbl is updated expecting error code CASH_JOURNAL_TAX_DIRECTION_MISMATCH:
      | C_ValidCombination_ID | C_Tax_ID |
      | revenue               | taxP19   |


# ############################################################################################################################################
# ############################################################################################################################################
# ############################################################################################################################################
  @from:cucumber
  Scenario: sales Steuer on a cash-out line is refused
    And metasfresh contains C_BankStatementLines:
      | Identifier | C_BankStatement_ID | StmtAmt |
      | kbl        | kb                 | -23.00  |
    And the C_BankStatementLine kbl is updated expecting error code CASH_JOURNAL_TAX_DIRECTION_MISMATCH:
      | C_ValidCombination_ID | C_Tax_ID |
      | expense               | taxS19   |


# ############################################################################################################################################
# ############################################################################################################################################
# ############################################################################################################################################
  @from:cucumber
  Scenario: changing the amount to the other direction is refused
    And metasfresh contains C_BankStatementLines:
      | Identifier | C_BankStatement_ID | StmtAmt | C_ValidCombination_ID | C_Tax_ID |
      | kbl        | kb                 | -23.00  | expense               | taxP19   |
    And the C_BankStatementLine kbl is updated expecting error code CASH_JOURNAL_TAX_DIRECTION_MISMATCH:
      | StmtAmt |
      | 23.00   |


# ############################################################################################################################################
# ############################################################################################################################################
# ############################################################################################################################################
  @from:cucumber
  Scenario: sign change with a both-direction tax is accepted
    And metasfresh contains C_BankStatementLines:
      | Identifier | C_BankStatement_ID | StmtAmt | C_ValidCombination_ID | C_Tax_ID |
      | kbl        | kb                 | -23.00  | expense               | taxB19   |
    And the C_BankStatementLine kbl is updated:
      | StmtAmt |
      | 23.00   |
    Then validate cash journal C_BankStatementLines:
      | Identifier | StmtAmt |
      | kbl        | 23.00   |


# ############################################################################################################################################
# ############################################################################################################################################
# ############################################################################################################################################
  @from:cucumber
  Scenario: zero amount line with Konto and a sales tax is saved
    And metasfresh contains C_BankStatementLines:
      | Identifier | C_BankStatement_ID | StmtAmt | C_ValidCombination_ID | C_Tax_ID |
      | kbl        | kb                 | 0.00    | revenue               | taxS19   |
    Then validate cash journal C_BankStatementLines:
      | Identifier | StmtAmt |
      | kbl        | 0.00    |


# ############################################################################################################################################
# ############################################################################################################################################
# ############################################################################################################################################
  @from:cucumber
  Scenario: Konto on a line of a normal bank statement is refused
    Given metasfresh contains C_BankStatement:
      | Identifier | C_BP_BankAccount_ID | StatementDate       | BeginningBalance |
      | nb         | bankAcct            | 2026-12-04T23:59:00 | 512.00           |
    And metasfresh contains C_BankStatementLines:
      | Identifier | C_BankStatement_ID | StmtAmt |
      | nbl        | nb                 | -23.00  |
    And the C_BankStatementLine nbl is updated expecting error code CASH_JOURNAL_ACCOUNT_TAX_NOT_CASH:
      | C_ValidCombination_ID |
      | expense               |


# ############################################################################################################################################
# ############################################################################################################################################
# ############################################################################################################################################
  @from:cucumber
  Scenario: Steuer only on a line of a normal bank statement is refused as not cash
    Given metasfresh contains C_BankStatement:
      | Identifier | C_BP_BankAccount_ID | StatementDate       | BeginningBalance |
      | nb         | bankAcct            | 2026-12-04T23:59:00 | 512.00           |
    And metasfresh contains C_BankStatementLines:
      | Identifier | C_BankStatement_ID | StmtAmt |
      | nbl        | nb                 | -23.00  |
    And the C_BankStatementLine nbl is updated expecting error code CASH_JOURNAL_ACCOUNT_TAX_NOT_CASH:
      | C_Tax_ID |
      | taxP19   |

