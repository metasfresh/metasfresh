@from:cucumber
@allure.label.epic:E0225_Accounting
@allure.label.feature:F01000_Accounting
@F01000
@ghActions:run_on_executor9
Feature: P&L opening balance of Summen- und Saldenliste and Kontenblatt
## F01000: Accounting
##
## Rule: when Datum von is 1 January and the organisation's business year starts on that day (first active standard period of its C_Year), expense and revenue accounts start with opening balance 0; Soll / Haben are the postings of the period.
## Any other start date, and organisations whose business year is not the calendar year: unchanged.
## Balance sheet accounts (assets, liabilities) carry their balance over from all earlier years.
##
## TC1..TC5 pin this rule for the standard calendar (years start on 1 January).
## TC6 pins TODAY's values for an organisation whose business year starts on 1 July ON PURPOSE: the rule does not apply there,
## and the figures are the unchanged output of acctBalanceToDate (known limit for non-calendar business years).
## Amounts: SuSa = Anfangssaldo / Soll / Haben / Endsaldo; Kontenblatt = BeginningBalance / AmtAcctDr / AmtAcctCr / EndingBalance.

  Background:
    Given infrastructure and metasfresh are running
    And documents are accounted immediately
    And metasfresh has date and time 2026-12-03T10:00:00+01:00[Europe/Berlin]

