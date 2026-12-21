-- gh30937: list only the accounts of the chart of accounts used by the given accounting schema

DROP FUNCTION IF EXISTS SummaryAndBalanceReport(p_dateFrom date, p_dateTo date, p_c_acctschema_id NUMERIC, p_ad_org_id numeric, p_account_id NUMERIC, p_c_activity_id NUMERIC);
DROP FUNCTION IF EXISTS SummaryAndBalanceReport(p_dateFrom date, p_dateTo date, p_c_acctschema_id NUMERIC, p_ad_org_id numeric, p_account_id NUMERIC);
DROP FUNCTION IF EXISTS SummaryAndBalanceReport(p_dateFrom date, p_dateTo date, p_c_acctschema_id NUMERIC, p_ad_org_id numeric, p_account_id NUMERIC, p_ExcludeEmptyLines text);



CREATE OR REPLACE FUNCTION SummaryAndBalanceReport(p_dateFrom          date,
                                                   p_dateTo            date,
                                                   p_c_acctschema_id   NUMERIC,
                                                   p_ad_org_id         numeric,
                                                   p_account_id        NUMERIC=NULL,
                                                   p_ExcludeEmptyLines text = 'Y')
    RETURNS table
            (
                AccountValue     text,
                AccountName      text,
                beginningBalance numeric,
                debit            numeric,
                credit           numeric,
                endingBalance    numeric
            )
AS
$$
WITH filteredElementValues AS
         (
             SELECT ev.c_elementvalue_id,
                    ev.name  AccountName,
                    ev.value AccountValue,
                    ev.AccountType
             FROM c_elementvalue ev
             WHERE TRUE
               AND (p_account_id IS NULL OR ev.c_elementvalue_id = p_account_id)
               -- only the accounts of the chart of accounts used by the given accounting schema
               AND EXISTS (SELECT 1
                           FROM C_AcctSchema_Element ase
                           WHERE ase.C_AcctSchema_ID = p_c_acctschema_id
                             AND ase.ElementType = 'AC'
                             AND ase.C_Element_ID = ev.C_Element_ID
                             AND ase.IsActive = 'Y')
             ORDER BY ev.c_elementvalue_id
         ),
     yearStart AS MATERIALIZED
         (
             SELECT de_metas_acct.isCalendarYearStart(p_dateFrom, p_c_acctschema_id, p_ad_org_id) AS isYearStart
         ),
     balances AS
         (
             SELECT --
                    (CASE
                         WHEN ev.AccountType IN ('E', 'R') AND ys.isYearStart
                             THEN ROW (0, 0, 0)::de_metas_acct.BalanceAmt
                             ELSE de_metas_acct.acctBalanceToDate(ev.c_elementvalue_id, p_c_acctschema_id, (p_dateFrom - INTERVAL '1 day')::date, p_ad_org_id)::de_metas_acct.BalanceAmt
                     END) begining,
                    (de_metas_acct.acctBalanceToDate(ev.c_elementvalue_id, p_c_acctschema_id, (p_dateTo)::date, p_ad_org_id)::de_metas_acct.BalanceAmt)                      ending,
                    ev.c_elementvalue_id,
                    ev.AccountName,
                    ev.AccountValue::text
             FROM filteredElementValues ev,
                  yearStart ys
         ),
     data AS
         (
             SELECT --
                    AccountValue,
                    AccountName,
                    (begining).balance                  beginningBalance,
                    (ending).debit - (begining).debit   debit,
                    (ending).credit - (begining).credit credit,
                    (ending).balance                    endingBalance
             FROM balances
         ),
     dataExcludingEmptyLines AS
         (
             SELECT AccountValue,
                    AccountName,
                    beginningBalance,
                    debit,
                    credit,
                    endingBalance
             FROM data
             WHERE (p_ExcludeEmptyLines = 'N' OR (beginningBalance != 0 OR endingBalance != 0))
         )
SELECT AccountValue,
       AccountName,
       beginningBalance,
       debit,
       credit,
       endingBalance
FROM dataExcludingEmptyLines
ORDER BY AccountValue
$$
    LANGUAGE sql STABLE;

/*
How to run:


SELECT *
FROM SummaryAndBalanceReport('2019-09-01'::date,
                             '2020-05-31'::date,
                             1000000,
                             1000000,
                             NULL,
                             'Y')
;
 */
