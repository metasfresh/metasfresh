@from:cucumber
@allure.label.epic:E0225_Accounting
@allure.label.feature:F01060_GL_Journal_SAP
@ghActions:run_on_executor5
Feature: SAP GL journal - VAT direction of a line with a tax (SAP_GLJournalLine.TaxSOPOType)
##
## A line of a SAP GL journal that has a tax carries the VAT direction S (sales) or P (purchase) in SAP_GLJournalLine.TaxSOPOType.
## The posting reads it: the VAT code (C_VAT_Code.IsSOTrx) and the VAT account of the tax leg follow the direction, not the sign of the line.
##
## - Real case: a credit line of 3954.00 on a revenue account, tax 19 %, "calculate tax" = yes ("10.26 PKW Nutzung", private use of a company car):
##   net 3322.69 gets code 81, tax 631.31 gets code 81a (tax amount, sales side) on the output VAT account.
## - Each scenario creates its own tax, VAT codes and accounts. The codes of a tax are created in the order 66voll, 66a, 81, 81a.
## - Account identifiers name the AccountType: revenue (R), expense (E), asset (A), liability (L), equity (O), memo (M).
##   due / credit are the output / input VAT accounts of the tax (C_Tax_Acct.T_Due_Acct / C_Tax_Acct.T_Credit_Acct), set per scenario.
## - A SAP GL journal is accounted as a purchase document: a tax leg without a VAT direction takes the first purchase code (66a) in every case.
## - The scenarios "a line without a tax ..." and "GUARD: ..." pin the posting of lines that have no value: they hold with and without the VAT direction.

  Background:
    Given infrastructure and metasfresh are running
    And set sys config boolean value true for sys config SKIP_WP_PROCESSOR_FOR_AUTOMATION
    And the existing user with login 'metasfresh' receives a random a API token for the existing role with name 'WebUI'
    And metasfresh has date and time 2026-10-30T10:00:00+01:00[Europe/Berlin]
    And documents are accounted immediately
    And a 1:1 "EUR" <-> "CHF" conversion rate is in place between "2026-10-01" and "2026-10-31"
    And load C_AcctSchema:
      | Identifier |
      | acctSchema |
    And metasfresh contains C_TaxCategory
      | Identifier  |
      | taxCategory |


# ############################################################################################################################################
# The customer's case and its siblings: pre-filled value, VAT code and VAT account of the tax leg
# ############################################################################################################################################
  @Id:S34245_TC1
  Scenario: a credit line on a revenue account with 19 % tax and "calculate tax" is Sales: net code 81, tax code 81a on the output VAT account

    And metasfresh contains C_Tax
      | Identifier | C_TaxCategory_ID | Rate | C_Country_ID.CountryCode | To_Country_ID.CountryCode | SOPOType |
      | tax19      | taxCategory      | 19   | DE                       | DE                        | B        |
    And metasfresh contains C_VAT_Codes:
      | Identifier | C_Tax_ID | IsSOTrx | AmountType |
      | v66voll    | tax19    | N       | T          |
      | v66a       | tax19    | N       | N          |
      | v81        | tax19    | Y       | N          |
      | v81a       | tax19    | Y       | T          |
    And metasfresh contains new C_ElementValues:
      | Identifier | AccountType |
      | due        | L           |
      | credit     | A           |
      | revenue    | R           |
      | counter    | E           |
    And the VAT accounts of tax "tax19" are:
      | T_Due_Acct | T_Credit_Acct |
      | due        | credit        |
    And metasfresh contains SAP_GLJournal:
      | Identifier | DateDoc    | C_Currency_ID |
      | journal    | 2026-10-30 | EUR           |
    And metasfresh contains SAP_GLJournalLines:
      | Identifier  | SAP_GLJournal_ID | PostingSign | Amount  | Account_ID | C_Tax_ID | SAP_CalculateTax | Description       |
      | revLine     | journal          | C           | 3954.00 | revenue    | tax19    | Y                | 10.26 PKW Nutzung |
      | counterLine | journal          | D           | 3954.00 | counter    |          |                  |                   |
    And the SAP_GLJournalLines are:
      | Identifier | TaxSOPOType |
      | revLine    | S           |
    And the SAP GL journal "journal" is completed
    And Wait until documents journal is posted

    Then Fact_Acct records are matching
      | Record_ID | AccountConceptualName | Account_ID | AmtAcctDr | AmtAcctCr | C_Tax_ID | C_VAT_Code_ID | VATCodeAmountType |
      | journal   | *                     | revenue    |           | 3322.69   | tax19    | v81           | N                 |
      | journal   | *                     | due        |           | 631.31    | tax19    | v81a          | T                 |
      | journal   | *                     | counter    | 3954.00   |           |          | -             | -                 |

# ############################################################################################################################################
# S34245_TC2: a debit line on an expense account with 19 % tax and "calculate tax" is Purchase: net code 66a, tax code 66voll on the input VA...
# ############################################################################################################################################
  @Id:S34245_TC2
  Scenario: a debit line on an expense account with 19 % tax and "calculate tax" is Purchase: net code 66a, tax code 66voll on the input VAT account

    And metasfresh contains C_Tax
      | Identifier | C_TaxCategory_ID | Rate | C_Country_ID.CountryCode | To_Country_ID.CountryCode | SOPOType |
      | tax19      | taxCategory      | 19   | DE                       | DE                        | B        |
    And metasfresh contains C_VAT_Codes:
      | Identifier | C_Tax_ID | IsSOTrx | AmountType |
      | v66voll    | tax19    | N       | T          |
      | v66a       | tax19    | N       | N          |
      | v81        | tax19    | Y       | N          |
      | v81a       | tax19    | Y       | T          |
    And metasfresh contains new C_ElementValues:
      | Identifier | AccountType |
      | due        | L           |
      | credit     | A           |
      | expense    | E           |
      | counter    | E           |
    And the VAT accounts of tax "tax19" are:
      | T_Due_Acct | T_Credit_Acct |
      | due        | credit        |
    And metasfresh contains SAP_GLJournal:
      | Identifier | DateDoc    | C_Currency_ID |
      | journal    | 2026-10-30 | EUR           |
    And metasfresh contains SAP_GLJournalLines:
      | Identifier  | SAP_GLJournal_ID | PostingSign | Amount | Account_ID | C_Tax_ID | SAP_CalculateTax |
      | expLine     | journal          | D           | 119.00 | expense    | tax19    | Y                |
      | counterLine | journal          | C           | 119.00 | counter    |          |                  |
    And the SAP_GLJournalLines are:
      | Identifier | TaxSOPOType |
      | expLine    | P           |
    And the SAP GL journal "journal" is completed
    And Wait until documents journal is posted

    Then Fact_Acct records are matching
      | Record_ID | AccountConceptualName | Account_ID | AmtAcctDr | AmtAcctCr | C_Tax_ID | C_VAT_Code_ID | VATCodeAmountType |
      | journal   | *                     | expense    | 100.00    |           | tax19    | v66a          | N                 |
      | journal   | *                     | credit     | 19.00     |           | tax19    | v66voll       | T                 |
      | journal   | *                     | counter    |           | 119.00    |          | -             | -                 |