# ############################################################################################################################################
  @Id:PnLOpening_010
  Scenario: SuSa - P&L accounts of the report year start at 0, closed-out accounts of earlier years are absent
    And metasfresh contains new C_ElementValues:
      | Identifier | AccountType |
      | exp1       | E           |
      | rev1       | R           |
      | exp1z      | E           |
      | cntr       | A           |
    And metasfresh contains SAP_GLJournal:
      | Identifier | DateDoc    | DateAcct   |
      | j1         | 2024-06-15 | 2024-06-15 |
    And metasfresh contains SAP_GLJournalLines:
      | SAP_GLJournal_ID | PostingSign | Amount | Account_ID |
      | j1               | D           | 1000   | exp1       |
      | j1               | C           | 1000   | cntr       |
    And the SAP GL journal "j1" is completed
    And Wait until documents j1 is posted
    And metasfresh contains SAP_GLJournal:
      | Identifier | DateDoc    | DateAcct   |
      | j2         | 2024-12-31 | 2024-12-31 |
    And metasfresh contains SAP_GLJournalLines:
      | SAP_GLJournal_ID | PostingSign | Amount | Account_ID |
      | j2               | C           | 1000   | exp1       |
      | j2               | D           | 1000   | cntr       |
    And the SAP GL journal "j2" is completed
    And Wait until documents j2 is posted
    And metasfresh contains SAP_GLJournal:
      | Identifier | DateDoc    | DateAcct   |
      | j3         | 2024-06-20 | 2024-06-20 |
    And metasfresh contains SAP_GLJournalLines:
      | SAP_GLJournal_ID | PostingSign | Amount | Account_ID |
      | j3               | C           | 1500   | rev1       |
      | j3               | D           | 1500   | cntr       |
    And the SAP GL journal "j3" is completed
    And Wait until documents j3 is posted
    And metasfresh contains SAP_GLJournal:
      | Identifier | DateDoc    | DateAcct   |
      | j4         | 2024-12-31 | 2024-12-31 |
    And metasfresh contains SAP_GLJournalLines:
      | SAP_GLJournal_ID | PostingSign | Amount | Account_ID |
      | j4               | D           | 1500   | rev1       |
      | j4               | C           | 1500   | cntr       |
    And the SAP GL journal "j4" is completed
    And Wait until documents j4 is posted
    And metasfresh contains SAP_GLJournal:
      | Identifier | DateDoc    | DateAcct   |
      | j5         | 2024-08-01 | 2024-08-01 |
    And metasfresh contains SAP_GLJournalLines:
      | SAP_GLJournal_ID | PostingSign | Amount | Account_ID |
      | j5               | D           | 70     | exp1z      |
      | j5               | C           | 70     | cntr       |
    And the SAP GL journal "j5" is completed
    And Wait until documents j5 is posted
    And metasfresh contains SAP_GLJournal:
      | Identifier | DateDoc    | DateAcct   |
      | j6         | 2024-12-31 | 2024-12-31 |
    And metasfresh contains SAP_GLJournalLines:
      | SAP_GLJournal_ID | PostingSign | Amount | Account_ID |
      | j6               | C           | 70     | exp1z      |
      | j6               | D           | 70     | cntr       |
    And the SAP GL journal "j6" is completed
    And Wait until documents j6 is posted
    And metasfresh contains SAP_GLJournal:
      | Identifier | DateDoc    | DateAcct   |
      | j7         | 2025-03-15 | 2025-03-15 |
    And metasfresh contains SAP_GLJournalLines:
      | SAP_GLJournal_ID | PostingSign | Amount | Account_ID |
      | j7               | D           | 500    | exp1       |
      | j7               | C           | 500    | cntr       |
    And the SAP GL journal "j7" is completed
    And Wait until documents j7 is posted
    And metasfresh contains SAP_GLJournal:
      | Identifier | DateDoc    | DateAcct   |
      | j8         | 2025-05-15 | 2025-05-15 |
    And metasfresh contains SAP_GLJournalLines:
      | SAP_GLJournal_ID | PostingSign | Amount | Account_ID |
      | j8               | C           | 200    | exp1       |
      | j8               | D           | 200    | cntr       |
    And the SAP GL journal "j8" is completed
    And Wait until documents j8 is posted
    And metasfresh contains SAP_GLJournal:
      | Identifier | DateDoc    | DateAcct   |
      | j9         | 2025-04-10 | 2025-04-10 |
    And metasfresh contains SAP_GLJournalLines:
      | SAP_GLJournal_ID | PostingSign | Amount | Account_ID |
      | j9               | C           | 800    | rev1       |
      | j9               | D           | 800    | cntr       |
    And the SAP GL journal "j9" is completed
    And Wait until documents j9 is posted
    And metasfresh contains SAP_GLJournal:
      | Identifier | DateDoc    | DateAcct   |
      | j10        | 2025-06-10 | 2025-06-10 |
    And metasfresh contains SAP_GLJournalLines:
      | SAP_GLJournal_ID | PostingSign | Amount | Account_ID |
      | j10              | D           | 50     | rev1       |
      | j10              | C           | 50     | cntr       |
    And the SAP GL journal "j10" is completed
    And Wait until documents j10 is posted
    And the accounting summary contains the postings of C_ElementValues "exp1, rev1, exp1z, cntr"
    Then SummaryAndBalanceReport from "2025-01-01" to "2025-08-31" returns:
      | C_ElementValue_ID | BeginningBalance | Debit | Credit | EndingBalance |
      | exp1              | 0                | 500   | 200    | 300           |
      | rev1              | 0                | 50    | 800    | -750          |
      | exp1z             | absent           |       |        |               |

  @Id:PnLOpening_020
  Scenario: SuSa - expense account opening balance ignores the previous year
    And metasfresh contains new C_ElementValues:
      | Identifier | AccountType |
      | exp        | E           |
      | bs         | A           |
      | cntr       | A           |
    And metasfresh contains SAP_GLJournal:
      | Identifier | DateDoc    | DateAcct   |
      | j1         | 2024-06-15 | 2024-06-15 |
    And metasfresh contains SAP_GLJournalLines:
      | SAP_GLJournal_ID | PostingSign | Amount | Account_ID |
      | j1               | D           | 1000   | exp        |
      | j1               | C           | 1000   | cntr       |
    And the SAP GL journal "j1" is completed
    And Wait until documents j1 is posted
    And metasfresh contains SAP_GLJournal:
      | Identifier | DateDoc    | DateAcct   |
      | j2         | 2024-09-10 | 2024-09-10 |
    And metasfresh contains SAP_GLJournalLines:
      | SAP_GLJournal_ID | PostingSign | Amount | Account_ID |
      | j2               | D           | 2000   | bs         |
      | j2               | C           | 2000   | cntr       |
    And the SAP GL journal "j2" is completed
    And Wait until documents j2 is posted
    And metasfresh contains SAP_GLJournal:
      | Identifier | DateDoc    | DateAcct   |
      | j3         | 2025-02-15 | 2025-02-15 |
    And metasfresh contains SAP_GLJournalLines:
      | SAP_GLJournal_ID | PostingSign | Amount | Account_ID |
      | j3               | D           | 500    | exp        |
      | j3               | C           | 500    | cntr       |
    And the SAP GL journal "j3" is completed
    And Wait until documents j3 is posted
    And metasfresh contains SAP_GLJournal:
      | Identifier | DateDoc    | DateAcct   |
      | j4         | 2025-03-20 | 2025-03-20 |
    And metasfresh contains SAP_GLJournalLines:
      | SAP_GLJournal_ID | PostingSign | Amount | Account_ID |
      | j4               | C           | 400    | bs         |
      | j4               | D           | 400    | cntr       |
    And the SAP GL journal "j4" is completed
    And Wait until documents j4 is posted
    And metasfresh contains SAP_GLJournal:
      | Identifier | DateDoc    | DateAcct   |
      | j5         | 2025-04-15 | 2025-04-15 |
    And metasfresh contains SAP_GLJournalLines:
      | SAP_GLJournal_ID | PostingSign | Amount | Account_ID |
      | j5               | D           | 300    | exp        |
      | j5               | C           | 300    | cntr       |
    And the SAP GL journal "j5" is completed
    And Wait until documents j5 is posted
    And metasfresh contains SAP_GLJournal:
      | Identifier | DateDoc    | DateAcct   |
      | j6         | 2025-05-15 | 2025-05-15 |
    And metasfresh contains SAP_GLJournalLines:
      | SAP_GLJournal_ID | PostingSign | Amount | Account_ID |
      | j6               | C           | 100    | exp        |
      | j6               | D           | 100    | cntr       |
    And the SAP GL journal "j6" is completed
    And Wait until documents j6 is posted
    And metasfresh contains SAP_GLJournal:
      | Identifier | DateDoc    | DateAcct   |
      | j7         | 2025-07-01 | 2025-07-01 |
    And metasfresh contains SAP_GLJournalLines:
      | SAP_GLJournal_ID | PostingSign | Amount | Account_ID |
      | j7               | D           | 250    | bs         |
      | j7               | C           | 250    | cntr       |
    And the SAP GL journal "j7" is completed
    And Wait until documents j7 is posted
    And the accounting summary contains the postings of C_ElementValues "exp, bs, cntr"
    Then SummaryAndBalanceReport from "2025-01-01" to "2025-08-31" returns:
      | C_ElementValue_ID | BeginningBalance | Debit | Credit | EndingBalance |
      | exp               | 0                | 800   | 100    | 700           |

  @Id:PnLOpening_030
  Scenario: SuSa - mid-year start carries the P&L postings of the same year, balance sheet accounts carry all years
    And metasfresh contains new C_ElementValues:
      | Identifier | AccountType |
      | exp        | E           |
      | bs         | A           |
      | cntr       | A           |
    And metasfresh contains SAP_GLJournal:
      | Identifier | DateDoc    | DateAcct   |
      | j1         | 2024-06-15 | 2024-06-15 |
    And metasfresh contains SAP_GLJournalLines:
      | SAP_GLJournal_ID | PostingSign | Amount | Account_ID |
      | j1               | D           | 1000   | exp        |
      | j1               | C           | 1000   | cntr       |
    And the SAP GL journal "j1" is completed
    And Wait until documents j1 is posted
    And metasfresh contains SAP_GLJournal:
      | Identifier | DateDoc    | DateAcct   |
      | j2         | 2024-09-10 | 2024-09-10 |
    And metasfresh contains SAP_GLJournalLines:
      | SAP_GLJournal_ID | PostingSign | Amount | Account_ID |
      | j2               | D           | 2000   | bs         |
      | j2               | C           | 2000   | cntr       |
    And the SAP GL journal "j2" is completed
    And Wait until documents j2 is posted
    And metasfresh contains SAP_GLJournal:
      | Identifier | DateDoc    | DateAcct   |
      | j3         | 2025-02-15 | 2025-02-15 |
    And metasfresh contains SAP_GLJournalLines:
      | SAP_GLJournal_ID | PostingSign | Amount | Account_ID |
      | j3               | D           | 500    | exp        |
      | j3               | C           | 500    | cntr       |
    And the SAP GL journal "j3" is completed
    And Wait until documents j3 is posted
    And metasfresh contains SAP_GLJournal:
      | Identifier | DateDoc    | DateAcct   |
      | j4         | 2025-03-20 | 2025-03-20 |
    And metasfresh contains SAP_GLJournalLines:
      | SAP_GLJournal_ID | PostingSign | Amount | Account_ID |
      | j4               | C           | 400    | bs         |
      | j4               | D           | 400    | cntr       |
    And the SAP GL journal "j4" is completed
    And Wait until documents j4 is posted
    And metasfresh contains SAP_GLJournal:
      | Identifier | DateDoc    | DateAcct   |
      | j5         | 2025-04-15 | 2025-04-15 |
    And metasfresh contains SAP_GLJournalLines:
      | SAP_GLJournal_ID | PostingSign | Amount | Account_ID |
      | j5               | D           | 300    | exp        |
      | j5               | C           | 300    | cntr       |
    And the SAP GL journal "j5" is completed
    And Wait until documents j5 is posted
    And metasfresh contains SAP_GLJournal:
      | Identifier | DateDoc    | DateAcct   |
      | j6         | 2025-05-15 | 2025-05-15 |
    And metasfresh contains SAP_GLJournalLines:
      | SAP_GLJournal_ID | PostingSign | Amount | Account_ID |
      | j6               | C           | 100    | exp        |
      | j6               | D           | 100    | cntr       |
    And the SAP GL journal "j6" is completed
    And Wait until documents j6 is posted
    And metasfresh contains SAP_GLJournal:
      | Identifier | DateDoc    | DateAcct   |
      | j7         | 2025-07-01 | 2025-07-01 |
    And metasfresh contains SAP_GLJournalLines:
      | SAP_GLJournal_ID | PostingSign | Amount | Account_ID |
      | j7               | D           | 250    | bs         |
      | j7               | C           | 250    | cntr       |
    And the SAP GL journal "j7" is completed
    And Wait until documents j7 is posted
    And the accounting summary contains the postings of C_ElementValues "exp, bs, cntr"
    Then SummaryAndBalanceReport from "2025-03-01" to "2025-08-31" returns:
      | C_ElementValue_ID | BeginningBalance | Debit | Credit | EndingBalance |
      | exp               | 500              | 300   | 100    | 700           |
      | bs                | 2000             | 250   | 400    | 1850          |
    And SummaryAndBalanceReport from "2025-01-01" to "2025-08-31" returns:
      | C_ElementValue_ID | BeginningBalance | Debit | Credit | EndingBalance |
      | bs                | 2000             | 250   | 400    | 1850          |

  @Id:PnLOpening_040
  Scenario: Kontenblatt - no opening line for a P&L account at the start of the year
    And metasfresh contains new C_ElementValues:
      | Identifier | AccountType |
      | exp        | E           |
      | bs         | A           |
      | cntr       | A           |
    And metasfresh contains SAP_GLJournal:
      | Identifier | DateDoc    | DateAcct   |
      | j1         | 2024-06-15 | 2024-06-15 |
    And metasfresh contains SAP_GLJournalLines:
      | SAP_GLJournal_ID | PostingSign | Amount | Account_ID |
      | j1               | D           | 1000   | exp        |
      | j1               | C           | 1000   | cntr       |
    And the SAP GL journal "j1" is completed
    And Wait until documents j1 is posted
    And metasfresh contains SAP_GLJournal:
      | Identifier | DateDoc    | DateAcct   |
      | j2         | 2024-09-10 | 2024-09-10 |
    And metasfresh contains SAP_GLJournalLines:
      | SAP_GLJournal_ID | PostingSign | Amount | Account_ID |
      | j2               | D           | 2000   | bs         |
      | j2               | C           | 2000   | cntr       |
    And the SAP GL journal "j2" is completed
    And Wait until documents j2 is posted
    And metasfresh contains SAP_GLJournal:
      | Identifier | DateDoc    | DateAcct   |
      | j3         | 2025-02-15 | 2025-02-15 |
    And metasfresh contains SAP_GLJournalLines:
      | SAP_GLJournal_ID | PostingSign | Amount | Account_ID |
      | j3               | D           | 500    | exp        |
      | j3               | C           | 500    | cntr       |
    And the SAP GL journal "j3" is completed
    And Wait until documents j3 is posted
    And metasfresh contains SAP_GLJournal:
      | Identifier | DateDoc    | DateAcct   |
      | j4         | 2025-03-20 | 2025-03-20 |
    And metasfresh contains SAP_GLJournalLines:
      | SAP_GLJournal_ID | PostingSign | Amount | Account_ID |
      | j4               | C           | 400    | bs         |
      | j4               | D           | 400    | cntr       |
    And the SAP GL journal "j4" is completed
    And Wait until documents j4 is posted
    And metasfresh contains SAP_GLJournal:
      | Identifier | DateDoc    | DateAcct   |
      | j5         | 2025-04-15 | 2025-04-15 |
    And metasfresh contains SAP_GLJournalLines:
      | SAP_GLJournal_ID | PostingSign | Amount | Account_ID |
      | j5               | D           | 300    | exp        |
      | j5               | C           | 300    | cntr       |
    And the SAP GL journal "j5" is completed
    And Wait until documents j5 is posted
    And metasfresh contains SAP_GLJournal:
      | Identifier | DateDoc    | DateAcct   |
      | j6         | 2025-05-15 | 2025-05-15 |
    And metasfresh contains SAP_GLJournalLines:
      | SAP_GLJournal_ID | PostingSign | Amount | Account_ID |
      | j6               | C           | 100    | exp        |
      | j6               | D           | 100    | cntr       |
    And the SAP GL journal "j6" is completed
    And Wait until documents j6 is posted
    And metasfresh contains SAP_GLJournal:
      | Identifier | DateDoc    | DateAcct   |
      | j7         | 2025-07-01 | 2025-07-01 |
    And metasfresh contains SAP_GLJournalLines:
      | SAP_GLJournal_ID | PostingSign | Amount | Account_ID |
      | j7               | D           | 250    | bs         |
      | j7               | C           | 250    | cntr       |
    And the SAP GL journal "j7" is completed
    And Wait until documents j7 is posted
    And the accounting summary contains the postings of C_ElementValues "exp, bs, cntr"
    Then AccountSheetReport from "2025-01-01" to "2025-08-31" returns:
      | C_ElementValue_ID | DateAcct   | BeginningBalance | AmtAcctDr | AmtAcctCr | EndingBalance |
      | exp               | 2025-02-15 | 0                | 500       | 0         | 500           |
      | exp               | 2025-04-15 | 500              | 300       | 0         | 800           |
      | exp               | 2025-05-15 | 800              | 0         | 100       | 700           |

  @Id:PnLOpening_050
  Scenario: Kontenblatt - mid-year opening line carries the P&L postings of the same year, balance sheet account carries all years
    And metasfresh contains new C_ElementValues:
      | Identifier | AccountType |
      | exp        | E           |
      | bs         | A           |
      | cntr       | A           |
    And metasfresh contains SAP_GLJournal:
      | Identifier | DateDoc    | DateAcct   |
      | j1         | 2024-06-15 | 2024-06-15 |
    And metasfresh contains SAP_GLJournalLines:
      | SAP_GLJournal_ID | PostingSign | Amount | Account_ID |
      | j1               | D           | 1000   | exp        |
      | j1               | C           | 1000   | cntr       |
    And the SAP GL journal "j1" is completed
    And Wait until documents j1 is posted
    And metasfresh contains SAP_GLJournal:
      | Identifier | DateDoc    | DateAcct   |
      | j2         | 2024-09-10 | 2024-09-10 |
    And metasfresh contains SAP_GLJournalLines:
      | SAP_GLJournal_ID | PostingSign | Amount | Account_ID |
      | j2               | D           | 2000   | bs         |
      | j2               | C           | 2000   | cntr       |
    And the SAP GL journal "j2" is completed
    And Wait until documents j2 is posted
    And metasfresh contains SAP_GLJournal:
      | Identifier | DateDoc    | DateAcct   |
      | j3         | 2025-02-15 | 2025-02-15 |
    And metasfresh contains SAP_GLJournalLines:
      | SAP_GLJournal_ID | PostingSign | Amount | Account_ID |
      | j3               | D           | 500    | exp        |
      | j3               | C           | 500    | cntr       |
    And the SAP GL journal "j3" is completed
    And Wait until documents j3 is posted
    And metasfresh contains SAP_GLJournal:
      | Identifier | DateDoc    | DateAcct   |
      | j4         | 2025-03-20 | 2025-03-20 |
    And metasfresh contains SAP_GLJournalLines:
      | SAP_GLJournal_ID | PostingSign | Amount | Account_ID |
      | j4               | C           | 400    | bs         |
      | j4               | D           | 400    | cntr       |
    And the SAP GL journal "j4" is completed
    And Wait until documents j4 is posted
    And metasfresh contains SAP_GLJournal:
      | Identifier | DateDoc    | DateAcct   |
      | j5         | 2025-04-15 | 2025-04-15 |
    And metasfresh contains SAP_GLJournalLines:
      | SAP_GLJournal_ID | PostingSign | Amount | Account_ID |
      | j5               | D           | 300    | exp        |
      | j5               | C           | 300    | cntr       |
    And the SAP GL journal "j5" is completed
    And Wait until documents j5 is posted
    And metasfresh contains SAP_GLJournal:
      | Identifier | DateDoc    | DateAcct   |
      | j6         | 2025-05-15 | 2025-05-15 |
    And metasfresh contains SAP_GLJournalLines:
      | SAP_GLJournal_ID | PostingSign | Amount | Account_ID |
      | j6               | C           | 100    | exp        |
      | j6               | D           | 100    | cntr       |
    And the SAP GL journal "j6" is completed
    And Wait until documents j6 is posted
    And metasfresh contains SAP_GLJournal:
      | Identifier | DateDoc    | DateAcct   |
      | j7         | 2025-07-01 | 2025-07-01 |
    And metasfresh contains SAP_GLJournalLines:
      | SAP_GLJournal_ID | PostingSign | Amount | Account_ID |
      | j7               | D           | 250    | bs         |
      | j7               | C           | 250    | cntr       |
    And the SAP GL journal "j7" is completed
    And Wait until documents j7 is posted
    And the accounting summary contains the postings of C_ElementValues "exp, bs, cntr"
    Then AccountSheetReport from "2025-03-01" to "2025-08-31" returns:
      | C_ElementValue_ID | DateAcct   | BeginningBalance | AmtAcctDr | AmtAcctCr | EndingBalance |
      | exp               |            | 500              |           |           | 500           |
      | exp               | 2025-04-15 | 500              | 300       | 0         | 800           |
      | exp               | 2025-05-15 | 800              | 0         | 100       | 700           |
    And AccountSheetReport from "2025-01-01" to "2025-08-31" returns:
      | C_ElementValue_ID | DateAcct   | BeginningBalance | AmtAcctDr | AmtAcctCr | EndingBalance |
      | bs                |            | 2000             |           |           | 2000          |
      | bs                | 2025-03-20 | 2000             | 0         | 400       | 1600          |
      | bs                | 2025-07-01 | 1600             | 250       | 0         | 1850          |

  @Id:PnLOpening_060
  Scenario: organisation with a business year starting on 1 July - today's values are pinned on purpose
    And metasfresh contains AD_Org:
      | AD_Org_ID.Identifier | Name               |
      | org6                 | PnL opening fy0701 |
    And metasfresh contains C_Calendar "fy0701" with fiscal years:
      | C_Year_ID | FiscalYear | StartDate  |
      | y2024     | 2024       | 2024-07-01 |
      | y2025     | 2025       | 2025-07-01 |
    And the AD_OrgInfo of organisation "org6" uses the calendar of C_Year "y2024"
    And metasfresh contains new C_ElementValues:
      | Identifier | AccountType |
      | exp6       | E           |
      | cntr       | A           |
    And metasfresh contains SAP_GLJournal:
      | Identifier | DateDoc    | DateAcct   | AD_Org_ID |
      | j1         | 2025-03-15 | 2025-03-15 | org6      |
    And metasfresh contains SAP_GLJournalLines:
      | SAP_GLJournal_ID | PostingSign | Amount | Account_ID |
      | j1               | D           | 400    | exp6       |
      | j1               | C           | 400    | cntr       |
    And the SAP GL journal "j1" is completed
    And Wait until documents j1 is posted
    And metasfresh contains SAP_GLJournal:
      | Identifier | DateDoc    | DateAcct   | AD_Org_ID |
      | j2         | 2025-09-15 | 2025-09-15 | org6      |
    And metasfresh contains SAP_GLJournalLines:
      | SAP_GLJournal_ID | PostingSign | Amount | Account_ID |
      | j2               | D           | 600    | exp6       |
      | j2               | C           | 600    | cntr       |
    And the SAP GL journal "j2" is completed
    And Wait until documents j2 is posted
    And metasfresh contains SAP_GLJournal:
      | Identifier | DateDoc    | DateAcct   | AD_Org_ID |
      | j3         | 2026-02-15 | 2026-02-15 | org6      |
    And metasfresh contains SAP_GLJournalLines:
      | SAP_GLJournal_ID | PostingSign | Amount | Account_ID |
      | j3               | D           | 200    | exp6       |
      | j3               | C           | 200    | cntr       |
    And the SAP GL journal "j3" is completed
    And Wait until documents j3 is posted
    And the accounting summary contains the postings of C_ElementValues "exp6, cntr"
    # run A: report year 2026
    Then SummaryAndBalanceReport from "2026-01-01" to "2026-03-31" for organisation "org6" returns:
      | C_ElementValue_ID | BeginningBalance | Debit | Credit | EndingBalance |
      | exp6              | 600              | 200   | 0      | 800           |
    And AccountSheetReport from "2026-01-01" to "2026-03-31" for organisation "org6" returns:
      | C_ElementValue_ID | DateAcct   | BeginningBalance | AmtAcctDr | AmtAcctCr | EndingBalance |
      | exp6              |            | 600              |           |           | 600           |
      | exp6              | 2026-02-15 | 600              | 200       | 0         | 800           |
    # run B: report period inside the business year 2025/26
    And SummaryAndBalanceReport from "2025-07-01" to "2025-11-30" for organisation "org6" returns:
      | C_ElementValue_ID | BeginningBalance | Debit | Credit | EndingBalance |
      | exp6              | 400              | 200   | 0      | 600           |
    And AccountSheetReport from "2025-07-01" to "2025-11-30" for organisation "org6" returns:
      | C_ElementValue_ID | DateAcct   | BeginningBalance | AmtAcctDr | AmtAcctCr | EndingBalance |
      | exp6              |            | 400              |           |           | 400           |
      | exp6              | 2025-09-15 | 400              | 600       | 0         | 1000          |

