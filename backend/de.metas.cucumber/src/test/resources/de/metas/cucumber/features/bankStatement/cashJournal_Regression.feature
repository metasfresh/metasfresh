@from:cucumber
@allure.label.epic:E0220_Financial
@allure.label.feature:F00963_Bank_Statement
@ghActions:run_on_executor5
Feature: Cash journal - lines without account (Konto) and cash refunds via credit memo are unchanged
## Characterization: the account (Konto) and tax (Steuer) of a line change nothing for the other cash journal (Kassenbuch) lines.
## - A line with an invoice creates a payment, allocates it and posts cash against cash in transit with the business partner.
## - A cash journal line reconciled as bank transfer with a line of a normal bank statement posts as before, on both statements.
## - A line cleared by a SAP GL journal line is posted as before when it is reposted.
## - A cash refund pays a credit memo: a purchase credit memo (cash in) creates a receipt, a sales credit memo (cash out) creates an outgoing payment.
## - The "Fact_Acct records are matching" step fails for a fact that is not listed, so each scenario also asserts what is NOT booked (no account, tax or VAT code leg).

  Background:
    Given infrastructure and metasfresh are running
    And set sys config boolean value true for sys config SKIP_WP_PROCESSOR_FOR_AUTOMATION
    And the existing user with login 'metasfresh' receives a random a API token for the existing role with name 'WebUI'
    And metasfresh has date and time 2026-12-04T10:00:00+01:00[Europe/Berlin]
    And documents are accounted immediately
    And a 1:1 "EUR" <-> "CHF" conversion rate is in place between "2026-12-01" and "2026-12-31"
    And metasfresh contains M_PricingSystems
      | Identifier    |
      | pricingSystem |
    And metasfresh contains M_PriceLists
      | Identifier        | M_PricingSystem_ID.Identifier | OPT.C_Country.CountryCode | C_Currency.ISO_Code | Name              | SOTrx | IsTaxIncluded | PricePrecision |
      | salesPriceList    | pricingSystem                 | DE                        | EUR                 | salesPriceList    | true  | true          | 2              |
      | purchasePriceList | pricingSystem                 | DE                        | EUR                 | purchasePriceList | false | true          | 2              |
    And metasfresh contains M_PriceList_Versions
      | Identifier  | M_PriceList_ID.Identifier | Name        | ValidFrom  |
      | salesPLV    | salesPriceList            | salesPLV    | 2026-01-01 |
      | purchasePLV | purchasePriceList         | purchasePLV | 2026-01-01 |
    And metasfresh contains C_BPartners without locations:
      | Identifier | IsCustomer | IsVendor | M_PricingSystem_ID |
      | customer   | Y          | N        | pricingSystem      |
      | vendor     | N          | Y        | pricingSystem      |
    And metasfresh contains C_BPartner_Locations:
      | Identifier | C_BPartner_ID | IsShipToDefault | IsBillToDefault |
      | custLoc    | customer      | Y               | Y               |
      | vendLoc    | vendor        | Y               | Y               |
    And metasfresh contains organization bank accounts
      | Identifier | C_Currency_ID | IsCashBank |
      | cashAcct   | EUR           | Y          |