# ############################################################################################################################################
# S34245_TC3: a manual tax line on the output VAT account is Sales and gets the tax code of the sales side
# ############################################################################################################################################
  @Id:S34245_TC3
  Scenario: a manual tax line on the output VAT account is Sales and gets the tax code of the sales side

    And metasfresh contains C_Tax
      | Identifier | C_TaxCategory_ID | Rate | C_Country_ID.CountryCode | To_Country_ID.CountryCode | SOPOType |
      | tax19      | taxCategory      | 19   | DE                       | DE                        | B        |
    And metasfresh contains C_VAT_Codes:
      | Identifier | C_Tax_ID | IsSOTrx | AmountType |
      | v66voll    | tax19    | N       | T          |
      | v66a       | tax19    | N       | N          |
      | v81        | tax19    | Y       | N          |
      | v81a       | tax19    | Y       | T          |
    And metasfresh contains new C_ElementValues:
      | Identifier | AccountType |
      | due        | L           |
      | credit     | A           |
      | counter    | E           |
    And the VAT accounts of tax "tax19" are:
      | T_Due_Acct | T_Credit_Acct |
      | due        | credit        |
    And metasfresh contains SAP_GLJournal:
      | Identifier | DateDoc    | C_Currency_ID |
      | journal    | 2026-10-30 | EUR           |
    # output VAT entered by hand: SAP_DetermineTaxBase = Y makes the line a tax line
    And metasfresh contains SAP_GLJournalLines:
      | Identifier  | SAP_GLJournal_ID | PostingSign | Amount | Account_ID | C_Tax_ID | SAP_DetermineTaxBase |
      | taxLine     | journal          | C           | 631.31 | due        | tax19    | Y                    |
      | counterLine | journal          | D           | 631.31 | counter    |          |                      |
    And the SAP_GLJournalLines are:
      | Identifier | TaxSOPOType |
      | taxLine    | S           |
    And the SAP GL journal "journal" is completed
    And Wait until documents journal is posted

    Then Fact_Acct records are matching
      | Record_ID | AccountConceptualName | Account_ID | AmtAcctDr | AmtAcctCr | C_Tax_ID | C_VAT_Code_ID | VATCodeAmountType |
      | journal   | *                     | due        |           | 631.31    | tax19    | v81a          | T                 |
      | journal   | *                     | counter    | 631.31    |           |          | -             | -                 |

# ############################################################################################################################################
# S34245_TC4: a cash sale booked by journal (credit line on a revenue account against an asset account) is Sales
# ############################################################################################################################################
  @Id:S34245_TC4
  Scenario: a cash sale booked by journal (credit line on a revenue account against an asset account) is Sales

    And metasfresh contains C_Tax
      | Identifier | C_TaxCategory_ID | Rate | C_Country_ID.CountryCode | To_Country_ID.CountryCode | SOPOType |
      | tax19      | taxCategory      | 19   | DE                       | DE                        | B        |
    And metasfresh contains C_VAT_Codes:
      | Identifier | C_Tax_ID | IsSOTrx | AmountType |
      | v66voll    | tax19    | N       | T          |
      | v66a       | tax19    | N       | N          |
      | v81        | tax19    | Y       | N          |
      | v81a       | tax19    | Y       | T          |
    And metasfresh contains new C_ElementValues:
      | Identifier | AccountType |
      | due        | L           |
      | credit     | A           |
      | revenue    | R           |
      | cash       | A           |
    And the VAT accounts of tax "tax19" are:
      | T_Due_Acct | T_Credit_Acct |
      | due        | credit        |
    And metasfresh contains SAP_GLJournal:
      | Identifier | DateDoc    | C_Currency_ID |
      | journal    | 2026-10-30 | EUR           |
    And metasfresh contains SAP_GLJournalLines:
      | Identifier | SAP_GLJournal_ID | PostingSign | Amount | Account_ID | C_Tax_ID | SAP_CalculateTax |
      | revLine    | journal          | C           | 119.00 | revenue    | tax19    | Y                |
      | cashLine   | journal          | D           | 119.00 | cash       |          |                  |
    And the SAP_GLJournalLines are:
      | Identifier | TaxSOPOType |
      | revLine    | S           |
    And the SAP GL journal "journal" is completed
    And Wait until documents journal is posted

    Then Fact_Acct records are matching
      | Record_ID | AccountConceptualName | Account_ID | AmtAcctDr | AmtAcctCr | C_Tax_ID | C_VAT_Code_ID | VATCodeAmountType |
      | journal   | *                     | revenue    |           | 100.00    | tax19    | v81           | N                 |
      | journal   | *                     | due        |           | 19.00     | tax19    | v81a          | T                 |
      | journal   | *                     | cash       | 119.00    |           |          | -             | -                 |

# ############################################################################################################################################
# S34245_TC5: a reverse-charge purchase booked by journal is Purchase: net code 89, input tax code 61, the output leg has no code
# ############################################################################################################################################
  @Id:S34245_TC5
  Scenario: a reverse-charge purchase booked by journal is Purchase: net code 89, input tax code 61, the output leg has no code

    And metasfresh contains C_Tax
      | Identifier | C_TaxCategory_ID | Rate | C_Country_ID.CountryCode | To_Country_ID.CountryCode | SOPOType | IsReverseCharge |
      | rcTax      | taxCategory      | 19   | DE                       | DE                        | B        | Y               |
    # only the codes of the reverse-charge case: net 89, sales net 41 (no tax-amount code of the sales side), input tax 61
    And metasfresh contains C_VAT_Codes:
      | Identifier | C_Tax_ID | IsSOTrx | AmountType |
      | v89        | rcTax    | N       | N          |
      | v41        | rcTax    | Y       | N          |
      | v61        | rcTax    | N       | T          |
    And metasfresh contains new C_ElementValues:
      | Identifier | AccountType |
      | due        | L           |
      | credit     | A           |
      | expense    | E           |
      | counter    | E           |
    And the VAT accounts of tax "rcTax" are:
      | T_Due_Acct | T_Credit_Acct |
      | due        | credit        |
    And metasfresh contains SAP_GLJournal:
      | Identifier | DateDoc    | C_Currency_ID |
      | journal    | 2026-10-30 | EUR           |
    And metasfresh contains SAP_GLJournalLines:
      | Identifier  | SAP_GLJournal_ID | PostingSign | Amount | Account_ID | C_Tax_ID | SAP_CalculateTax |
      | expLine     | journal          | D           | 100.00 | expense    | rcTax    | Y                |
      | counterLine | journal          | C           | 100.00 | counter    |          |                  |
    And the SAP_GLJournalLines are:
      | Identifier | TaxSOPOType |
      | expLine    | P           |
    And the SAP GL journal "journal" is completed
    And Wait until documents journal is posted

    Then Fact_Acct records are matching
      | Record_ID | AccountConceptualName | Account_ID | AmtAcctDr | AmtAcctCr | C_Tax_ID | C_VAT_Code_ID | VATCodeAmountType |
      | journal   | *                     | expense    | 100.00    |           | rcTax    | v89           | N                 |
      | journal   | *                     | credit     | 19.00     |           | rcTax    | v61           | T                 |
      | journal   | *                     | due        |           | 19.00     | rcTax    | -             | -                 |
      | journal   | *                     | counter    |           | 100.00    |          | -             | -                 |

# ############################################################################################################################################
# S34245_TC5b: a reverse-charge line on the credit side: the input leg stays on the input VAT account with the sign of the line
# ############################################################################################################################################
  @Id:S34245_TC5b
  Scenario: a reverse-charge line on the credit side: the input leg stays on the input VAT account with the sign of the line

    And metasfresh contains C_Tax
      | Identifier | C_TaxCategory_ID | Rate | C_Country_ID.CountryCode | To_Country_ID.CountryCode | SOPOType | IsReverseCharge |
      | rcTax      | taxCategory      | 19   | DE                       | DE                        | B        | Y               |
    And metasfresh contains C_VAT_Codes:
      | Identifier | C_Tax_ID | IsSOTrx | AmountType |
      | v89        | rcTax    | N       | N          |
      | v41        | rcTax    | Y       | N          |
      | v61        | rcTax    | N       | T          |
    And metasfresh contains new C_ElementValues:
      | Identifier | AccountType |
      | due        | L           |
      | credit     | A           |
      | expense    | E           |
      | counter    | E           |
    And the VAT accounts of tax "rcTax" are:
      | T_Due_Acct | T_Credit_Acct |
      | due        | credit        |
    And metasfresh contains SAP_GLJournal:
      | Identifier | DateDoc    | C_Currency_ID |
      | journal    | 2026-10-30 | EUR           |
    And metasfresh contains SAP_GLJournalLines:
      | Identifier  | SAP_GLJournal_ID | PostingSign | Amount | Account_ID | C_Tax_ID | SAP_CalculateTax |
      | expLine     | journal          | C           | 100.00 | expense    | rcTax    | Y                |
      | counterLine | journal          | D           | 100.00 | counter    |          |                  |
    And the SAP_GLJournalLines are:
      | Identifier | TaxSOPOType |
      | expLine    | P           |
    And the SAP GL journal "journal" is completed
    And Wait until documents journal is posted

    Then Fact_Acct records are matching
      | Record_ID | AccountConceptualName | Account_ID | AmtAcctDr | AmtAcctCr | C_Tax_ID | C_VAT_Code_ID | VATCodeAmountType |
      | journal   | *                     | expense    |           | 100.00    | rcTax    | v89           | N                 |
      | journal   | *                     | credit     |           | 19.00     | rcTax    | v61           | T                 |
      | journal   | *                     | due        | 19.00     |           | rcTax    | -             | -                 |
      | journal   | *                     | counter    | 100.00    |           |          | -             | -                 |

