@from:cucumber
@allure.label.epic:E0340_Invoicing
@allure.label.feature:F00700_Invoicing
@allure.label.feature:F00963_Bank_Statement
@ghActions:run_on_executor5
Feature: Cash journal - reconcile actions are refused on an account (Konto) line
## A drafted cash journal with a Konto line: bank transfer, several payments, GL journal clearing and a single payment are all refused.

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
    And metasfresh contains C_BPartners without locations:
      | Identifier | IsCustomer | IsVendor |
      | customer   | Y          | N        |
    And metasfresh contains C_BP_BankAccount
      | Identifier | C_BPartner_ID | C_Currency_ID |
      | bankAcct   | customer      | EUR           |
    And metasfresh contains C_BankStatement:
      | Identifier | C_BP_BankAccount_ID | StatementDate       | BeginningBalance |
      | kb         | cashAcct            | 2026-12-04T23:59:00 | 512.00           |
    And metasfresh contains C_BankStatementLines:
      | Identifier | C_BankStatement_ID | StmtAmt | C_ValidCombination_ID | C_Tax_ID |
      | kbl        | kb                 | -23.00  | expense               | taxP19   |


# ############################################################################################################################################
# ############################################################################################################################################
# ############################################################################################################################################
  @from:cucumber
  Scenario: reconciling a Konto line as bank transfer is refused
    And metasfresh contains C_BankStatement:
      | Identifier | C_BP_BankAccount_ID | StatementDate       | BeginningBalance |
      | kb2        | bankAcct            | 2026-12-04T23:59:00 | 100.00           |
    And metasfresh contains C_BankStatementLines:
      | Identifier      | C_BankStatement_ID | StmtAmt |
      | counterpartLine | kb2                | 23.00   |
    When C_BankStatementLine kbl is reconciled as bank transfer with C_BankStatementLine counterpartLine expecting error code CASH_JOURNAL_ACCOUNT_OTHER_REFERENCE
    Then validate cash journal C_BankStatementLines:
      | Identifier | IsReconciled | C_Payment_ID | Link_BankStatementLine_ID | ReconciledBy_SAP_GLJournalLine_ID |
      | kbl        | N            | -            | -                         | -                                 |
    And no C_Payment exists for C_BankStatementLine kbl


# ############################################################################################################################################
# ############################################################################################################################################
# ############################################################################################################################################
  @from:cucumber
  Scenario: reconciling a Konto line with several payments is refused
    And metasfresh contains C_Payment
      | Identifier | C_BPartner_ID | PayAmt    | IsReceipt | C_BP_BankAccount_ID |
      | payment1   | customer      | 10.00 EUR | false     | bankAcct            |
      | payment2   | customer      | 13.00 EUR | false     | bankAcct            |
    And the payment identified by payment1 is completed
    And the payment identified by payment2 is completed
    When C_BankStatementLine kbl is reconciled with several payments payment1, payment2 expecting error code CASH_JOURNAL_ACCOUNT_OTHER_REFERENCE
    Then validate cash journal C_BankStatementLines:
      | Identifier | IsReconciled | IsMultiplePaymentOrInvoice | C_Payment_ID | Link_BankStatementLine_ID | ReconciledBy_SAP_GLJournalLine_ID |
      | kbl        | N            | N                          | -            | -                         | -                                 |
    And no C_Payment exists for C_BankStatementLine kbl
    And no C_BankStatementLine_Ref exists for C_BankStatementLine kbl


# ############################################################################################################################################
# ############################################################################################################################################
# ############################################################################################################################################
  @from:cucumber
  Scenario: clearing a Konto line by a GL journal line is refused
    And metasfresh contains SAP_GLJournal:
      | Identifier | DateDoc    |
      | glj        | 2026-12-04 |
    And metasfresh contains SAP_GLJournalLines:
      | Identifier | SAP_GLJournal_ID | PostingSign | Amount | Account_ID |
      | glLine     | glj              | C           | 23.00  | expense    |
      | glLineB    | glj              | D           | 23.00  | revenue    |
    When C_BankStatementLine kbl is marked as cleared by SAP_GLJournalLine glLine expecting error code CASH_JOURNAL_ACCOUNT_OTHER_REFERENCE
    Then validate cash journal C_BankStatementLines:
      | Identifier | IsReconciled | C_Payment_ID | Link_BankStatementLine_ID | ReconciledBy_SAP_GLJournalLine_ID |
      | kbl        | N            | -            | -                         | -                                 |
    And no C_Payment exists for C_BankStatementLine kbl


# ############################################################################################################################################
# ############################################################################################################################################
# ############################################################################################################################################
  @from:cucumber
  Scenario: linking a payment to a Konto line is refused
    And metasfresh contains C_Payment
      | Identifier | C_BPartner_ID | PayAmt    | IsReceipt | C_BP_BankAccount_ID |
      | payment1   | customer      | 23.00 EUR | false     | bankAcct            |
    And the payment identified by payment1 is completed
    When C_BankStatementLine kbl is linked to payment payment1 expecting error code CASH_JOURNAL_ACCOUNT_OTHER_REFERENCE
    Then validate cash journal C_BankStatementLines:
      | Identifier | IsReconciled | C_Payment_ID | Link_BankStatementLine_ID | ReconciledBy_SAP_GLJournalLine_ID |
      | kbl        | N            | -            | -                         | -                                 |
    And no C_Payment exists for C_BankStatementLine kbl