# ############################################################################################################################################
# ############################################################################################################################################
# ############################################################################################################################################
  @from:cucumber
  Scenario: cash line with a sales invoice creates a receipt and posts cash against cash in transit
    Given metasfresh contains M_Products:
      | Identifier |
      | product1   |
    And metasfresh contains M_ProductPrices
      | M_PriceList_Version_ID | M_Product_ID | PriceStd | C_UOM_ID |
      | salesPLV               | product1     | 23.00    | PCE      |
    And metasfresh contains C_Invoice:
      | Identifier | C_BPartner_ID | C_DocTypeTarget_ID.Name | DateInvoiced | C_ConversionType_ID.Name | IsSOTrx | C_Currency.ISO_Code |
      | invoice    | customer      | Ausgangsrechnung        | 2026-12-04   | Spot                     | true    | EUR                 |
    And metasfresh contains C_InvoiceLines
      | C_Invoice_ID | M_Product_ID | QtyInvoiced |
      | invoice      | product1     | 1 PCE       |
    And the invoice identified by invoice is completed
    And validate created invoices
      | C_Invoice_ID | GrandTotal | IsPaid |
      | invoice      | 23.00 EUR  | false  |
    And metasfresh contains C_BankStatement:
      | Identifier | C_BP_BankAccount_ID | StatementDate       | BeginningBalance |
      | kb         | cashAcct            | 2026-12-04T23:59:00 | 512.00           |
    And metasfresh contains C_BankStatementLines:
      | Identifier | C_BankStatement_ID | StmtAmt | C_BPartner_ID | C_Invoice_ID |
      | kbl        | kb                 | 23.00   | customer      | invoice      |
    When the C_BankStatement kb is completed
    Then validate cash journal C_BankStatement:
      | Identifier | BeginningBalance | EndingBalance | StatementDifference | DocStatus |
      | kb         | 512.00           | 535.00        | 23.00               | CO        |
    And after not more than 5s, C_Payment is found
      | C_Payment_ID.Identifier | OPT.C_BankStatementLine_ID.Identifier |
      | receipt                 | kbl                                   |
    And validate payments
      | C_Payment_ID | IsReceipt | PayAmt | DocStatus | IsAllocated | C_BPartner_ID | C_Invoice_ID |
      | receipt      | true      | 23.00  | CO        | true        | customer      | invoice      |
    And validate cash journal C_BankStatementLines:
      | Identifier | IsReconciled | C_Payment_ID |
      | kbl        | Y            | receipt      |
    And validate created invoices
      | C_Invoice_ID | IsPaid |
      | invoice      | true   |
    And Fact_Acct records are matching
      | AccountConceptualName | AmtSourceDr | AmtSourceCr | Record_ID | C_BPartner_ID | C_Tax_ID | C_VAT_Code_ID |
      | B_Asset_Acct          | 23 EUR      |             | kb        | customer      | -        | -             |
      | B_InTransit_Acct      |             | 23 EUR      | kb        | customer      | -        | -             |



# ############################################################################################################################################
# ############################################################################################################################################
# ############################################################################################################################################
  @from:cucumber
  Scenario: cash line reconciled as bank transfer with a normal bank statement line posts on both statements
    Given metasfresh contains C_BP_BankAccount
      | Identifier | C_BPartner_ID | C_Currency_ID |
      | bankAcct   | customer      | EUR           |
    And metasfresh contains C_BankStatement:
      | Identifier | C_BP_BankAccount_ID | StatementDate       | BeginningBalance |
      | kb         | cashAcct            | 2026-12-04T23:59:00 | 512.00           |
      | bs         | bankAcct            | 2026-12-04T23:59:00 | 1000.00          |
    And metasfresh contains C_BankStatementLines:
      | Identifier | C_BankStatement_ID | StmtAmt |
      | kbl        | kb                 | -100.00 |
      | bsl        | bs                 | 100.00  |
    When C_BankStatementLine kbl is reconciled as bank transfer with C_BankStatementLine bsl
    And the C_BankStatement kb is completed
    And the C_BankStatement bs is completed
    Then validate cash journal C_BankStatementLines:
      | Identifier | IsReconciled | C_Payment_ID |
      | kbl        | Y            | -            |
      | bsl        | Y            | -            |
    And Fact_Acct records are matching
      | AccountConceptualName | AmtSourceDr | AmtSourceCr | Record_ID | C_Tax_ID | C_VAT_Code_ID |
      | B_Asset_Acct          |             | 100 EUR     | kb        | -        | -             |
      | B_InTransit_Acct      | 100 EUR     |             | kb        | -        | -             |
    And Fact_Acct records are matching
      | AccountConceptualName | AmtSourceDr | AmtSourceCr | Record_ID | C_Tax_ID | C_VAT_Code_ID |
      | B_Asset_Acct          | 100 EUR     |             | bs        | -        | -             |
      | B_InTransit_Acct      |             | 100 EUR     | bs        | -        | -             |
    And no C_Payment exists for C_BankStatementLine kbl
    And no C_Payment exists for C_BankStatementLine bsl