# ############################################################################################################################################
# Decision order: one case per row of the decision order (the journals are not completed, only the pre-filled values are asserted)
# ############################################################################################################################################
  @Id:S34245_TC11
  Scenario: the pre-filled value follows the decision order: reverse charge, tax direction, tax account, account type, debit / credit

    And load AD_Org:
      | AD_Org_ID.Identifier | Value |
      | org                  | 001   |
    And metasfresh contains C_Tax
      | Identifier | C_TaxCategory_ID | Rate | C_Country_ID.CountryCode | To_Country_ID.CountryCode | SOPOType | IsReverseCharge |
      | rcTax      | taxCategory      | 19   | DE                       | DE                        | B        | Y               |
      | taxSales   | taxCategory      | 19   | DE                       | DE                        | S        | N               |
      | taxPurch   | taxCategory      | 19   | DE                       | DE                        | P        | N               |
      | taxBoth    | taxCategory      | 19   | DE                       | DE                        | B        | N               |
    And metasfresh contains new C_ElementValues:
      | Identifier | AccountType |
      | dueBoth    | L           |
      | creditBoth | A           |
      | duePurch   | L           |
      | creditPurc | A           |
      | revenue    | R           |
      | expense    | E           |
      | asset      | A           |
      | liability  | L           |
      | equity     | O           |
      | memo       | M           |
    And the VAT accounts of tax "taxBoth" are:
      | T_Due_Acct | T_Credit_Acct |
      | dueBoth    | creditBoth    |
    And the VAT accounts of tax "taxPurch" are:
      | T_Due_Acct | T_Credit_Acct |
      | duePurch   | creditPurc    |
    And metasfresh contains SAP_GLJournal:
      | Identifier | DateDoc    | C_Currency_ID |
      | journal    | 2026-10-30 | EUR           |
    # no counter line: the journal is not completed
    And metasfresh contains SAP_GLJournalLines:
      | Identifier      | SAP_GLJournal_ID | PostingSign | Amount | Account_ID | C_Tax_ID | Account_AD_Org_ID |
      | rcLine          | journal          | D           | 100.00 | expense    | rcTax    |                   |
      | taxSalesLine    | journal          | D           | 100.00 | expense    | taxSales |                   |
      | taxPurchLine    | journal          | C           | 100.00 | duePurch   | taxPurch |                   |
      | onCreditAcct    | journal          | C           | 100.00 | creditBoth | taxBoth  |                   |
      | onDueAcct       | journal          | D           | 100.00 | dueBoth    | taxBoth  |                   |
      | onDueAcctOrg    | journal          | D           | 100.00 | dueBoth    | taxBoth  | org               |
      | revenueDebit    | journal          | D           | 100.00 | revenue    | taxBoth  |                   |
      | expenseCredit   | journal          | C           | 100.00 | expense    | taxBoth  |                   |
      | assetCredit     | journal          | C           | 100.00 | asset      | taxBoth  |                   |
      | assetDebit      | journal          | D           | 100.00 | asset      | taxBoth  |                   |
      | liabilityCredit | journal          | C           | 100.00 | liability  | taxBoth  |                   |
      | equityDebit     | journal          | D           | 100.00 | equity     | taxBoth  |                   |
      | memoCredit      | journal          | C           | 100.00 | memo       | taxBoth  |                   |
    # same C_ElementValue as the output VAT account, another C_ValidCombination_ID: the decision must go by the account, not by the combination
    And the line "onDueAcctOrg" has another C_ValidCombination_ID than the T_Due_Acct of tax "taxBoth" with the same Account_ID
    Then the SAP_GLJournalLines are:
      | Identifier      | TaxSOPOType |
      | rcLine          | P           |
      | taxSalesLine    | S           |
      | taxPurchLine    | P           |
      | onCreditAcct    | P           |
      | onDueAcct       | S           |
      | onDueAcctOrg    | S           |
      | revenueDebit    | S           |
      | expenseCredit   | P           |
      | assetCredit     | S           |
      | assetDebit      | P           |
      | liabilityCredit | S           |
      | equityDebit     | P           |
      | memoCredit      | S           |

# ############################################################################################################################################
# S34245_TC11b: a tax whose output and input VAT account are the same account skips the tax account step and goes by debit / credit
# ############################################################################################################################################
  @Id:S34245_TC11b
  Scenario: a tax whose output and input VAT account are the same account skips the tax account step and goes by debit / credit

    And metasfresh contains C_Tax
      | Identifier | C_TaxCategory_ID | Rate | C_Country_ID.CountryCode | To_Country_ID.CountryCode | SOPOType |
      | taxBoth    | taxCategory      | 19   | DE                       | DE                        | B        |
    And metasfresh contains new C_ElementValues:
      | Identifier | AccountType |
      | shared     | L           |
    And the VAT accounts of tax "taxBoth" are:
      | T_Due_Acct | T_Credit_Acct |
      | shared     | shared        |
    And metasfresh contains SAP_GLJournal:
      | Identifier | DateDoc    | C_Currency_ID |
      | journal    | 2026-10-30 | EUR           |
    And metasfresh contains SAP_GLJournalLines:
      | Identifier | SAP_GLJournal_ID | PostingSign | Amount | Account_ID | C_Tax_ID |
      | sharedLine | journal          | C           | 100.00 | shared     | taxBoth  |
    Then the SAP_GLJournalLines are:
      | Identifier | TaxSOPOType |
      | sharedLine | S           |


# ############################################################################################################################################
# The user's value is kept; a new tax pre-fills again; the tax is cleared; completion refuses a tax line without the value
# ############################################################################################################################################
  @Id:S34245_TC12
  Scenario: a value set by the user is kept when the account or debit / credit changes

    And metasfresh contains C_Tax
      | Identifier | C_TaxCategory_ID | Rate | C_Country_ID.CountryCode | To_Country_ID.CountryCode | SOPOType |
      | tax19      | taxCategory      | 19   | DE                       | DE                        | B        |
    And metasfresh contains C_VAT_Codes:
      | Identifier | C_Tax_ID | IsSOTrx | AmountType |
      | v66voll    | tax19    | N       | T          |
      | v66a       | tax19    | N       | N          |
      | v81        | tax19    | Y       | N          |
      | v81a       | tax19    | Y       | T          |
    And metasfresh contains new C_ElementValues:
      | Identifier | AccountType |
      | due        | L           |
      | credit     | A           |
      | revenue    | R           |
      | expense    | E           |
      | counter    | E           |
    And the VAT accounts of tax "tax19" are:
      | T_Due_Acct | T_Credit_Acct |
      | due        | credit        |
    And metasfresh contains SAP_GLJournal:
      | Identifier | DateDoc    | C_Currency_ID |
      | journal    | 2026-10-30 | EUR           |
    And metasfresh contains SAP_GLJournalLines:
      | Identifier  | SAP_GLJournal_ID | PostingSign | Amount | Account_ID | C_Tax_ID | SAP_CalculateTax |
      | taxedLine   | journal          | D           | 119.00 | expense    | tax19    | Y                |
      | counterLine | journal          | C           | 119.00 | counter    |          |                  |
    And the SAP_GLJournalLines are:
      | Identifier | TaxSOPOType |
      | taxedLine  | P           |

    # the user sets Sales, then moves the line to a revenue account on the credit side: the value stays Sales
    When the SAP_GLJournalLines are updated:
      | Identifier | TaxSOPOType |
      | taxedLine  | S           |
    Then the SAP_GLJournalLines are:
      | Identifier | TaxSOPOType |
      | taxedLine  | S           |
    When the SAP_GLJournalLines are updated:
      | Identifier  | Account_ID | PostingSign |
      | taxedLine   | revenue    | C           |
      | counterLine |            | D           |
    Then the SAP_GLJournalLines are:
      | Identifier | TaxSOPOType |
      | taxedLine  | S           |
    When the SAP GL journal "journal" is completed
    And Wait until documents journal is posted

    Then Fact_Acct records are matching
      | Record_ID | AccountConceptualName | Account_ID | AmtAcctDr | AmtAcctCr | C_Tax_ID | C_VAT_Code_ID | VATCodeAmountType |
      | journal   | *                     | revenue    |           | 100.00    | tax19    | v81           | N                 |
      | journal   | *                     | due        |           | 19.00     | tax19    | v81a          | T                 |
      | journal   | *                     | counter    | 119.00    |           |          | -             | -                 |