# ############################################################################################################################################
  @Id:PnLOpening_070
  Scenario: Datum von is 1 January but the organisation's calendar has no fiscal year for that date - today's values are pinned on purpose
    # the calendar only knows the year 2025: no C_Year contains 2026-01-01, so the rule does not apply (isCalendarYearStart = false)
    And metasfresh contains AD_Org:
      | AD_Org_ID.Identifier | Name                 |
      | org7                 | PnL opening only2025 |
    And metasfresh contains C_Calendar "only2025" with fiscal years:
      | C_Year_ID | FiscalYear | StartDate  |
      | y2025     | 2025       | 2025-01-01 |
    And the AD_OrgInfo of organisation "org7" uses the calendar of C_Year "y2025"
    And metasfresh contains new C_ElementValues:
      | Identifier | AccountType |
      | exp7       | E           |
      | cntr       | A           |
    And metasfresh contains SAP_GLJournal:
      | Identifier | DateDoc    | DateAcct   | AD_Org_ID |
      | j1         | 2025-06-15 | 2025-06-15 | org7      |
    And metasfresh contains SAP_GLJournalLines:
      | SAP_GLJournal_ID | PostingSign | Amount | Account_ID |
      | j1               | D           | 700    | exp7       |
      | j1               | C           | 700    | cntr       |
    And the SAP GL journal "j1" is completed
    And Wait until documents j1 is posted
    And the accounting summary contains the postings of C_ElementValues "exp7, cntr"
    # unchanged behaviour: the opening balance is the 2025 expense (700, not reset to 0). acctBalanceToDate of the end date only counts
    # the year of the end date (0), and Soll = Soll(end) - Soll(begin) = 0 - 700, so Soll -700 and Endsaldo 0 (a known oddity of the unchanged logic)
    Then SummaryAndBalanceReport from "2026-01-01" to "2026-03-31" for organisation "org7" returns:
      | C_ElementValue_ID | BeginningBalance | Debit | Credit | EndingBalance |
      | exp7              | 700              | -700  | 0      | 0             |
    And AccountSheetReport from "2026-01-01" to "2026-03-31" for organisation "org7" returns:
      | C_ElementValue_ID | DateAcct | BeginningBalance | AmtAcctDr | AmtAcctCr | EndingBalance |
      | exp7              |          | 700              |           |           | 700           |