# ############################################################################################################################################
# ############################################################################################################################################
# ############################################################################################################################################
  @from:cucumber
  Scenario: cash line cleared by a SAP GL journal line is posted as before when it is reposted
    Given metasfresh contains new C_ElementValues:
      | Identifier | AccountType |
      | expense    | E           |
      | revenue    | R           |
    And metasfresh contains C_BankStatement:
      | Identifier | C_BP_BankAccount_ID | StatementDate       | BeginningBalance |
      | kb         | cashAcct            | 2026-12-04T23:59:00 | 512.00           |
    And metasfresh contains C_BankStatementLines:
      | Identifier | C_BankStatement_ID | StmtAmt |
      | kbl        | kb                 | -23.00  |
    And the C_BankStatement kb is completed
    And Fact_Acct records are matching
      | AccountConceptualName | AmtSourceDr | AmtSourceCr | Record_ID | C_Tax_ID | C_VAT_Code_ID |
      | B_Asset_Acct          |             | 23 EUR      | kb        | -        | -             |
      | B_InTransit_Acct      | 23 EUR      |             | kb        | -        | -             |
    And metasfresh contains SAP_GLJournal:
      | Identifier | DateDoc    |
      | glj        | 2026-12-04 |
    And metasfresh contains SAP_GLJournalLines:
      | Identifier | SAP_GLJournal_ID | PostingSign | Amount | Account_ID |
      | glLine     | glj              | C           | 23.00  | expense    |
      | glLineB    | glj              | D           | 23.00  | revenue    |
    When C_BankStatementLine kbl is marked as cleared by SAP_GLJournalLine glLine
    And the documents kb are reposted
    Then validate cash journal C_BankStatementLines:
      | Identifier | IsReconciled | C_Payment_ID |
      | kbl        | Y            | -            |
    And Fact_Acct records are matching
      | AccountConceptualName | AmtSourceDr | AmtSourceCr | Record_ID | C_Tax_ID | C_VAT_Code_ID |
      | B_Asset_Acct          |             | 23 EUR      | kb        | -        | -             |
      | B_InTransit_Acct      | 23 EUR      |             | kb        | -        | -             |
    And no C_Payment exists for C_BankStatementLine kbl



# ############################################################################################################################################
# ############################################################################################################################################
# ############################################################################################################################################
  @from:cucumber
  Scenario: cash in with a purchase credit memo creates a receipt that pays the credit memo
    Given metasfresh contains M_Products:
      | Identifier |
      | product1   |
    And metasfresh contains M_ProductPrices
      | M_PriceList_Version_ID | M_Product_ID | PriceStd | C_UOM_ID |
      | purchasePLV            | product1     | 11.90    | PCE      |
    And metasfresh contains C_Invoice:
      | Identifier | C_BPartner_ID | C_DocTypeTarget_ID.Name | DateInvoiced | C_ConversionType_ID.Name | IsSOTrx | C_Currency.ISO_Code |
      | creditMemo | vendor        | Gutschrift (Lieferant)  | 2026-12-04   | Spot                     | false   | EUR                 |
    And metasfresh contains C_InvoiceLines
      | C_Invoice_ID | M_Product_ID | QtyInvoiced |
      | creditMemo   | product1     | 1 PCE       |
    And the invoice identified by creditMemo is completed
    And validate created invoices
      | C_Invoice_ID | GrandTotal | IsPaid |
      | creditMemo   | 11.90 EUR  | false  |
    And metasfresh contains C_BankStatement:
      | Identifier | C_BP_BankAccount_ID | StatementDate       | BeginningBalance |
      | kb         | cashAcct            | 2026-12-04T23:59:00 | 512.00           |
    And metasfresh contains C_BankStatementLines:
      | Identifier | C_BankStatement_ID | StmtAmt | C_BPartner_ID | C_Invoice_ID |
      | kbl        | kb                 | 11.90   | vendor        | creditMemo   |
    When the C_BankStatement kb is completed
    Then validate cash journal C_BankStatement:
      | Identifier | BeginningBalance | EndingBalance | StatementDifference | DocStatus |
      | kb         | 512.00           | 523.90        | 11.90               | CO        |
    And after not more than 5s, C_Payment is found
      | C_Payment_ID.Identifier | OPT.C_BankStatementLine_ID.Identifier |
      | receipt                 | kbl                                   |
    And validate payments
      | C_Payment_ID | IsReceipt | PayAmt | DocStatus | IsAllocated | C_BPartner_ID | C_Invoice_ID |
      | receipt      | true      | 11.90  | CO        | true        | vendor        | creditMemo   |
    And validate created invoices
      | C_Invoice_ID | IsPaid |
      | creditMemo   | true   |
    And validate cash journal C_BankStatementLines:
      | Identifier | IsReconciled | C_Payment_ID |
      | kbl        | Y            | receipt      |