# ############################################################################################################################################
# S34245_TC12b: a new tax on the line pre-fills the value again, also over a value the user set
# ############################################################################################################################################
  @Id:S34245_TC12b
  Scenario: a new tax on the line pre-fills the value again, also over a value the user set

    And metasfresh contains C_Tax
      | Identifier | C_TaxCategory_ID | Rate | C_Country_ID.CountryCode | To_Country_ID.CountryCode | SOPOType |
      | taxBoth    | taxCategory      | 19   | DE                       | DE                        | B        |
      | taxSales   | taxCategory      | 19   | DE                       | DE                        | S        |
      | taxOther   | taxCategory      | 19   | DE                       | DE                        | B        |
    And metasfresh contains new C_ElementValues:
      | Identifier | AccountType |
      | expense    | E           |
      | counter    | E           |
    And metasfresh contains SAP_GLJournal:
      | Identifier | DateDoc    | C_Currency_ID |
      | journal    | 2026-10-30 | EUR           |
    And metasfresh contains SAP_GLJournalLines:
      | Identifier  | SAP_GLJournal_ID | PostingSign | Amount | Account_ID | C_Tax_ID | SAP_CalculateTax |
      | taxedLine   | journal          | D           | 119.00 | expense    | taxBoth  | Y                |
      | counterLine | journal          | C           | 119.00 | counter    |          |                  |
    And the SAP_GLJournalLines are:
      | Identifier | TaxSOPOType |
      | taxedLine  | P           |

    # a tax with the direction Sales: Sales
    When the SAP_GLJournalLines are updated:
      | Identifier | C_Tax_ID |
      | taxedLine  | taxSales |
    Then the SAP_GLJournalLines are:
      | Identifier | TaxSOPOType |
      | taxedLine  | S           |
    # a tax with both directions on an expense account: Purchase
    When the SAP_GLJournalLines are updated:
      | Identifier | C_Tax_ID |
      | taxedLine  | taxOther |
    Then the SAP_GLJournalLines are:
      | Identifier | TaxSOPOType |
      | taxedLine  | P           |

# ############################################################################################################################################
# S34245_TC13: completion refuses a line with a tax and without the value and names the line; a line without a tax completes
# ############################################################################################################################################
  @Id:S34245_TC13
  Scenario: completion refuses a line with a tax and without the value and names the line; a line without a tax completes

    And metasfresh contains C_Tax
      | Identifier | C_TaxCategory_ID | Rate | C_Country_ID.CountryCode | To_Country_ID.CountryCode | SOPOType |
      | tax19      | taxCategory      | 19   | DE                       | DE                        | B        |
    And metasfresh contains new C_ElementValues:
      | Identifier | AccountType |
      | expense    | E           |
      | counter    | E           |
    And metasfresh contains SAP_GLJournal:
      | Identifier | DateDoc    | C_Currency_ID |
      | journal    | 2026-10-30 | EUR           |
      | plain      | 2026-10-30 | EUR           |
    # the state of an old journal that was reactivated: a line with a tax and without the value
    And metasfresh contains SAP_GLJournalLines:
      | Identifier   | SAP_GLJournal_ID | PostingSign | Amount | Account_ID | C_Tax_ID | TaxSOPOType |
      | taxedLine    | journal          | D           | 100.00 | expense    | tax19    | P           |
      | counterLine  | journal          | C           | 100.00 | counter    |          |             |
      | plainLine    | plain            | D           | 100.00 | expense    |          |             |
      | plainCounter | plain            | C           | 100.00 | counter    |          |             |
    And the SAP_GLJournalLines are:
      | Identifier | TaxSOPOType |
      | taxedLine  | P           |
      | plainLine  | -           |
    And the SAP_GLJournalLines are updated:
      | Identifier | TaxSOPOType |
      | taxedLine  | -           |

    Then completing the SAP GL journal "journal" fails with a message containing the lines:
      | SAP_GLJournalLine |
      | taxedLine         |

    When the SAP_GLJournalLines are updated:
      | Identifier | TaxSOPOType |
      | taxedLine  | P           |
    And the SAP GL journal "journal" is completed
    # no tax, no value: nothing to refuse
    And the SAP GL journal "plain" is completed

# ############################################################################################################################################
# S34245_TC14: a line without a tax has no value and posts without a VAT code
# ############################################################################################################################################
  @Id:S34245_TC14
  Scenario: a line without a tax has no value and posts without a VAT code

    And metasfresh contains new C_ElementValues:
      | Identifier | AccountType |
      | expense    | E           |
      | counter    | E           |
    And metasfresh contains SAP_GLJournal:
      | Identifier | DateDoc    | C_Currency_ID |
      | journal    | 2026-10-30 | EUR           |
    And metasfresh contains SAP_GLJournalLines:
      | Identifier  | SAP_GLJournal_ID | PostingSign | Amount | Account_ID |
      | plainLine   | journal          | D           | 100.00 | expense    |
      | counterLine | journal          | C           | 100.00 | counter    |
    And the SAP_GLJournalLines are:
      | Identifier | TaxSOPOType |
      | plainLine  | -           |
    And the SAP GL journal "journal" is completed
    And Wait until documents journal is posted

    Then Fact_Acct records are matching
      | Record_ID | AccountConceptualName | Account_ID | AmtAcctDr | AmtAcctCr | C_VAT_Code_ID | VATCodeAmountType |
      | journal   | *                     | expense    | 100.00    |           | -             | -                 |
      | journal   | *                     | counter    |           | 100.00    | -             | -                 |

# ############################################################################################################################################
# S34245_TC14b: clearing the tax of a line clears the value
# ############################################################################################################################################
  @Id:S34245_TC14b
  Scenario: clearing the tax of a line clears the value

    And metasfresh contains C_Tax
      | Identifier | C_TaxCategory_ID | Rate | C_Country_ID.CountryCode | To_Country_ID.CountryCode | SOPOType |
      | tax19      | taxCategory      | 19   | DE                       | DE                        | B        |
    And metasfresh contains new C_ElementValues:
      | Identifier | AccountType |
      | expense    | E           |
      | counter    | E           |
    And metasfresh contains SAP_GLJournal:
      | Identifier | DateDoc    | C_Currency_ID |
      | journal    | 2026-10-30 | EUR           |
    And metasfresh contains SAP_GLJournalLines:
      | Identifier  | SAP_GLJournal_ID | PostingSign | Amount | Account_ID | C_Tax_ID |
      | taxedLine   | journal          | D           | 100.00 | expense    | tax19    |
      | counterLine | journal          | C           | 100.00 | counter    |          |
    And the SAP_GLJournalLines are:
      | Identifier | TaxSOPOType |
      | taxedLine  | P           |

    When the SAP_GLJournalLines are updated:
      | Identifier | C_Tax_ID |
      | taxedLine  | -        |

    Then the SAP_GLJournalLines are:
      | Identifier | TaxSOPOType | C_Tax_ID |
      | taxedLine  | -           | -        |

# ############################################################################################################################################
# Copy keeps the value; the generated tax line follows its base line; an account typed Expense on the customer's chart
# ############################################################################################################################################
  @Id:S34245_TC15
  Scenario: a copied journal keeps the value of every line, completes, and its manual tax line posts like the original

    And metasfresh contains C_Tax
      | Identifier | C_TaxCategory_ID | Rate | C_Country_ID.CountryCode | To_Country_ID.CountryCode | SOPOType |
      | tax19      | taxCategory      | 19   | DE                       | DE                        | B        |
    And metasfresh contains C_VAT_Codes:
      | Identifier | C_Tax_ID | IsSOTrx | AmountType |
      | v66voll    | tax19    | N       | T          |
      | v66a       | tax19    | N       | N          |
      | v81        | tax19    | Y       | N          |
      | v81a       | tax19    | Y       | T          |
    And metasfresh contains new C_ElementValues:
      | Identifier | AccountType |
      | due        | L           |
      | credit     | A           |
      | revenue    | R           |
      | expense    | E           |
      | counter    | E           |
    And the VAT accounts of tax "tax19" are:
      | T_Due_Acct | T_Credit_Acct |
      | due        | credit        |
    And metasfresh contains SAP_GLJournal:
      | Identifier | DateDoc    | C_Currency_ID |
      | journal    | 2026-10-30 | EUR           |
    # (a) the customer's line, (b) a base line that is not generated, (c) a manual tax line, (d) a line pre-filled Purchase that the user sets to Sales
    And metasfresh contains SAP_GLJournalLines:
      | Identifier  | SAP_GLJournal_ID | PostingSign | Amount  | Account_ID | C_Tax_ID | SAP_CalculateTax | SAP_DetermineTaxBase |
      | lineA       | journal          | C           | 3954.00 | revenue    | tax19    | Y                |                      |
      | lineB       | journal          | C           | 3322.69 | revenue    | tax19    |                  |                      |
      | lineC       | journal          | C           | 631.31  | due        | tax19    |                  | Y                    |
      | lineD       | journal          | C           | 119.00  | expense    | tax19    |                  |                      |
      | counterLine | journal          | D           | 8027.00 | counter    |          |                  |                      |
    And the SAP_GLJournalLines are:
      | Identifier | TaxSOPOType |
      | lineA      | S           |
      | lineB      | S           |
      | lineC      | S           |
      | lineD      | P           |
    And the SAP_GLJournalLines are updated:
      | Identifier | TaxSOPOType |
      | lineD      | S           |
    And the SAP GL journal "journal" is completed
    And Wait until documents journal is posted

    # copy without negating the amounts
    When the SAP GL journal "journal" is copied as "copy" with DateDoc "2026-10-30" and NegateAmounts "N"
    Then the SAP_GLJournalLines are:
      | SAP_GLJournal_ID | Line | TaxSOPOType |
      | copy             | 10   | S           |
      | copy             | 20   | S           |
      | copy             | 30   | S           |
      | copy             | 40   | S           |
      | copy             | 50   | -           |
    When the SAP GL journal "copy" is completed
    And Wait until documents copy is posted
    # line (a) loses "calculate tax" in the copy (known limitation), so its rows are matched by account and amount only
    Then Fact_Acct records are matching
      | Record_ID | AccountConceptualName | Account_ID | AmtAcctDr | AmtAcctCr | C_Tax_ID | C_VAT_Code_ID | VATCodeAmountType |
      | copy      | *                     | revenue    |           | 3954.00   |          |               |                   |
      | copy      | *                     | revenue    |           | 3322.69   |          | -             | -                 |
      | copy      | *                     | due        |           | 631.31    | tax19    | v81a          | T                 |
      | copy      | *                     | expense    |           | 119.00    |          | -             | -                 |
      | copy      | *                     | counter    | 8027.00   |           |          | -             | -                 |

    # copy with negated amounts
    When the SAP GL journal "journal" is copied as "copyNegated" with DateDoc "2026-10-30" and NegateAmounts "Y"
    Then the SAP_GLJournalLines are:
      | SAP_GLJournal_ID | Line | TaxSOPOType |
      | copyNegated      | 10   | S           |
      | copyNegated      | 20   | S           |
      | copyNegated      | 30   | S           |
      | copyNegated      | 40   | S           |
      | copyNegated      | 50   | -           |
    When the SAP GL journal "copyNegated" is completed
    And Wait until documents copyNegated is posted
    # C_AcctSchema.IsAllowNegativePosting=Y: a negated amount stays on its own side as a negative amount.
    # Same accounts and VAT code as the original.
    Then Fact_Acct records are matching
      | Record_ID   | AccountConceptualName | Account_ID | AmtAcctDr | AmtAcctCr | C_Tax_ID | C_VAT_Code_ID | VATCodeAmountType |
      | copyNegated | *                     | revenue    |           | -3954.00  |          |               |                   |
      | copyNegated | *                     | revenue    |           | -3322.69  |          | -             | -                 |
      | copyNegated | *                     | due        |           | -631.31   | tax19    | v81a          | T                 |
      | copyNegated | *                     | expense    |           | -119.00   |          | -             | -                 |
      | copyNegated | *                     | counter    | -8027.00  |           |          | -             | -                 |

# ############################################################################################################################################
# S34245_TC16: the generated tax line of a base line on a revenue account is Sales and goes to the output VAT account
# ############################################################################################################################################
  @Id:S34245_TC16
  Scenario: the generated tax line of a base line on a revenue account is Sales and goes to the output VAT account

    And metasfresh contains C_Tax
      | Identifier | C_TaxCategory_ID | Rate | C_Country_ID.CountryCode | To_Country_ID.CountryCode | SOPOType |
      | tax19      | taxCategory      | 19   | DE                       | DE                        | B        |
    And metasfresh contains C_VAT_Codes:
      | Identifier | C_Tax_ID | IsSOTrx | AmountType |
      | v66voll    | tax19    | N       | T          |
      | v66a       | tax19    | N       | N          |
      | v81        | tax19    | Y       | N          |
      | v81a       | tax19    | Y       | T          |
    And metasfresh contains new C_ElementValues:
      | Identifier | AccountType |
      | due        | L           |
      | credit     | A           |
      | revenue    | R           |
      | counter    | E           |
    And the VAT accounts of tax "tax19" are:
      | T_Due_Acct | T_Credit_Acct |
      | due        | credit        |
    And metasfresh contains SAP_GLJournal:
      | Identifier | DateDoc    | C_Currency_ID |
      | journal    | 2026-10-30 | EUR           |
    And metasfresh contains SAP_GLJournalLines:
      | Identifier  | SAP_GLJournal_ID | PostingSign | Amount | Account_ID | C_Tax_ID |
      | baseLine    | journal          | D           | 100.00 | revenue    | tax19    |
      | counterLine | journal          | C           | 119.00 | counter    |          |

    When the tax lines of SAP GL journal "journal" are generated

    # line 20 is the generated tax line
    Then the SAP_GLJournalLines are:
      | SAP_GLJournal_ID | Line | TaxSOPOType | Account_ID | PostingSign |
      | journal          | 20   | S           | due        | D           |
    When the SAP GL journal "journal" is completed
    And Wait until documents journal is posted
    Then Fact_Acct records are matching
      | Record_ID | AccountConceptualName | Account_ID | AmtAcctDr | AmtAcctCr | C_Tax_ID | C_VAT_Code_ID | VATCodeAmountType |
      | journal   | *                     | revenue    | 100.00    |           |          | -             | -                 |
      | journal   | *                     | due        | 19.00     |           | tax19    | v81a          | T                 |
      | journal   | *                     | counter    |           | 119.00    |          | -             | -                 |