# ############################################################################################################################################
# ############################################################################################################################################
# ############################################################################################################################################
  @from:cucumber
  Scenario: cash out with a sales credit memo creates an outgoing payment that pays the credit memo
    Given metasfresh contains M_Products:
      | Identifier |
      | product1   |
    And metasfresh contains M_ProductPrices
      | M_PriceList_Version_ID | M_Product_ID | PriceStd | C_UOM_ID |
      | salesPLV               | product1     | 11.90    | PCE      |
    And metasfresh contains C_Invoice:
      | Identifier | C_BPartner_ID | C_DocTypeTarget_ID.Name | DateInvoiced | C_ConversionType_ID.Name | IsSOTrx | C_Currency.ISO_Code |
      | creditMemo | customer      | Gutschrift              | 2026-12-04   | Spot                     | true    | EUR                 |
    And metasfresh contains C_InvoiceLines
      | C_Invoice_ID | M_Product_ID | QtyInvoiced |
      | creditMemo   | product1     | 1 PCE       |
    And the invoice identified by creditMemo is completed
    And validate created invoices
      | C_Invoice_ID | GrandTotal | IsPaid |
      | creditMemo   | 11.90 EUR  | false  |
    And metasfresh contains C_BankStatement:
      | Identifier | C_BP_BankAccount_ID | StatementDate       | BeginningBalance |
      | kb         | cashAcct            | 2026-12-04T23:59:00 | 512.00           |
    And metasfresh contains C_BankStatementLines:
      | Identifier | C_BankStatement_ID | StmtAmt | C_BPartner_ID | C_Invoice_ID |
      | kbl        | kb                 | -11.90  | customer      | creditMemo   |
    When the C_BankStatement kb is completed
    Then validate cash journal C_BankStatement:
      | Identifier | BeginningBalance | EndingBalance | StatementDifference | DocStatus |
      | kb         | 512.00           | 500.10        | -11.90              | CO        |
    And after not more than 5s, C_Payment is found
      | C_Payment_ID.Identifier | OPT.C_BankStatementLine_ID.Identifier |
      | payout                  | kbl                                   |
    And validate payments
      | C_Payment_ID | IsReceipt | PayAmt | DocStatus | IsAllocated | C_BPartner_ID | C_Invoice_ID |
      | payout       | false     | 11.90  | CO        | true        | customer      | creditMemo   |
    And validate created invoices
      | C_Invoice_ID | IsPaid |
      | creditMemo   | true   |
    And validate cash journal C_BankStatementLines:
      | Identifier | IsReconciled | C_Payment_ID |
      | kbl        | Y            | payout       |