# ############################################################################################################################################
# S34245_TC16b: the generated lines of a reverse-charge base line: tax line Purchase on the input VAT account, counterpart line Sales on the ou...
# ############################################################################################################################################
  @Id:S34245_TC16b
  Scenario: the generated lines of a reverse-charge base line: tax line Purchase on the input VAT account, counterpart line Sales on the output VAT account

    And metasfresh contains C_Tax
      | Identifier | C_TaxCategory_ID | Rate | C_Country_ID.CountryCode | To_Country_ID.CountryCode | SOPOType | IsReverseCharge |
      | rcTax      | taxCategory      | 19   | DE                       | DE                        | B        | Y               |
    And metasfresh contains C_VAT_Codes:
      | Identifier | C_Tax_ID | IsSOTrx | AmountType |
      | v89        | rcTax    | N       | N          |
      | v41        | rcTax    | Y       | N          |
      | v61        | rcTax    | N       | T          |
    And metasfresh contains new C_ElementValues:
      | Identifier | AccountType |
      | due        | L           |
      | credit     | A           |
      | expense    | E           |
      | counter    | E           |
    And the VAT accounts of tax "rcTax" are:
      | T_Due_Acct | T_Credit_Acct |
      | due        | credit        |
    And metasfresh contains SAP_GLJournal:
      | Identifier | DateDoc    | C_Currency_ID |
      | journal    | 2026-10-30 | EUR           |
    And metasfresh contains SAP_GLJournalLines:
      | Identifier  | SAP_GLJournal_ID | PostingSign | Amount | Account_ID | C_Tax_ID |
      | baseLine    | journal          | D           | 100.00 | expense    | rcTax    |
      | counterLine | journal          | C           | 100.00 | counter    |          |

    When the tax lines of SAP GL journal "journal" are generated

    # line 20 is the generated tax line, line 30 its reverse-charge counterpart
    Then the SAP_GLJournalLines are:
      | SAP_GLJournal_ID | Line | TaxSOPOType | Account_ID | PostingSign |
      | journal          | 20   | P           | credit     | D           |
      | journal          | 30   | S           | due        | C           |
    When the SAP GL journal "journal" is completed
    And Wait until documents journal is posted
    Then Fact_Acct records are matching
      | Record_ID | AccountConceptualName | Account_ID | AmtAcctDr | AmtAcctCr | C_Tax_ID | C_VAT_Code_ID | VATCodeAmountType |
      | journal   | *                     | expense    | 100.00    |           |          | -             | -                 |
      | journal   | *                     | credit     | 19.00     |           | rcTax    | v61           | T                 |
      | journal   | *                     | due        |           | 19.00     | rcTax    | -             | -                 |
      | journal   | *                     | counter    |           | 100.00    |          | -             | -                 |

# ############################################################################################################################################
# S34245_TC16c: the user changes the value of the base line and generates again: the new tax line follows the new value
# ############################################################################################################################################
  @Id:S34245_TC16c
  Scenario: the user changes the value of the base line and generates again: the new tax line follows the new value

    And metasfresh contains C_Tax
      | Identifier | C_TaxCategory_ID | Rate | C_Country_ID.CountryCode | To_Country_ID.CountryCode | SOPOType |
      | tax19      | taxCategory      | 19   | DE                       | DE                        | B        |
    And metasfresh contains C_VAT_Codes:
      | Identifier | C_Tax_ID | IsSOTrx | AmountType |
      | v66voll    | tax19    | N       | T          |
      | v66a       | tax19    | N       | N          |
      | v81        | tax19    | Y       | N          |
      | v81a       | tax19    | Y       | T          |
    And metasfresh contains new C_ElementValues:
      | Identifier | AccountType |
      | due        | L           |
      | credit     | A           |
      | revenue    | R           |
      | counter    | E           |
    And the VAT accounts of tax "tax19" are:
      | T_Due_Acct | T_Credit_Acct |
      | due        | credit        |
    And metasfresh contains SAP_GLJournal:
      | Identifier | DateDoc    | C_Currency_ID |
      | journal    | 2026-10-30 | EUR           |
    And metasfresh contains SAP_GLJournalLines:
      | Identifier  | SAP_GLJournal_ID | PostingSign | Amount | Account_ID | C_Tax_ID |
      | baseLine    | journal          | D           | 100.00 | revenue    | tax19    |
      | counterLine | journal          | C           | 119.00 | counter    |          |
    And the tax lines of SAP GL journal "journal" are generated
    And the SAP_GLJournalLines are updated:
      | Identifier | TaxSOPOType |
      | baseLine   | P           |

    When the tax lines of SAP GL journal "journal" are generated

    Then the SAP_GLJournalLines are:
      | SAP_GLJournal_ID | Line | TaxSOPOType | Account_ID | PostingSign |
      | journal          | 20   | P           | credit     | D           |
    When the SAP GL journal "journal" is completed
    And Wait until documents journal is posted
    Then Fact_Acct records are matching
      | Record_ID | AccountConceptualName | Account_ID | AmtAcctDr | AmtAcctCr | C_Tax_ID | C_VAT_Code_ID | VATCodeAmountType |
      | journal   | *                     | revenue    | 100.00    |           |          | -             | -                 |
      | journal   | *                     | credit     | 19.00     |           | tax19    | v66voll       | T                 |
      | journal   | *                     | counter    |           | 119.00    |          | -             | -                 |

# ############################################################################################################################################
# S34245_TC17: an income account typed Expense on the customer's chart: pre-filled Purchase, after the user sets Sales the posting is as in th...
# ############################################################################################################################################
  @Id:S34245_TC17
  Scenario: an income account typed Expense on the customer's chart: pre-filled Purchase, after the user sets Sales the posting is as in the customer's case

    And metasfresh contains C_Tax
      | Identifier | C_TaxCategory_ID | Rate | C_Country_ID.CountryCode | To_Country_ID.CountryCode | SOPOType |
      | tax19      | taxCategory      | 19   | DE                       | DE                        | B        |
    And metasfresh contains C_VAT_Codes:
      | Identifier | C_Tax_ID | IsSOTrx | AmountType |
      | v66voll    | tax19    | N       | T          |
      | v66a       | tax19    | N       | N          |
      | v81        | tax19    | Y       | N          |
      | v81a       | tax19    | Y       | T          |
    # an income account that is typed Expense by mistake
    And metasfresh contains new C_ElementValues:
      | Identifier     | AccountType |
      | due            | L           |
      | credit         | A           |
      | mistypedIncome | E           |
      | counter        | E           |
    And the VAT accounts of tax "tax19" are:
      | T_Due_Acct | T_Credit_Acct |
      | due        | credit        |
    And metasfresh contains SAP_GLJournal:
      | Identifier | DateDoc    | C_Currency_ID |
      | journal    | 2026-10-30 | EUR           |
    And metasfresh contains SAP_GLJournalLines:
      | Identifier  | SAP_GLJournal_ID | PostingSign | Amount  | Account_ID     | C_Tax_ID | SAP_CalculateTax |
      | incomeLine  | journal          | C           | 3954.00 | mistypedIncome | tax19    | Y                |
      | counterLine | journal          | D           | 3954.00 | counter        |          |                  |
    And the SAP_GLJournalLines are:
      | Identifier | TaxSOPOType |
      | incomeLine | P           |
    And the SAP_GLJournalLines are updated:
      | Identifier | TaxSOPOType |
      | incomeLine | S           |
    And the SAP_GLJournalLines are:
      | Identifier | TaxSOPOType |
      | incomeLine | S           |
    And the SAP GL journal "journal" is completed
    And Wait until documents journal is posted

    Then Fact_Acct records are matching
      | Record_ID | AccountConceptualName | Account_ID     | AmtAcctDr | AmtAcctCr | C_Tax_ID | C_VAT_Code_ID | VATCodeAmountType |
      | journal   | *                     | mistypedIncome |           | 3322.69   | tax19    | v81           | N                 |
      | journal   | *                     | due            |           | 631.31    | tax19    | v81a          | T                 |
      | journal   | *                     | counter        | 3954.00   |           |          | -             | -                 |

# ############################################################################################################################################
# Old lines: the generation refuses a "calculate tax" line without the value; re-posting old journals gives today's rows (guard)
# ############################################################################################################################################
  @Id:S34245_TC18
  Scenario: generating the tax lines refuses an old "calculate tax" line without the value and names it; with the value the generation works

    And metasfresh contains C_Tax
      | Identifier | C_TaxCategory_ID | Rate | C_Country_ID.CountryCode | To_Country_ID.CountryCode | SOPOType |
      | tax19      | taxCategory      | 19   | DE                       | DE                        | B        |
    And metasfresh contains new C_ElementValues:
      | Identifier | AccountType |
      | due        | L           |
      | credit     | A           |
      | expense    | E           |
      | counter    | E           |
    And the VAT accounts of tax "tax19" are:
      | T_Due_Acct | T_Credit_Acct |
      | due        | credit        |
    And metasfresh contains SAP_GLJournal:
      | Identifier | DateDoc    | C_Currency_ID |
      | journal    | 2026-10-30 | EUR           |
    And metasfresh contains SAP_GLJournalLines:
      | Identifier  | SAP_GLJournal_ID | PostingSign | Amount | Account_ID | C_Tax_ID | SAP_CalculateTax |
      | baseLine    | journal          | D           | 119.00 | expense    | tax19    | Y                |
      | counterLine | journal          | C           | 119.00 | counter    |          |                  |
    # the migration of old lines leaves the value of a "calculate tax" line empty
    And the SAP_GLJournalLines are updated:
      | Identifier | TaxSOPOType |
      | baseLine   | -           |

    Then generating the tax lines of SAP GL journal "journal" fails with a message containing the lines:
      | SAP_GLJournalLine |
      | baseLine          |

    When the SAP_GLJournalLines are updated:
      | Identifier | TaxSOPOType |
      | baseLine   | P           |
    And the tax lines of SAP GL journal "journal" are generated

    Then the SAP_GLJournalLines are:
      | SAP_GLJournal_ID | Line | TaxSOPOType | Account_ID | PostingSign |
      | journal          | 20   | P           | credit     | D           |

# ############################################################################################################################################
# S34245_TC18b: GUARD: re-posting old journals, whose lines got their value by migration, gives the rows they had before the value existed
# ############################################################################################################################################
  @Id:S34245_TC18b
  Scenario: GUARD: re-posting old journals, whose lines got their value by migration, gives the rows they had before the value existed

    And metasfresh contains C_Tax
      | Identifier | C_TaxCategory_ID | Rate | C_Country_ID.CountryCode | To_Country_ID.CountryCode | SOPOType | IsReverseCharge |
      | tax19      | taxCategory      | 19   | DE                       | DE                        | B        | N               |
      | rcTax      | taxCategory      | 19   | DE                       | DE                        | B        | Y               |
    And metasfresh contains C_VAT_Codes:
      | Identifier | C_Tax_ID | IsSOTrx | AmountType |
      | v66voll    | tax19    | N       | T          |
      | v66a       | tax19    | N       | N          |
      | v81        | tax19    | Y       | N          |
      | v81a       | tax19    | Y       | T          |
    And metasfresh contains C_VAT_Codes:
      | Identifier | C_Tax_ID | IsSOTrx | AmountType |
      | v89        | rcTax    | N       | N          |
      | v41        | rcTax    | Y       | N          |
      | v61        | rcTax    | N       | T          |
    And metasfresh contains new C_ElementValues:
      | Identifier | AccountType |
      | due        | L           |
      | credit     | A           |
      | revenue    | R           |
      | expense    | E           |
      | counter    | E           |
    And the VAT accounts of tax "tax19" are:
      | T_Due_Acct | T_Credit_Acct |
      | due        | credit        |
    And the VAT accounts of tax "rcTax" are:
      | T_Due_Acct | T_Credit_Acct |
      | due        | credit        |
    And metasfresh contains SAP_GLJournal:
      | Identifier    | DateDoc    | C_Currency_ID |
      | normalDebit   | 2026-10-30 | EUR           |
      | normalCredit  | 2026-10-30 | EUR           |
      | rcDebit       | 2026-10-30 | EUR           |
      | rcCredit      | 2026-10-30 | EUR           |
      | manualTax     | 2026-10-30 | EUR           |
      | manualTaxCalc | 2026-10-30 | EUR           |
      | generated     | 2026-10-30 | EUR           |
      | generatedRc   | 2026-10-30 | EUR           |
    # (1) and (2): "calculate tax" lines with a normal tax, (3) and (4): the same with a reverse-charge tax, (5) and (5b): a manual tax line
    # (the second one also has "calculate tax" = yes), (6) and (7): a base line with a generated tax line (the reverse-charge one with its counterpart line)
    And metasfresh contains SAP_GLJournalLines:
      | Identifier        | SAP_GLJournal_ID | PostingSign | Amount  | Account_ID | C_Tax_ID | SAP_CalculateTax | SAP_DetermineTaxBase |
      | normalDebitLine   | normalDebit      | D           | 119.00  | expense    | tax19    | Y                |                      |
      |                   | normalDebit      | C           | 119.00  | counter    |          |                  |                      |
      | normalCreditLine  | normalCredit     | C           | 3954.00 | revenue    | tax19    | Y                |                      |
      |                   | normalCredit     | D           | 3954.00 | counter    |          |                  |                      |
      | rcDebitLine       | rcDebit          | D           | 100.00  | expense    | rcTax    | Y                |                      |
      |                   | rcDebit          | C           | 100.00  | counter    |          |                  |                      |
      | rcCreditLine      | rcCredit         | C           | 100.00  | expense    | rcTax    | Y                |                      |
      |                   | rcCredit         | D           | 100.00  | counter    |          |                  |                      |
      | manualTaxLine     | manualTax        | C           | 631.31  | due        | tax19    |                  | Y                    |
      |                   | manualTax        | D           | 631.31  | counter    |          |                  |                      |
      | manualTaxCalcLine | manualTaxCalc    | C           | 631.31  | due        | tax19    | Y                | Y                    |
      |                   | manualTaxCalc    | D           | 631.31  | counter    |          |                  |                      |
      | generatedBase     | generated        | D           | 100.00  | expense    | tax19    |                  |                      |
      |                   | generated        | C           | 119.00  | counter    |          |                  |                      |
      | generatedRcBase   | generatedRc      | D           | 100.00  | expense    | rcTax    |                  |                      |
      |                   | generatedRc      | C           | 100.00  | counter    |          |                  |                      |
    And the tax lines of SAP GL journal "generated" are generated
    And the tax lines of SAP GL journal "generatedRc" are generated
    And the SAP GL journal "normalDebit" is completed
    And the SAP GL journal "normalCredit" is completed
    And the SAP GL journal "rcDebit" is completed
    And the SAP GL journal "rcCredit" is completed
    And the SAP GL journal "manualTax" is completed
    And the SAP GL journal "manualTaxCalc" is completed
    And the SAP GL journal "generated" is completed
    And the SAP GL journal "generatedRc" is completed
    And Wait until documents normalDebit, normalCredit, rcDebit, rcCredit, manualTax, manualTaxCalc, generated, generatedRc are posted

    # the value as the migration of old lines sets it: empty on the "calculate tax" lines, Purchase on every other line with a tax (also on the generated lines)
    When the SAP_GLJournalLines are updated:
      | Identifier        | SAP_GLJournal_ID | Line | TaxSOPOType |
      | normalDebitLine   |                  |      | -           |
      | normalCreditLine  |                  |      | -           |
      | rcDebitLine       |                  |      | -           |
      | rcCreditLine      |                  |      | -           |
      | manualTaxLine     |                  |      | P           |
      | manualTaxCalcLine |                  |      | P           |
      | generatedBase     |                  |      | P           |
      |                   | generated        | 20   | P           |
      | generatedRcBase   |                  |      | P           |
      |                   | generatedRc      | 20   | P           |
      |                   | generatedRc      | 30   | P           |
    And the documents normalDebit, normalCredit, rcDebit, rcCredit, manualTax, manualTaxCalc, generated, generatedRc are reposted

    # both legs of a "calculate tax" line take the first code of the purchase side (a reverse-charge tax: the last one, 61)
    Then Fact_Acct records are matching
      | Record_ID     | AccountConceptualName | Account_ID | AmtAcctDr | AmtAcctCr | C_Tax_ID | C_VAT_Code_ID | VATCodeAmountType |
      | normalDebit   | *                     | expense    | 100.00    |           | tax19    | v66a          | N                 |
      | normalDebit   | *                     | credit     | 19.00     |           | tax19    | v66a          | N                 |
      | normalDebit   | *                     | counter    |           | 119.00    |          | -             | -                 |
      | normalCredit  | *                     | revenue    |           | 3322.69   | tax19    | v66a          | N                 |
      | normalCredit  | *                     | due        |           | 631.31    | tax19    | v66a          | N                 |
      | normalCredit  | *                     | counter    | 3954.00   |           |          | -             | -                 |
      | rcDebit       | *                     | expense    | 100.00    |           | rcTax    | v61           | T                 |
      | rcDebit       | *                     | credit     | 19.00     |           | rcTax    | v61           | T                 |
      | rcDebit       | *                     | due        |           | 19.00     | rcTax    | v61           | T                 |
      | rcDebit       | *                     | counter    |           | 100.00    |          | -             | -                 |
      | rcCredit      | *                     | expense    |           | 100.00    | rcTax    | v61           | T                 |
      | rcCredit      | *                     | due        |           | 19.00     | rcTax    | v61           | T                 |
      | rcCredit      | *                     | credit     | 19.00     |           | rcTax    | v61           | T                 |
      | rcCredit      | *                     | counter    | 100.00    |           |          | -             | -                 |
      | manualTax     | *                     | due        |           | 631.31    | tax19    | v66voll       | T                 |
      | manualTax     | *                     | counter    | 631.31    |           |          | -             | -                 |
      | manualTaxCalc | *                     | due        |           | 631.31    | tax19    | v66voll       | T                 |
      | manualTaxCalc | *                     | counter    | 631.31    |           |          | -             | -                 |
      | generated     | *                     | expense    | 100.00    |           |          | -             | -                 |
      | generated     | *                     | credit     | 19.00     |           | tax19    | v66voll       | T                 |
      | generated     | *                     | counter    |           | 119.00    |          | -             | -                 |
      | generatedRc   | *                     | expense    | 100.00    |           |          | -             | -                 |
      | generatedRc   | *                     | credit     | 19.00     |           | rcTax    | v61           | T                 |
      | generatedRc   | *                     | due        |           | 19.00     | rcTax    | v61           | T                 |
      | generatedRc   | *                     | counter    |           | 100.00    |          | -             | -                 |

# ############################################################################################################################################
# S34245_TC19: a manual tax line without the value is not posted: the repost fails (posting status stays Posted) and the earlier posting stays
# ############################################################################################################################################
  @Id:S34245_TC19
  Scenario: a manual tax line without the value is not posted: the repost fails (posting status stays Posted) and the earlier posting stays

    And metasfresh contains C_Tax
      | Identifier | C_TaxCategory_ID | Rate | C_Country_ID.CountryCode | To_Country_ID.CountryCode | SOPOType |
      | tax19      | taxCategory      | 19   | DE                       | DE                        | B        |
    And metasfresh contains C_VAT_Codes:
      | Identifier | C_Tax_ID | IsSOTrx | AmountType |
      | v81a       | tax19    | Y       | T          |
    And metasfresh contains new C_ElementValues:
      | Identifier | AccountType |
      | due        | L           |
      | credit     | A           |
      | counter    | E           |
    And the VAT accounts of tax "tax19" are:
      | T_Due_Acct | T_Credit_Acct |
      | due        | credit        |
    And metasfresh contains SAP_GLJournal:
      | Identifier | DateDoc    | C_Currency_ID |
      | journal    | 2026-10-30 | EUR           |
    And metasfresh contains SAP_GLJournalLines:
      | Identifier  | SAP_GLJournal_ID | PostingSign | Amount | Account_ID | C_Tax_ID | SAP_DetermineTaxBase |
      | taxLine     | journal          | C           | 631.31 | due        | tax19    | Y                    |
      | counterLine | journal          | D           | 631.31 | counter    |          |                      |
    And the SAP_GLJournalLines are:
      | Identifier | TaxSOPOType |
      | taxLine    | S           |
    And the SAP GL journal "journal" is completed
    And Wait until documents journal is posted

    # the state of an old journal whose line lost the value: the posting refuses to guess the VAT direction
    When the SAP_GLJournalLines are updated:
      | Identifier | TaxSOPOType |
      | taxLine    | -           |
    And reposting the documents journal fails with posting status Y

    # the failed repost keeps the posting of the first time
    Then Fact_Acct records are matching
      | Record_ID | AccountConceptualName | Account_ID | AmtAcctDr | AmtAcctCr | C_Tax_ID | C_VAT_Code_ID | VATCodeAmountType |
      | journal   | *                     | due        |           | 631.31    | tax19    | v81a          | T                 |
      | journal   | *                     | counter    | 631.31    |           |          | -             | -                 |

# ############################################################################################################################################
# S34245_TC20: every leg of a line with a tax takes the business partner of the line; a tax of 0 % still books its zero tax leg
# ############################################################################################################################################
  @Id:S34245_TC20
  Scenario: every leg of a line with a tax takes the business partner of the line; a tax of 0 % still books its zero tax leg

    And metasfresh contains C_Tax
      | Identifier | C_TaxCategory_ID | Rate | C_Country_ID.CountryCode | To_Country_ID.CountryCode | SOPOType |
      | tax19      | taxCategory      | 19   | DE                       | DE                        | B        |
      | tax0       | taxCategory      | 0    | DE                       | DE                        | B        |
    And metasfresh contains C_VAT_Codes:
      | Identifier | C_Tax_ID | IsSOTrx | AmountType |
      | v81        | tax19    | Y       | N          |
      | v81a       | tax19    | Y       | T          |
      | z81        | tax0     | Y       | N          |
      | z81a       | tax0     | Y       | T          |
    And metasfresh contains new C_ElementValues:
      | Identifier | AccountType |
      | due        | L           |
      | credit     | A           |
      | revenue    | R           |
      | counter    | E           |
    And the VAT accounts of tax "tax19" are:
      | T_Due_Acct | T_Credit_Acct |
      | due        | credit        |
    And the VAT accounts of tax "tax0" are:
      | T_Due_Acct | T_Credit_Acct |
      | due        | credit        |
    And metasfresh contains C_BPartners without locations:
      | Identifier | IsCustomer |
      | customer   | Y          |
    And metasfresh contains SAP_GLJournal:
      | Identifier | DateDoc    | C_Currency_ID |
      | partner    | 2026-10-30 | EUR           |
      | zeroTax    | 2026-10-30 | EUR           |
    And metasfresh contains SAP_GLJournalLines:
      | Identifier  | SAP_GLJournal_ID | PostingSign | Amount | Account_ID | C_Tax_ID | SAP_CalculateTax | C_BPartner_ID |
      | partnerLine | partner          | C           | 119.00 | revenue    | tax19    | Y                | customer      |
      | partnerCnt  | partner          | D           | 119.00 | counter    |          |                  |               |
      | zeroTaxLine | zeroTax          | C           | 100.00 | revenue    | tax0     | Y                |               |
      | zeroTaxCnt  | zeroTax          | D           | 100.00 | counter    |          |                  |               |
    And the SAP_GLJournalLines are:
      | Identifier  | TaxSOPOType |
      | partnerLine | S           |
      | zeroTaxLine | S           |
    And the SAP GL journal "partner" is completed
    And the SAP GL journal "zeroTax" is completed
    And Wait until documents partner, zeroTax are posted

    Then Fact_Acct records are matching
      | Record_ID | AccountConceptualName | Account_ID | AmtAcctDr | AmtAcctCr | C_Tax_ID | C_VAT_Code_ID | VATCodeAmountType | C_BPartner_ID |
      | partner   | *                     | revenue    |           | 100.00    | tax19    | v81           | N                 | customer      |
      | partner   | *                     | due        |           | 19.00     | tax19    | v81a          | T                 | customer      |
      | partner   | *                     | counter    | 119.00    |           |          | -             | -                 |               |
      | zeroTax   | *                     | revenue    |           | 100.00    | tax0     | z81           | N                 |               |
      | zeroTax   | *                     | due        |           | 0.00      | tax0     | z81a          | T                 |               |
      | zeroTax   | *                     | counter    | 100.00    |           |          | -             | -                 |               |
